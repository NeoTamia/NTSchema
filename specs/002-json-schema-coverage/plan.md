# Implementation Plan: Full coverage of the JSON Schema vocabulary

**Branch**: `plan/002-json-schema-coverage` (on `spec/002-json-schema-coverage`) | **Date**: 2026-12-25 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-json-schema-coverage/spec.md`

## Summary

Spec 002 brings the model, the writer, the validator, the report and the Kotlin DSL to the whole assertion
and applicator vocabulary of draft-07 and 2020-12, without changing a single output or report of a model
built with the API of spec 001 (SC-007), and without any runtime dependency (FR-061).

The approach, decided in [research.md](research.md):

- **Model** (R1 to R5): the typed shapes of spec 001 stay, and gain the keywords of their JSON type
  (`required`, dependencies, patterns of keys, key names, `contains`, tuple rest modes…). Every shape gains a
  common part: the logic (`allOf`, `anyOf`, `oneOf`, `not`, `if`/`then`/`else`), the anchors and the new
  annotations. Three shapes join the sealed hierarchy: `UnionSchema` (several types or none, with typed
  members), `ConstSchema` and `VerdictSchema` (`true`/`false`). That is a `!` for exhaustive switches, marked
  and announced. Resources are documents: a `SchemaDocument` can be embedded as a definition, with its own
  `$id` and definitions, which is what `$dynamicRef` needs and what spec 003 will reuse for its embedding.
- **Writing** (R6 to R8): one keyword order that keeps every keyword of spec 001 in its relative place; the
  dialect translations (`dependencies`, `items`/`additionalItems`, anchors); a `DialectException` listing
  every construct draft-07 cannot express; three compositions written as the spec 001 reference form they
  spell (FR-042).
- **Validation** (R9 to R12, R14): the iterative traversal of spec 001 gains *frames* (the evaluation of a
  part, with its verdict decided with the default severities, its anomalies and its annotations) and a
  `Join` task that combines them; models of spec 001 never create a frame. Annotations are collected only
  where an unevaluated keyword needs them; dynamic references follow a scope of documents; key selection
  (FR-057) evaluates one alternative instead of all; in-place reference cycles are refused at construction,
  so every validation terminates.
- **Report** (R13): seven new core categories, anomalies that hold the anomalies of each alternative (full
  paths) and the selection of FR-057, data order across merged parts, identical anomalies once, indented held
  lines in `format()`.
- **Formats and patterns** (R15 to R19): every format of FR-020 as a scanner, IDNA2008 with the Unicode data
  the JDK gives plus generated UCD 15.0.0 tables for what it lacks (never `java.net.IDN`, which is IDNA2003);
  one ECMA-262 parser in Unicode mode serving the `regex` format and a translator to `java.util.regex` with
  the ECMA-262 meaning, which replaces the whitelist of spec 001 without changing any pattern it accepted.
- **Tests** (R21): networknt 3.0.9 stays the reference validator, now with a test-only regular expression
  factory that compiles every pattern through GraalJS with the `u` flag, in both dialects (networknt's own
  factory drops `u` before 2019-09); GraalJS (test only) is also the ECMA-262 oracle of the matching
  semantics of the patterns and of the `regex` format, the Unicode property values being checked against
  the UCD 15.0.0 files; format
  corpora from the RFCs and the official suite; curated suite cases checked four ways; no test-only reader
  (spec 003 runs the full suite).

## Technical Context

**Language/Version**: Java 21 (core, Gradle toolchain); Kotlin 2.5.0 for `modules/kotlin` (catalog).

**Primary Dependencies**: none at runtime for `core` (unchanged). `kotlin`: `core` + `kotlin-stdlib` as
`api` (unchanged). Test, core only: JUnit 6.1.3 (BOM), networknt `json-schema-validator` 3.0.9, Jackson 3.1.8
(both present), and new: GraalJS 25.0.1 (`org.graalvm.sdk:graal-sdk`, `org.graalvm.js:js-language`,
`org.graalvm.truffle:truffle-runtime`, the optional dependencies networknt 3.0.9 lists for its GraalJS
support), its polyglot context set to `js.ecmascript-version=2025`.

**Storage**: N/A (library). Test resources gain RFC corpora, more suite excerpts (same pinned tag), the UCD
15.0.0 data files the generator reads, and the IANA IDNA derived property table for Unicode 15.0.0.

**Testing**: JUnit Platform; Java tests in the core, Kotlin tests in the DSL module; goldens, meta-schema
conformance, verdict parity with networknt in both dialects, differential pattern tests against GraalJS,
`performanceTest` for SC-006 and SC-008.

**Target Platform**: any JVM 21+, Minecraft environments included: no reflection, no `ServiceLoader`, no
logging, no dependency (unchanged). The Unicode-dependent checks are exact on JDK 21 (Unicode 15.0) and
documented for later JDKs (R16, R24).

**Project Type**: multi-module library (Gradle), unchanged layout.

**Performance Goals**: SC-008: 10,000 values each checked by a `oneOf` of three in < 300 ms (median of 5
after warm-up); SC-006 of spec 001 (10,000 values < 100 ms) still holds for its models.

**Constraints**: SC-007 byte-identical outputs and reports for spec 001 models; deterministic output;
iterative validation, never an exception because of the data, termination on cyclic data and recursive
models (FR-056); exact ECMA-262 meaning of patterns (FR-030); every written schema valid against its
meta-schema (SC-001).

**Scale/Scope**: 6 user stories, about 45 keywords across two dialects, 3 new shapes, 7 new
categories, 13 new formats, the full ECMA-262 pattern grammar; delivered in eleven PR-sized phases (R22).

No `NEEDS CLARIFICATION` remains: every open technical point is decided in [research.md](research.md).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / constraint | Check in this plan | Status |
|---|---|---|
| I. Zero runtime dependency in the core | Formats, Punycode, IDNA and the pattern translator are written in `internal`; the Unicode data the JDK lacks is a generated Java table, not a library; GraalJS, networknt and Jackson stay `testImplementation`, checked by `verifyNoRuntimeDependencies` and the POM test (SC-010). | ✅ |
| II. Java for the core, Kotlin as a layer | Everything is in the Java core; each DSL function calls one core builder method; no Kotlin in `modules/core`. | ✅ |
| III. Stable and shared contract | The model stays immutable; the report grows by addition only (FR-054); integrators build held alternatives and selections with the public builder. The new permits of `Schema`/`SchemaBuilder` are an incompatible change for exhaustive switches: marked `!` with a `BREAKING CHANGE:` footer, which the release notes of release-please carry, and announced to NTConfig (R1, "Open points"). Everything else is additive (contracts/java-api.md, Compatibility). | ✅ (with the `!` of R1) |
| IV. Conforming and deterministic output | Every new golden and generated schema is checked against its meta-schema; the keyword order is fixed (R6); draft-07 refuses instead of approximating (R7); the validation returns a complete report and never throws (R9, R12); the library still reads no annotation and no class. | ✅ |
| V. Tests first | Every phase starts with failing tests (goldens, data sets, suite cases); verdicts compared with networknt in both dialects (SC-002); pattern matches compared with an ECMA-262 engine (SC-005). | ✅ |
| Java 21 toolchain, conventions in `buildSrc` untouched | Only `gradle/libs.versions.toml` and the module scripts change (GraalJS test dependencies in `modules/core`; nothing in `modules/kotlin`). | ✅ |
| Spotless, OpenRewrite `UpgradeToJava21` | Unchanged gates; the generated Unicode table is formatted like any source (or kept as a resource read at class initialisation if its size makes the formatter slow, decided at implementation, both zero-dependency). | ✅ |
| `final` everywhere, Javadoc/KDoc on every public API | Unchanged rules; `-Xdoclint:all` and `explicitApi()` enforce them. | ✅ |
| Dependencies in `gradle/libs.versions.toml` | `graaljs = "25.0.1"` and its three libraries added to the catalog. | ✅ |
| No fat JAR for libraries | Unchanged. | ✅ |

No gap: the Complexity Tracking section stays empty.

**Post-design re-check (Phase 1)**: the contracts add no dependency, no reflection and no public record other
than the frozen single-component markers of `TupleSchema.Rest` (same rule as `ObjectSchema.Additional`).
`Reference`, `Logic`, `Anomaly.Alternative`, `Anomaly.Selection` and `DialectException.Refusal` are final
classes so they can grow. The only incompatible change of the core is the one Principle III allows with a `!` (R1); the Kotlin
module is unreleased and makes no binary-compatibility promise before 1.0 (R20). ✅

## Project Structure

### Documentation (this feature)

```text
specs/002-json-schema-coverage/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0: decisions R1 to R24
├── data-model.md        # Phase 1: entities added to spec 001's
├── quickstart.md        # Phase 1: verification scenarios
├── contracts/
│   ├── java-api.md          # additions to the public API of the core
│   ├── json-schema-output.md# keyword mapping, order, dialects, refusals, FR-042 forms
│   ├── report-format.md     # new categories, held alternatives, order, duplicates, format()
│   ├── kotlin-dsl.md        # additions to the DSL
│   ├── patterns.md          # ECMA-262 inventory: translated, refused, syntax errors
│   └── formats.md           # every format with its RFC rule
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
gradle/libs.versions.toml                     # + graaljs 25.0.1 (graal-sdk, js-language, truffle-runtime)

modules/core/
├── build.gradle.kts                          # + GraalJS testImplementation; test JVM property for GraalJS warnings
└── src/
    ├── main/java/re/neotamia/schema/
    │   ├── Schema.java, SchemaBuilder.java   # permits, logic, anchors, annotations
    │   ├── Logic.java, Reference.java        # new
    │   ├── UnionSchema.java, ConstSchema.java, VerdictSchema.java   # new shapes
    │   ├── ObjectSchema.java, ArraySchema.java, TupleSchema.java, MapSchema.java,
    │   │   EnumSchema.java, RefSchema.java, Metadata.java, Schemas.java, StringFormat.java  # extended
    │   ├── SchemaDocument.java               # embedded documents, new build rules
    │   ├── write/      SchemaWriter.java, DialectException.java (new)
    │   ├── validate/   Anomaly.java (+ Alternative, Selection), Category.java, ValidationOptions.java,
    │   │               ValidationReport.java
    │   └── internal/
    │       ├── TreeWriter.java               # order, new keywords, documents, FR-042 forms
    │       ├── DialectCheck.java             # new: draft-07 refusals, run before writing
    │       ├── DefinitionPlanner.java        # planned per document
    │       ├── ModelGraph.java               # new: walk of every shape, resources, resolutions, in-place cycles
    │       ├── Traversal.java                # frames and joins
    │       ├── Frame.java, Prepared.java     # new: per-part evaluation; facts computed at Validator.of
    │       ├── Patterns.java                 # same entry point, now parser + translator
    │       ├── regex/      EcmaParser.java, EcmaNode.java, JavaTranslator.java       # new
    │       ├── Formats.java                  # dispatch, spec 001 checks kept
    │       ├── format/     Durations, Hostnames, Idna, Punycode, IpAddresses, Iris,
    │       │               UriTemplates, JsonPointers (new)
    │       └── unicode/    UnicodeTables.java (generated), CaseFolding.java (new)
    └── test/
        ├── java/re/neotamia/schema/
        │   ├── testing/    NetworkntReferenceValidator, UnicodeRegularExpressionFactory (networknt
        │   │               patterns as `new RegExp(p, "u")`), GraalJs (ECMA-262 oracle, ES2025),
        │   │               LegacyPatterns (spec 001 translator, oracle of SC-005), SuiteCase, SuiteCatalog
        │   ├── internal/regex/    EcmaParserTest, EcmaPatternsTest, EcmaDifferentialTest,
        │   │                      LegacyPatternsDifferentialTest
        │   ├── internal/unicode/  UnicodeTablesGenerator, UnicodeTablesTest
        │   ├── internal/format/   PunycodeTest, IdnTablesTest
        │   ├── internal/          ModelGraphTest, FrameTest
        │   └── …                  RequiredKeysTest, DependenciesTest, CompositionTest, KeySelectionTest,
        │                          AlternativeReportTest, ReferenceFormsTest, LogicModelTest, ConstSchemaTest,
        │                          InPlaceCycleTest, KeyShapesTest, ContainsTest, TupleRestTest, AnnotationsTest,
        │                          UnionSchemaTest, VerdictSchemaTest, UnevaluatedTest, DynamicScopeTest,
        │                          EmbeddedDocumentTest, DialectRefusalTest, SuiteCaseTest,
        │                          CompositionPerformanceTest (tag performance)
        └── resources/
            ├── test-suite/{draft7,draft2020-12}/…   # more files, same pinned tag, README table extended
            ├── rfc-corpora/<format>.json             # examples of each RFC section, with the section
            ├── ucd/15.0.0/…                           # CaseFolding, DerivedCoreProperties, PropList,
            │                                          # DerivedBinaryProperties, DerivedNormalizationProps,
            │                                          # emoji-data, Scripts, ScriptExtensions,
            │                                          # DerivedGeneralCategory, HangulSyllableType,
            │                                          # DerivedJoiningType, DerivedCombiningClass, licence
            ├── iana/idna-tables-15.0.0.csv            # derived property oracle, with its source
            ├── golden/<case>.<dialect>.json           # new cases only; spec 001 goldens untouched
            └── datasets/<case>/{valid,invalid}/*.json

modules/kotlin/
├── build.gradle.kts                          # unchanged
└── src/
    ├── main/kotlin/re/neotamia/schema/kotlin/   # Builders.kt (MetaScope additions, new factories),
    │                                            # Scopes.kt (ArrayScope, TupleScope, MapScope)
    └── test/kotlin/re/neotamia/schema/kotlin/   # DSL ↔ Java equivalence on every new golden

README.md                                     # new constructs, IDN note, `!` of the sealed hierarchy
```

**Structure Decision**: the two modules of spec 001, unchanged layout. New internal code is grouped in
sub-packages of `internal` (`regex`, `format`, `unicode`), all documented as "not an API" and excluded from
the published Javadoc like `internal` itself.

## Delivery phases (input of `/speckit-tasks`)

Eleven phases, the same as [research.md](research.md) R22. Each phase is one PR, green on its own (`build`,
`performanceTest`, the goldens and reports of spec 001), and brings its Java API, its Kotlin forms, its
goldens, data sets and suite cases, and the draft-07 refusal of every construct it introduces (FR-041: no
phase ever writes one of its constructs approximately in draft-07).

| Phase | Stories | Content | Based on |
|---|---|---|---|
| 1 | US1 (P1) | Frames and `Join` in `Traversal` (exercised by `dependentSchemas`, plus internal tests of the merge, the deduplication and the verdict with the default severities); `ModelGraph` replacing the ad hoc walks; `required`, `requiredProperty`, dependencies (one key may hold both kinds), property counts, `missing-key`; keyword order of R6; dependency translations; `DialectCheck` and `DialectException` with an empty refusal list | - |
| 2 | US2 (P1) | `Logic` on every shape (`then`/`otherwise` kept without `when`), `ConstSchema`, the composition categories, held alternatives and selection (R13, R14), data-order merge, no cascade, in-place cycle refusal, FR-042 forms, `CompositionPerformanceTest` (SC-008) | 1 |
| 3a | US3 (P1) | ECMA-262 2025 parser (R17), `regex` format, `checkFormats`, GraalJS harness (`UnicodeRegularExpressionFactory` in networknt, ES2025 oracle context) | 2 |
| 3b | US3 | `duration`, `ipv4`, `ipv6`, `uri-reference`, `iri`, `iri-reference`, `uri-template`, `json-pointer`, `relative-json-pointer`, `hostname` without A-label decoding, their corpora and the FR-050 exception list; the `xn--` cases of the `hostname` corpus (A-label decoding, CONTEXTJ, CONTEXTO) are added in 3c, so that 3b is green on its own | 3a |
| 3c | US3 | UCD generator and Unicode tables, Punycode, IDNA2008, A-labels of `hostname`, `idn-hostname`, `idn-email`, IANA cross-check | 3b |
| 4 | US4 (P2) | `patternProperties`, `propertyNames`, `contains` and bounds (kept without `contains`), tuple rest modes and bounds, `UnionSchema`, `VerdictSchema`, enumerations of containers, the annotations of R2; draft-07 refusals of `minContains`/`maxContains` | 3c |
| 5 | US5 (P2) | translator of R18, Script_Extensions and binary property tables added to the generator, `i` case closure, `LegacyPatterns`, SC-005 and the GraalJS differential corpus | 4 |
| 6a | US6 (P3) | embedded documents, anchors, static `Reference` kinds; draft-07 refusal of a shape with both a document `$id` and an anchor | 5 |
| 6b | US6 | annotation collection, `unevaluatedProperties`, `unevaluatedItems`; their draft-07 refusals | 6a |
| 6c | US6 | dynamic anchors and references (current or another document), dynamic scope; their draft-07 refusals | 6b |
| 7 | - | README, AGENTS.md, the `BREAKING CHANGE:` footers of R1 checked (release-please builds the release notes from them), quickstart run end to end | 6c |

The phases form one linear stack (`gh stack`) in this order: each is based on the previous one and holds
everything below it (6c needs the `unevaluated*` of 6b and the `contains` bounds of 4; 5 needs the
`patternProperties` of 4). The `!` commits are the ones of phases 2 (`ConstSchema`) and 4
(`UnionSchema`, `VerdictSchema`).

## Exceptions of FR-050 (verdict parity with the reference validator)

FR-050, as amended, lets NTSchema's verdict differ from networknt's in three cases only. `ReferenceVerdictTest`
holds this list, each entry with its RFC rule; the corpora of phases 3a to 3c complete it.

| Case | networknt 3.0.9 | NTSchema, with the rule |
|---|---|---|
| `duration` written in draft-07 | ignored (not a draft-07 format) | checked, FR-021 |
| `duration` | elements not chained: accepts `P1Y2D`, `PT1H2S` (non-strict variant: also signs and fractions) | refused: RFC 3339 Appendix A ABNF |
| `hostname` | no total length bound; `xn--` labels not decoded | RFC 1123 §2.1 (253 octets); RFC 5890 §2.3.2.1 (an A-label decodes into a valid U-label) |
| `json-pointer` | refuses `#` in a reference token | accepted: RFC 6901 §3 (`unescaped` includes U+0023) |
| `relative-json-pointer` | -01 grammar: refuses `0+1`, refuses `#` in tokens | draft-bhutton-relative-json-pointer-00 §3, in both dialects (the draft-07 acceptance of `0+1` is the named exception of the amendment) |
| `uri-template` | accepts the space, `'` and `\` in literals | refused: RFC 6570 §2.1 `literals` |

## Open points

- **NTConfig to inform** (outside this repository): the new permits of `Schema` (`!`), the new categories
  (its reports may now hold `missing-key` and composition anomalies), `checkFormats`, and that an object can
  now require keys. To carry into `NTConfig/docs/roadmap.md` (constitution, "Development flow").
- **Spec 003, list of deliberate refusals** (the parent thread updates it on the spec 003 branch): the
  construction refusals of specs 001 and 002 for schemas that JSON Schema accepts.
  - Spec 001: a default that does not conform to its shape; `minLength > maxLength`; an empty numeric
    interval (`minimum > maximum`, `minimum` 5 with `exclusiveMaximum` 5, and the like); `minItems > maxItems`;
    `minProperties > maxProperties` of a dictionary; an `enum` that is empty or holds two equal values (JSON
    equality); a cycle of references without a container (`A = ref B`, `B = ref A`); a number written with
    more than 10,000 digits; a definition name outside `[A-Za-z0-9._-]+`; a document `$id` with a non-empty
    fragment, refused in draft-07 too.
  - Spec 002: a required key, or a key a dependency requires, that a closed object without
    `patternProperties` forbids (absent from `properties`, `additionalProperties: false`), on every closed
    object shape, the object member of a type list included
    (`{"type": ["object", "integer"], "required": ["a"], "additionalProperties": false}`); `minProperties > maxProperties` of an object;
    `minContains > maxContains`, with or without `contains`; `minItems > maxItems` of a tuple (a `maxItems` consistent with the prefix of a closed tuple is accepted); a closed tuple
    whose `minItems` exceeds its prefix items; a cycle of in-place parts (references, `allOf`, `anyOf`,
    `oneOf`, `not`, `if`/`then`/`else`, dependent schemas, type members) that never descends into the value,
    which extends the cycle rule of spec 001; an anchor name outside `[A-Za-z][-A-Za-z0-9._]*` (2020-12 also
    allows a leading `_`); a reference from an embedded resource to another resource when the root document
    has no absolute `$id` (a reader can supply the retrieval URI as that `$id`); the patterns R18 refuses (a
    backreference to a group inside a lookaround outside the negative-lookaround case, a backreference inside
    a lookbehind, under an `i` modifier or to a group in a repeated quantifier, a lookbehind whose
    translation `Pattern.compile` refuses, such as `(?<=(?:ab)+)c`, a lookbehind with more than one unbounded quantifier, or one inside an alternation or a quantified group or beside a variable-length part (`(?<=\d+\.\d+)x`, which Java compiles but matches wrongly), a quantifier count above 2147483647), which spec 003's FR-007 covers already
    under "a construct the platform cannot express".
- **Choice to confirm at review**: anchors and `$id` live only on documents and definitions (R4); spec 003
  reads an inline one as a definition with a reference in its place.
- **To verify when the phase starts**: GraalJS 25.0.1 on the JDK 21 toolchain in interpreter mode, with
  `js.ecmascript-version=2025` (fallback: the newest version networknt accepts that runs on JDK 21); the
  availability of the IANA derived property table for Unicode 15.0.0 (fallback: the table computed from the
  UCD files by the RFC 5892 algorithm, checked against the IDN cases of the suite only).

## Complexity Tracking

No gap to the constitution.
