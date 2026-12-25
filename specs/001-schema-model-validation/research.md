# Research: Schema model, JSON Schema writing and validation

Each entry: decision, rationale, discarded alternatives. No clarification stays open in the Technical
Context of the [plan](plan.md).

## R1. Build organization

- **Decision**: replace `ntschema-build` with two convention plugins: `ntschema-java` (java-library,
  Spotless Java, jacoco, publication, JUnit) and `ntschema-kotlin` (applies `ntschema-java` +
  `kotlin("jvm")`, `explicitApi()`, ktlint). Shadow stays in `buildSrc` and in the catalog: only the
  `ntschema-application` convention applies it, no library, hence no fat JAR. `modules/core` becomes
  plain Java; `modules/kotlin` is created.
- **Rationale**: the constitution requires a Java core without Kotlin runtime, Kotlin only where there is
  Kotlin, and no fat JAR. A single plugin parameterized by flags would be more opaque than two composed
  conventions. It is the same split as `ntconfig-build` / `ntconfig-kotlin` in NTConfig.
- **Alternatives**: keep `ntschema-build` and disable Kotlin per module (fragile, the Kotlin plugin
  applies before the configuration of the module); binary plugins in an included `build-logic` (useless
  for two conventions).

## R2. Reference validator (tests only)

- **Decision**: `com.networknt:json-schema-validator`, 3.x line (Java 17+, Jackson 3), as
  `testImplementation`, with the assertion of `format` enabled through configuration.
- **Rationale**:
  - it handles draft-07 **and** 2020-12 in one same library, which SC-001 and US3 sc. 3 ask for;
  - it is the most used Java implementation, and it is tracked by Bowtie (conformance to the
    JSON-Schema-Test-Suite published per dialect);
  - `format` is an annotation by default in 2020-12: networknt allows enabling it as an assertion, which
    is necessary to compare our "invalid format" verdicts;
  - its dependencies (Jackson 3) stay in test and do not touch the runtime classpath (constitution I,
    verified by `verifyNoRuntimeDependencies`).
- **Alternatives**:
  - `dev.harrel:json-schema`: very good Bowtie conformance and lightweight, but lower adoption; it is the
    fallback if networknt diverges from the JSON-Schema-Test-Suite on a useful case (the test adapter is
    kept behind a small `ReferenceValidator` interface so it can be swapped);
  - everit `org.everit.json.schema`: draft-07 maximum, no 2020-12;
  - Justify (leadpony): no 2020-12, barely active project;
  - `erosb/json-sKema`: 2020-12 only, in Kotlin.

## R3. Official meta-schemas and test suites

- **Decision**: copy into `modules/core/src/test/resources/metaschemas/` the official meta-schemas
  (`http://json-schema.org/draft-07/schema`, `https://json-schema.org/draft/2020-12/schema` and its
  `meta/*` vocabularies), with their original URL and their license at the head of the folder. The
  networknt loader maps those URIs to the local files. Also copy the
  `optional/format/{date,time,date-time,uri,email,uuid}.json` files of the JSON-Schema-Test-Suite (draft7
  and draft2020-12) to test our format checks, and `optional/ecmascript-regex.json` of each dialect, which
  is the reference for the semantics of patterns (R8); it is read by `PatternsTest` (T022).
- **Rationale**: offline and reproducible tests; validation against the meta-schema does not depend on the
  internal copy of a third-party tool; the official test suite serves as arbiter if networknt and we
  diverge on a format.
- **Alternatives**: meta-schemas bundled by networknt (uncontrolled copy); download at test runtime
  (network, not reproducible).

## R4. Core API style (contract)

- **Decision**: `sealed interface Schema` allowing immutable `final` classes (one per shape), built by
  mutable builders (`Schemas.string()...build()`), with `toBuilder()`. No `record` in the public API. The
  getters return `Optional`/`OptionalInt` for the optional values, and unmodifiable collections.
- **Rationale**: a public record freezes its components (canonical constructor, deconstruction); adding a
  metadata would break integrators, against principle III. Final classes with a private constructor allow
  adding accessors and builder methods without a break. `sealed` allows pattern matching on the writer,
  validator and NTConfig side; the list of shapes is closed by FR-001 (adding one will be a `!` break).
- **Alternatives**: records (break at each addition); non-sealed interface (loses exhaustiveness, opens
  shapes the writer does not know how to write); a single "node" class with optional properties
  (incoherent constraints possible, like `minLength` on an integer).

## R5. JSON writing without dependency

- **Decision**: the writer first builds the generic tree (`Map`/`List`/scalars, deterministic order), then
  serializes it with an internal text writer. A single implementation serves both outputs of FR-012. Rules
  of the text:
  - 2-space indentation, `": "` between key and value, line break `\n` everywhere, final line break; empty
    `{}` and `[]` on one line;
  - RFC 8259 escaping: `"` → `\"`, `\` → `\\`, `\b \f \n \r \t` in short form, other characters
    U+0000-U+001F as `\u00XX` (lowercase hexadecimal), isolated surrogates as `\uXXXX`; everything else
    (non-ASCII, surrogate pairs, `/`, U+007F, U+2028/2029) written as is; the produced text is meant for a
    UTF-8 encoding;
  - numbers: see R6; `NaN` and the infinities are refused from the construction of the model.
- **Rationale**: a single code path guarantees that the text and the tree do not diverge. The minimal and
  fixed escaping rules give a readable and deterministic text.
- **Alternatives**: build the text directly from the model (two paths to keep consistent); escape
  everything as `\uXXXX` outside ASCII (unreadable in the editor); configurable writer (useless,
  determinism comes first); the JSON library the host application already carries (Jackson 2 or 3,
  kotlinx.serialization) — it cannot be borrowed without imposing a version, and the output would stop
  being the format of the contract (see the "Host JSON libraries" open point of plan.md).

## R6. Numbers: exact representation and classification

- **Decision**:
  - the bounds, `multipleOf` and the comparisons are in `BigDecimal` (exact beyond 64 bits); a `Double` is
    converted by `BigDecimal.valueOf` (shortest decimal representation, the one a JSON parser read), a
    `Float` by `new BigDecimal(Float.toString(f))`: the widening to `double` would give
    `0.30000001192092896` for `0.3f` and `multipleOf(0.1)` would refuse it wrongly;
  - writing, according to the **value** and not the Java type: a whole value (including `25565.0` or
    `BigDecimal("1E+3")`) is written in full digits (`9223372036854775807`, `1000`, never
    `9.223372036854776E18` nor `1E+3`); a non-whole value is written after `stripTrailingZeros()`, with
    `toPlainString()` if its decimal exponent is in [-6, 21], otherwise in scientific notation `1.5E-7`
    (valid JSON syntax). A whole value is always written in digits, whatever its exponent: a whole value
    of 301 digits stays 301 digits, never an exponent. The bounds of an integer shape are stored in
    `BigInteger`, those of a decimal shape in `BigDecimal`;
  - validated data: numbers are `Byte`, `Short`, `Integer`, `Long`, `BigInteger` (integers) and `Float`,
    `Double`, `BigDecimal` (finite decimals). A `NaN` or an infinity (`Float` or `Double`) is classified
    "wrong type" **before** any conversion to `BigDecimal` and is therefore never converted
    (`BigDecimal.valueOf` would throw `NumberFormatException`); the same goes for any other subclass of
    `Number`;
  - integer shape: a decimal value with a zero fractional part gives `decimal-for-integer` (warning), then
    the other constraints are checked on its value; a non-zero fractional part gives `wrong-type`.
- **Rationale**: requirements FR-004 and edge cases; the integer/decimal distinction depends on the Java
  type produced by the reader (night-config reads `25565.0` as a `Double`), and that is exactly what the
  spec wants to flag. JSON Schema (draft-06+) considers `25565.0` as an integer, hence the warning that
  does not change the verdict (consistent with SC-002).
- **Alternatives**: `double` everywhere (loss beyond 2^53); refusal of whole decimals (contrary to the
  spec); accept any `Number` through `toString()` (unpredictable exotic types).

## R7. Text formats

- **Decision**: `StringFormat` = `DATE`, `TIME`, `DATE_TIME`, `URI`, `EMAIL`, `UUID`, `LOCAL_DATE_TIME`,
  `LOCAL_TIME`.
  - The first six are written `"format": "<name>"` and checked strictly: `date` = RFC 3339 full-date with
    calendar check (leap years); `time` = RFC 3339 full-time with a mandatory offset (`T` and `Z` case
    insensitive, leap second 60 admitted only if it falls at 23:59:60 UTC); `date-time` = both; `uri` =
    RFC 3986 absolute URI (mandatory scheme); `email` = RFC 5321 Mailbox (dot-atom or quoted local part,
    domain or IP literal); `uuid` = RFC 4122, 8-4-4-4-12 hexadecimal form, case insensitive. The
    JSON-Schema-Test-Suite (R3) serves as the test reference; in case of divergence with networknt, it
    decides and the divergence is excluded from SC-002 with a comment.
  - `LOCAL_DATE_TIME` and `LOCAL_TIME` are written as a `pattern` (no `format`) and validated by that same
    pattern (FR-009), category `invalid-format`:
    - local date-time: `^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])T([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9](\.[0-9]{1,9})?)?$`
    - local time: `^([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9](\.[0-9]{1,9})?)?$`
    - optional seconds and fraction, because `LocalDateTime.toString()` omits zero seconds; up to 9 digits
      of fraction (Java nanoseconds); `[0-9]` rather than `\d` to have the same semantics in ECMA-262 and
      in `java.util.regex`;
    - strict end of text: with the translation of `$` of R8, `2026-01-01T10:00\n` and `10:00\n` are
      refused (a trailing line break does not pass, as in an editor).
  - A shape cannot combine a local format and an explicit `pattern` (refused at construction): a single
    `pattern` is written.
  - No check recurses once per character (FR-020): `java.util.regex` recurses for each repetition of a
    group, so `uri` and `email` are read by single-pass scanners, and the regular expressions left (dates,
    times, UUID, IP literals) only repeat groups a bounded number of times. A `pattern` of the author is
    matched as is: when its match overflows the stack on a long text, the text gets a `pattern-mismatch`
    whose message says the match could not be decided.
- **Rationale**: clarification Q3; editors and third-party validators ignore unknown formats, so only a
  pattern gives the same verdict everywhere.
- **Alternatives**: home-made formats (`local-date-time`), ignored by editors; `allOf` of two patterns to
  allow the combination (complexity without an identified need).

## R8. Patterns (`pattern`)

- **Decision**: a pattern is interpreted as a regular expression **ECMA-262 with the `u` flag**, as ajv and
  the JSON-Schema-Test-Suite do; the core then compiles it with `java.util.regex.Pattern`, searching
  without anchoring (`find()`). The written schema always keeps the original pattern; before compilation,
  a whitelist check, then a translation:
  - **whitelist**: only the constructs below are accepted; any other is refused at construction
    (`InvalidSchemaException` at the location of the pattern, message naming the construct). General rule:
    when a common meaning is not demonstrated, the construct is refused.
    - outside a class: literals, except the syntax characters (`^ $ \ . * + ? ( ) [ ] { } |`), which are
      written escaped; `/` is not one: a bare `/` is a literal (`^https?://x` is accepted); the escapes
      `\d`, `\D`, `\w`, `\W`, `\s`, `\S`, `\t`, `\n`, `\r`, `\f`, `\xHH`, `\uHHHH`, `\u{…}`; and the
      identity escapes of the syntax characters and of `/` (`\$` is a literal `$`, `\/` a slash). The
      assertions `^` and `$`, `\b` and `\B` (translated below), the wildcard `.` and the alternation `|`
      are also accepted;
    - inside a class: the same escapes, plus `\-`; the assertions `\b` and `\B` are not admitted there
      (they stand for a character in ECMA-262); the ranges (`a-z`); the negation `[^…]`. Any other
      character is a literal there: only `\`, `]` and `[` must be escaped, `-` is the range operator there
      and `^` the negation at the head of the class. `&&` is refused. `[(.$^]` is accepted;
    - groups: `(…)`, `(?:…)`, `(?=…)`, `(?!…)`, `(?<=…)`, `(?<!…)`, `(?<name>…)`;
    - quantifiers: `*`, `+`, `?`, `{n}`, `{n,}`, `{n,m}` and their lazy forms (`*?`, `+?`, `??`, `{n,m}?`);
      a quantifier follows an atom (literal, escape, class, group), never an assertion (`^`, `$`, `\b`,
      `\B`, lookahead, lookbehind) nor another quantifier, except the lazy `?`.
  - **explicit refusals**, which duplicate what the whitelist already discards: unescaped `]` or `}`
    outside a class; `]` right after `[` or `[^`, hence `[]` and `[^]` (empty class and any character in
    ECMA-262), refused **by choice** — Java refuses them anyway; a range whose bound is a shorthand class
    (`[\w-a]`); the backreferences `\1`…`\9` and `\k<name>` (decision: refused, because a group that did
    not participate is the empty string in ECMA-262 and makes Java fail); `\cX` (refused by choice);
    `\p{…}` and `\P{…}` (`\p{L}` is valid and almost identical in both engines: refused **by choice**);
    the inline flags, including `(?i)`, `(?x)` and `(?i:…)` (valid in ES2025, refused **by choice**);
    `\N{…}`, `\b{g}`, the octal escapes (`\01`) and `\0` (NUL in ECMA-262, refused **by choice**); `\A`,
    `\z`, `\Z`, `\G`; the possessive quantifiers (`*+`, `++`, `?+`, `{n,m}+`) and the atomic groups
    (`(?>…)`); `\Q…\E`; the intersection and the nested classes (`[a-z&&[^e]]`, `[a[b]]`); `\h`, `\H`,
    `\v`, `\V`, `\R`, `\X`, `\e`, `\a`; `\x{…}`.
  - **translation** of the common constructs whose meaning differs: unescaped `$` and `.` outside a class.
    `$` becomes the strict end of text (`\z` in Java, i.e. `(?![\s\S])`); `.` becomes
    `[^\n\r\u2028\u2029]` (the `.` of Java also excludes U+0085, ECMA-262 does not); `\$`, `[$]` and `[.]`
    stay literals. `\s` and `\S` become the WhiteSpace + LineTerminator set of ECMA-262 and its complement,
    **including inside a class** (the nested class form is correct on JDK 21, `[^…]` included): `\t`, `\n`,
    `\u000B`, `\f`, `\r`, space, `\u00A0`, `\u1680`, `\u2000`–`\u200A`, `\u2028`, `\u2029`, `\u202F`,
    `\u205F`, `\u3000`, `\uFEFF`; `\u{…}` becomes `\x{…}`. `\b` and `\B` become the assertions built on the
    `\w` of ECMA-262 (`[A-Za-z0-9_]`, which is also the default one of Java): `\b` →
    `(?:(?<=\w)(?!\w)|(?<!\w)(?=\w))`, `\B` → `(?:(?<=\w)(?=\w)|(?<!\w)(?!\w))`. Java indeed treats a
    combining mark as a continuation of the word: `\bcafe\b` does not match `cafe` followed by U+0301
    whereas ECMA-262 matches it, and `e\B` matches `e` followed by U+0301 whereas ECMA-262 does not. `^`
    without multiline and `\w` have the same meaning on both sides.
  - A lookbehind is accepted if `java.util.regex` compiles it: the verdict is then the same as the one of
    ECMA-262 as long as the pattern carries no backreference, and those are refused.
  - Text lengths are counted in code points (`codePointCount`), as JSON Schema does, and not in UTF-16
    units.
- **Rationale**: the "Regular Expressions" section of JSON Schema (draft-07 as well as 2020-12) requires
  valid ECMA-262 patterns, and the editors (VS Code, yaml-language-server, ajv) evaluate them with a
  JavaScript engine. Two divergences are enough to separate the editor from the server: `\A` and `\z`
  (accepted by Java, `SyntaxError` in ECMA-262 with `u`; without `u`, `\Afoo\z` would read "Afooz") and `$`
  (Java accepts `10:00\n` for `^…$`, ECMA-262 does not). Zero dependency; networknt also compiles with the
  JDK engine and rewrites the `$` anchors, so it agrees on `$` but still diverges on `.` (U+0085) and `\s`
  (U+00A0, U+FEFF): the data sets of T050 avoid those characters in the pattern cases, or the divergence is
  listed as an exclusion of SC-002.
- **Alternatives**: keep Java as the reference and document the divergence (refused: the editor would
  contradict the server on patterns it accepts); embedded ECMA-262 engine (refused: dependency or large
  code in a core without runtime dependency).

## R9. Definitions and references

- **Decision**:
  - `SchemaDocument` = root + ordered named definitions (declaration order). Explicit names limited to
    `[A-Za-z0-9._-]+` (no JSON Pointer escaping nor URI encoding to handle, safe for all editors).
  - Every named definition is written (even used only once, even never referenced), then referenced at
    each use (Q4).
  - Automatic extraction: one same **instance** of an anonymous shape (Java identity) encountered at least
    twice during the traversal of the writer (root first, then definitions in order, properties in model
    order) is written as a definition. Generated name = path of its first **written** occurrence, segments
    joined by `.` (`servers.items`, `Server.tags`), the vocabulary of a segment being the name of a property,
    `items` for the items of a list, `items.N` for the N-th item of a tuple, `values` for the values of a
    dictionary, `additionalProperties` for the typed keys of an object, and the name of the definition the
    path starts in, as a prefix. A segment keeps the characters of `[A-Za-z0-9._-]` and turns the others into
    `_`; an empty segment is `_`, and the empty path — an extracted root — is `root`. Suffix `-2`, `-3`… in
    case of collision with an existing name. A path that crosses an extracted shape is written inside its
    definition, so the names below it start from the final name of that definition, suffix included: with a
    named definition `a`, a shape shared by the properties `a` and `b` is `a-2`, and a shared child of it is
    `a-2.c`, never `a.c`; the children of an extracted root start from `root`. The generated definitions are
    written after the named definitions, in order of first encounter. Two distinct but equal instances stay
    written inline. `toBuilder()` keeps the child instances of a container instead of copying them, so two
    distinct objects derived from one base (`base.toBuilder().property("port", …)` and
    `base.toBuilder().description(…)`) share the shape of each property of the base: a shared one is
    extracted (`a.host`, referenced by both `a` and `b`), which is valid output.
  - An instance that is the shape of several named definitions is written under the first of them, and each
    other name is a reference to it. An anonymous occurrence of a named definition is a reference too, so the
    traversal does not descend into it: the path under it is not a path of the written document, and the
    children of the instance are named through the definition (`Server.tags`, never `a.tags`).
  - References: `#/definitions/<name>` (draft-07), `#/$defs/<name>` (2020-12).
  - In draft-07, a `$ref` cannot have neighboring keywords (they are ignored). A reference that carries
    metadata specific to the use (description, default…) or that accepts `null` is therefore written
    `{"description": …, "allOf": [{"$ref": …}]}`, or `anyOf: [{"$ref": …}, {"type": "null"}]` for `null`.
    In 2020-12, the neighbors are allowed as long as there is no exclusion of `null`: `{"$ref": …,
    "description": …}`, `null` goes through `anyOf` in both dialects. A root that is a reference follows
    the same rule.
  - A definition **accepts `null`** if it is `nullable()`, or if it is a `NullSchema` or an `AnySchema`.
  - A non-`nullable` reference whose target definition accepts `null` excludes `null` at the reference, in
    both dialects: `{"description": …, "allOf": [{"$ref": …}, {"not": {"type": "null"}}]}`. A bare `$ref`
    would accept `null`, whereas the validator reports `missing-value` for a non-`nullable` value (FR-023),
    including when the target is an `AnySchema`; the writer excludes `null` the same way. The item `{"not":
    {"type": "null"}}` joins the `allOf` that already carries the neighbors, instead of nesting an `allOf`
    in another; the metadata stay next to `allOf`. A `nullable` reference keeps the `anyOf` form above.
  - Document construction: any reference to a non-existent definition is refused; a cycle of references
    that crosses no container (object, list, tuple, dictionary), like `A = ref(B)` and `B = ref(A)`, is
    refused (it would make the validation loop without consuming data).
- **Rationale**: clarification Q4; deterministic and readable names derived from the structure, stable as
  long as the first occurrence does not move; the `allOf` rule is the standard way to keep the usage
  documentation in draft-07 and VS Code merges `allOf` for the hover.
- **Alternatives**: sequential names `shape1` (unstable and unreadable); structural equality (discarded by
  Q4); neighbors of `$ref` in draft-07 (ignored by conforming validators).

## R10. Paths (RFC 9535 JSONPath)

- **Decision**: immutable `Path`, persistent linked list of `PathSegment` (`Key(String)` / `Index(int)`), so
  creating a child costs O(1). Renderings:
  - `toString()`: root `$`; index `[n]`; key in dotted form `.name` if `name` follows the
    `member-name-shorthand` of RFC 9535 (first character `A-Z a-z _` or ≥ U+0080 outside surrogates,
    following ones the same or `0-9`), otherwise `['…']`;
  - `toNormalizedPath()`: brackets everywhere (`$['servers'][2]['port']`), RFC 9535 normalized form;
  - escaping inside `'…'` (RFC 9535, normalized paths): `\'`, `\\`, `\b \f \n \r \t`, other control
    characters as lowercase `\u00xx`, the rest as is.
- **Rationale**: clarification Q5; a single standard notation, which the JSONPath tools understand, without
  ambiguity between dotted key and nesting.
- **Alternatives**: home-made notation without `$` (non-standard); JSON Pointer (index and numeric key
  confused).

## R11. Validation traversal, cycles and depth

- **Decision**: **iterative** depth-first traversal (explicit stack), in data order (`Map` iteration order,
  list order). For each value: null → type → constraints in a fixed order (format, pattern, length, bounds,
  multiple, enumeration, size, duplicates), then the unknown keys and the children **in the order of the
  data**, as the [report-format contract](contracts/report-format.md#order-and-no-cascade) states it. After
  `wrong-type` or `missing-value`, the constraints of that value are skipped (no cascade). Cyclic data: an identity set of the containers present
  on the current path; a container met again gives a `cyclic-value` anomaly (error) and is not traversed.
  Shared data (the same instance on several paths, a YAML alias): a container validated against a shape
  without a single anomaly is not traversed again when another path leads to it against the same shape,
  so `x = [x', x']` nested forty times costs forty containers, not 2^40 paths. Its result cannot depend on
  the path: a clean traversal checked every value the container reaches, so it reaches no container of a
  path that leads to it. A container with anomalies is traversed on each path, since each occurrence is
  reported at its own path: the report of such data grows with the number of paths.
  JSON equality (enumerations, duplicates) is iterative too. The duplicates of a set are only looked for
  among the previous items of the same hash: a hash of the whole item, iterative, consistent with the
  JSON equality (a number by its value modulo a random prime, whatever its type and its scale; an object
  whatever the order of its keys; a list in order) and keyed by a secret drawn per validator (SipHash-2-4),
  so that no data can be crafted to make its items collide. A set of n distinct items therefore costs
  about n comparisons instead of n², whatever their depth, their size or their texts. A container shared
  by several items is hashed once; a cyclic item is not a JSON value, and is a duplicate only of itself. The validated model is prepared once
  (`Validator.of`) and reusable across threads.
- **Rationale**: FR-020/FR-028 (never an exception, including `StackOverflowError` on very deep data);
  stable report order (FR-021).
- **Alternatives**: recursion with a depth limit (a new category, and an arbitrary limit); report in model
  order (does not follow the data, contrary to FR-021).

## R12. Categories, severities and messages

- **Decision**: `Category` = final class (text code + default severity), equality by code. Core codes
  without prefix (`unknown-key`, …, see [report-format.md](contracts/report-format.md)); integrator codes
  mandatorily prefixed by a namespace `xxx:` (`ntconfig:precision-loss`), which avoids any collision with a
  future core category. `Severity` = enumeration `ERROR`, `WARNING`. `ValidationOptions` replaces the
  severity per category (Q1). Messages in English; for `unknown-key` and `not-in-enum`, the message suggests
  the closest known value (Levenshtein distance ≤ 2 and smaller than the length of the longer of the two
  names, so that `ab` is never suggested for `x`, or equality ignoring case); it is a text, not a field of
  the contract.
- **Rationale**: clarifications Q1 and Q2; NTConfig needs the suggestion (spec 002 FR-043) and it also
  serves third parties.
- **Alternatives**: Java enumeration (discarded by Q2); suggestions left to integrators (each one would
  rewrite them).

## R13. Formatting and tooling

- **Decision**: Spotless Java = `removeUnusedImports` + `forbidWildcardImports` + `cleanthat` +
  `formatAnnotations` + `shortenFullyQualifiedTypes` + the Eclipse formatter (`eclipse()`, profile
  `config/eclipse-formatter.xml`: 160 columns, 4-space indent, 8-space continuation, Javadoc formatted) +
  `tableTestFormatter`; ktlint for Kotlin and `*.gradle.kts`; tests included in the formatting. JUnit 6
  (BOM) for both modules; `kotlin-test-junit5` in test in the Kotlin module. This is the formatter
  constitution 1.2.0 describes, and it supersedes the first version of this decision, which chose
  `palantirJavaFormat`.
- **Rationale**: the constitution requires "Cleanthat and Java formatting" whereas the first configuration
  had no Java formatter. The Eclipse profile takes the values of `.editorconfig` (160 columns, 4 spaces),
  so the build, the editor and ktlint agree on the layout.
- **Alternatives**: `palantirJavaFormat` (chosen first, then refused: fixed 120 columns and structural
  line breaks that disagree with the editor); google-java-format (2 spaces, clashes with the rest).
