# Feature Specification: Full coverage of the JSON Schema vocabulary

**Feature Branch**: `spec/002-json-schema-coverage` (from `main`)

**Created**: 2026-12-25

**Status**: Draft

**Input**: User description: add to the model everything of JSON Schema that spec 001 left out: the obligation of presence (`required`), the logic and composition keywords, the remaining keywords on objects and lists, every standard format and the full pattern syntax, so that the schemas of Minecraft plugins and of any other user of NTSchema, with or without NTConfig, can be expressed, written and validated.

## Role of this spec in the whole

Spec 001 delivered a deliberately small model: typed shapes, the common constraints, definitions and references. Many real schemas, those of Minecraft plugins first of all, rely on what it left out: the logic keywords (`oneOf`, `anyOf`, `if`/`then`/`else`...), required keys, key patterns, and formats such as `hostname` or `ipv4`. This spec extends the model, the writing, the validation, the report and the Kotlin API to the whole assertion and applicator vocabulary of draft-07 and 2020-12, so that the model can express any schema of those two dialects.

NTSchema is a library of its own: the needs of NTConfig are one input among others, never a reason to leave a part of JSON Schema out.

Spec 003 (reading, registry and versions) comes after this one: it reads into the model whatever the model can express, so it can read almost every schema once this spec is delivered.

The contract of spec 001 is extended, never broken: a model built with the API of spec 001 is written, validated and reported exactly as before.

## Clarifications

### Session 2026-12-25

- Q: Is the obligation of presence part of the model, although NTConfig fills absent keys with their defaults? → A: Yes. NTSchema is used without NTConfig too, so the model follows JSON Schema: a property can be required, and its absence is then an anomaly.
- Q: Does this spec come before or after the reading of schemas? → A: Before. The coverage is spec 002 and the reading, registry and versions become spec 003, so that the reading accepts almost every schema as soon as it ships.
- Q: Which dialects, beyond draft-07 and 2020-12? → A: None. Both dialects are covered with all their keywords; draft-04, draft-06 and 2019-09 stay out of scope.
- Q: How does the report describe a value that fails several alternatives (`anyOf`, `oneOf`)? → A: One anomaly at the path of the value ("no alternative matches", or "several alternatives match" for `oneOf`) that holds the anomalies of each alternative. This is an addition to the report format; nothing existing changes.
- Q: Patterns are ECMA-262 in JSON Schema, and spec 001 accepts only a whitelist of constructs common to Java and ECMA-262. Is it widened? → A: Yes: every construct of the ECMA-262 syntax (Unicode mode) that the platform can express is translated with the ECMA-262 meaning, and only the rest is refused, with a message naming the construct. This also gives the `regex` format.
- Q: When every alternative of a composition fixes the same key to its own value (a "type" key choosing between forms), must the report list the anomalies of every alternative? → A: No: the report follows the key. It shows only the alternative the key selects, or, when the key selects none, says which values the key accepts. The verdict does not change; no keyword outside JSON Schema (such as the OpenAPI `discriminator`) is added.

## Actors

- **Plugin developer**: describes the configuration of a Minecraft plugin, whose shape often depends on a mode, a type key or a choice between forms (a text or an object, an item given by name or in full).
- **Integrator developer** (NTConfig and others): translates its own metadata into the model and validates values, possibly with required keys.
- **Third-party developer**: describes any JSON value (a payload, a file of another tool) with the full JSON Schema vocabulary.
- **Kotlin developer**: wants every construct of this spec in the DSL.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Required keys and dependencies between keys (Priority: P1)

A developer marks some properties of an object as required, and states that the presence of a key requires other keys, or a shape for the whole object. A missing required key is reported at the path of the object, naming the key.

**Why this priority**: The most common assertion of real schemas after the types; without it, a large part of the schemas of other tools cannot be expressed at all.

**Independent Test**: Build objects with required keys and dependencies, write them in both dialects, check them against the meta-schemas, and validate values missing keys at several depths; compare each verdict with a reference validator.

**Acceptance Scenarios**:

1. **Given** an object whose `host` and `port` are required, **When** `{"host": "a"}` is validated, **Then** the report contains one "missing key" anomaly at the path of the object, expected `port`.
2. **Given** an object without required keys, **When** an empty object is validated, **Then** no anomaly is produced, exactly as in spec 001.
3. **Given** an object where the presence of `ssl` requires `certificate`, **When** a value holding `ssl` without `certificate` is validated, **Then** a "missing key" anomaly names `certificate` and says that `ssl` requires it.
4. **Given** an object where the presence of `mode` requires a shape for the whole object, **When** a value holding `mode` breaks that shape, **Then** the anomalies of that shape are reported at their paths.
5. **Given** an object with a minimum and a maximum number of properties, **When** a value outside the bounds is validated, **Then** a "wrong size" anomaly is reported.
6. **Given** the dependencies written in draft-07 and in 2020-12, **When** the outputs are compared, **Then** each uses the keywords of its dialect (`dependencies` in draft-07; `dependentRequired` and `dependentSchemas` in 2020-12) and a reference validator gives the same verdicts with both.

---

### User Story 2 - Logic and composition (Priority: P1)

A developer combines shapes: a value must match all of several shapes, at least one, exactly one, or must not match a shape; or the shape that applies depends on a condition (if the `type` key is `"sound"`, then `volume` is required). When the value fails, the report says which alternatives were tried and why each one failed.

**Why this priority**: Plugin configurations are full of "either this form or that one" and "depending on the type, these keys": without logic, those schemas cannot be written, and the user asked for it first.

**Independent Test**: Build models using each logic keyword, nested in each other and with references; validate values that match none, one or several alternatives; compare each verdict with a reference validator, and each branch of the report with a validation against that branch alone.

**Acceptance Scenarios**:

1. **Given** a property that accepts either a text or an object with a `name`, **When** the value `42` is validated, **Then** the report contains one "no alternative matches" anomaly at the path of the property, holding, for each alternative, the anomalies a validation against that alternative alone gives.
2. **Given** a property that must match exactly one of two alternatives, **When** a value matches both, **Then** the report contains a "several alternatives match" anomaly naming the matching alternatives.
3. **Given** a value that must match all of three shapes, **When** it breaks two of them, **Then** the anomalies of those two shapes are reported at their own paths, as if they were one shape.
4. **Given** a shape that the value must not match, **When** the value matches it, **Then** a "forbidden shape" anomaly is reported at its path.
5. **Given** an object where, if `type` is `"sound"`, `volume` is required, and otherwise `item` is required, **When** a `"sound"` value without `volume` is validated, **Then** only the anomalies of the branch that applies are reported, at their paths, and nothing of the other branch.
6. **Given** a matching alternative whose only anomalies are warnings (e.g. `25565.0` for an integer), **When** the value is validated, **Then** the alternative counts as matching, as it does for JSON Schema.
7. **Given** a list of plugin actions, each matching exactly one of ten alternatives that all require the key `type` and fix it to their own constant (`"sound"`, `"message"`, `"command"`, ...), **When** the action `{"type": "sound", "volum": 2}` is validated, **Then** the "no alternative matches" anomaly holds only the anomalies of the `sound` alternative (the missing key `volume`, and the unknown key `volum` if it is closed), names that alternative and the key that selected it, and holds nothing of the nine others.
8. **Given** the same list, **When** the action `{"type": "sond"}` is validated, **Then** the "no alternative matches" anomaly holds a single "value not in enum" anomaly at the path of its `type` key, expected the values of all the alternatives; **When** the action has no `type`, **Then** it holds a single "missing key" anomaly naming `type`, at the path of the action.
9. **Given** logic keywords nested in each other through references and recursive definitions, **When** nested data is validated, **Then** the validation terminates and the anomalies carry their full paths.

---

### User Story 3 - Every standard format (Priority: P1)

A developer uses any format defined by draft-07 or 2020-12 (host names, IP addresses, URI references, IRIs, internationalised e-mail addresses, JSON pointers, URI templates, durations, regular expressions...) and NTSchema checks it as strictly as its RFC states, as it already does for dates and e-mail addresses.

**Why this priority**: Server addresses, host names, IP addresses and durations are everywhere in plugin configurations, and the user asked for the formats together with the logic.

**Independent Test**: For each format, validate a corpus of valid and invalid texts taken from its RFC and from the format tests of the official JSON Schema test suite; compare with a reference validator with format assertion on.

**Acceptance Scenarios**:

1. **Given** a text in the `ipv4` format, **When** `"256.1.1.1"` or `"01.1.1.1"` is validated, **Then** an "invalid format" anomaly is reported; `"192.168.0.1"` is accepted.
2. **Given** a text in the `hostname` format, **When** a label longer than 63 characters is validated, **Then** an "invalid format" anomaly is reported.
3. **Given** a text in the `duration` format, **When** `"PT1H30M"` is validated, **Then** it is accepted, and `"1h30"` is reported.
4. **Given** a text in the `regex` format, **When** a text that is not a valid ECMA-262 regular expression is validated, **Then** an "invalid format" anomaly is reported.
5. **Given** the validation options turning format checking off, **When** an invalid `ipv4` text is validated, **Then** no anomaly is produced, as a validator in annotation mode does.
6. **Given** a format that draft-07 does not define (`duration`, `uuid`), **When** the model is written in draft-07, **Then** the format is written as is, and the validation by NTSchema checks it in both dialects.

---

### User Story 4 - Keys, items and values (Priority: P2)

A developer describes what spec 001 could not: object keys that follow a pattern (`patternProperties`) or a shape (`propertyNames`); a list that must contain at least, or at most, a number of items of a shape (`contains`); a tuple followed by items of a shape; a constant value; a value of several types (a text or an integer) with constraints for each type; a shape without type, whose constraints apply only to the values of their type, as in JSON Schema; the `true` and `false` schemas; and the annotations `readOnly`, `writeOnly`, `$comment` and the content keywords.

**Why this priority**: Common in real schemas (permissions per pattern of key, world names, lists that must hold an admin), but each one is narrower than logic or required keys.

**Independent Test**: Build a model using each construct, write it in both dialects, check the outputs against the meta-schemas, and compare verdicts with a reference validator on data sets.

**Acceptance Scenarios**:

1. **Given** an object whose keys matching `^perm\.` must hold booleans, **When** `{"perm.fly": "yes"}` is validated, **Then** a "wrong type" anomaly is reported at `$['perm.fly']`.
2. **Given** an object whose key names must match `^[a-z_]+$`, **When** a key `World-1` is present, **Then** an "invalid key name" anomaly is reported at the path of the object, found the key.
3. **Given** a list that must contain at least one item with `"role": "admin"`, **When** a list without one is validated, **Then** a "contains" anomaly is reported, expected the minimum, found the count.
4. **Given** a property accepting a text of at most 16 characters or an integer of at least 0, **When** `-1` and a text of 20 characters are validated, **Then** each gives the anomaly of its own type's constraint.
5. **Given** a shape without type holding `minimum: 5`, **When** the text `"abc"` is validated, **Then** no anomaly is produced, since the bound only applies to numbers; **When** `3` is validated, **Then** an "out of range" anomaly is reported.
6. **Given** a constant `"v2"`, **When** `"v3"` is validated, **Then** a "value not in enum" anomaly is reported, expected `"v2"`.
7. **Given** a tuple of a text and an integer followed by booleans, **When** `["a", 1, true, "x"]` is validated, **Then** a "wrong type" anomaly is reported at `$[3]`.

---

### User Story 5 - The full syntax of patterns (Priority: P2)

A developer writes any ECMA-262 pattern, the syntax of JSON Schema, in a pattern or in a pattern of keys: named groups, lookbehind, Unicode property classes, the `\u{...}` escape, and so on. NTSchema gives it the ECMA-262 meaning, even where the platform's own regular expressions differ, and refuses only the constructs it cannot express, with the name of the construct.

**Why this priority**: Patterns written for other tools must keep their meaning; today a pattern outside the whitelist of spec 001 is refused even when it is plain ECMA-262.

**Independent Test**: For a corpus of patterns covering every ECMA-262 construct and the patterns of the official JSON Schema test suite, check that each is either accepted with the same matches as an ECMA-262 engine on a corpus of texts, or refused with a message naming the construct.

**Acceptance Scenarios**:

1. **Given** the pattern `(?<year>\d{4})-\k<year>`, **When** the model is built, **Then** it is accepted and matches as in ECMA-262.
2. **Given** the pattern `\p{Script=Greek}+`, **When** a Greek text is validated, **Then** it matches; a Latin text gives a "pattern mismatch" anomaly.
3. **Given** a pattern whose ECMA-262 meaning differs from the platform's on the same characters (e.g. `\s` and the Unicode spaces, `.` and U+0085, `[^]`), **When** texts on both sides of the difference are validated, **Then** the verdicts are the ECMA-262 ones.
4. **Given** a construct the platform cannot express, **When** the model is built, **Then** it is refused with a message naming the construct and its position in the pattern.
5. **Given** a model of spec 001 whose patterns were all within the whitelist, **When** it is built and used, **Then** nothing changes in its matches or in its written output.

---

### User Story 6 - Dynamic references, anchors and evaluated items (Priority: P3)

A developer uses the advanced keywords of 2020-12: anchors (`$anchor`), identities inside a document, dynamic references (`$dynamicRef`, `$dynamicAnchor`) for extensible recursive shapes, and the keywords on what no other keyword evaluated (`unevaluatedProperties`, `unevaluatedItems`), which close an object across a composition.

**Why this priority**: Needed to express any 2020-12 schema, but rare in configuration schemas; `unevaluatedProperties` is the most common of them, to close an object built with `allOf`.

**Independent Test**: Build models using each construct, write them in 2020-12, check the meta-schema, compare verdicts with a reference validator; write them in draft-07 and check the outcome.

**Acceptance Scenarios**:

1. **Given** an object built from two shapes with `allOf` and closed with `unevaluatedProperties: false`, **When** a value holds a key that no succeeding shape evaluates, **Then** an "unknown key" anomaly is reported; a key evaluated by a shape that succeeds (through its properties, its patterns of keys, its additional properties, a passing alternative, or `if` when it passes) is accepted.
2. **Given** a definition reached through an anchor, **When** it is written and validated, **Then** the reference resolves to the anchored shape.
3. **Given** a model using `unevaluatedProperties`, `unevaluatedItems`, dynamic references and dynamic anchors, a minimum of matching items other than 1 or any maximum of matching items in `contains`, **When** it is written in draft-07, **Then** the writing is refused with a message naming the construct, since draft-07 cannot express it; nothing is dropped silently.

---

### Edge Cases

- A model built with the API of spec 001 only: written, validated and reported byte for byte as before; the keyword order of spec 001 keeps its place, and the new keywords take their place in a documented order.
- A required key whose value is present and `null`: not a "missing key", but the "missing value" of spec 001 if the shape does not accept null.
- A required key that an open or typed object does not declare, or that is among the additional allowed names of a closed object: allowed, as in JSON Schema. A required key, or a key that a dependency requires, that a closed object without patterns of keys forbids (neither declared nor allowed) would make every object invalid: the construction refuses it with an explicit message, on every closed object shape, the object member of a union of types or of a shape without type included. It is a deliberate refusal of a schema that JSON Schema accepts: `{"type": ["object", "integer"], "required": ["a"], "additionalProperties": false}` still accepts integers, and it is refused all the same, as a badly made schema; the documentation lists it with the other deliberate refusals. Through compositions, patterns of keys or unevaluated properties, no such check is made.
- `oneOf` whose alternatives overlap on some values: those values get "several alternatives match", as in JSON Schema; the construction does not try to detect the overlap.
- An alternative that is a reference to a recursive definition: the validation terminates.
- Alternatives selected by a key: the selection follows references to definitions; it applies only when every alternative is an object that requires the key and fixes it to a constant or to an enumeration, when no value of the key is fixed by two alternatives, and when the validated value is an object; otherwise the report holds every alternative, as FR-051 states, including a possible "several alternatives match" (for instance `null` when two alternatives accept it). A selecting key present with the value `null` gives the anomaly that its own shape gives to `null`, "missing value" unless the shape accepts null, as for any key.
- A value that fails an `anyOf` nested inside a `oneOf`: the inner anomaly sits inside the branch of the outer one; the nesting of the report follows the nesting of the model.
- `if` without `then` nor `else`: no direct effect on the verdict, as in JSON Schema, and written back as is; when it passes, the properties and items it evaluates still count as evaluated for `unevaluatedProperties` and `unevaluatedItems` (`{"if": {"properties": {"a": true}}, "unevaluatedProperties": false}` accepts `{"a": 1}`).
- `contains` with a maximum of 0: a list that holds no matching item; `minContains: 0`: `contains` never fails on its minimum, and only the maximum can still fail.
- `propertyNames` with a shape that is not a text shape: every key is a text, so a shape requiring a number makes every non-empty object invalid; accepted, as in JSON Schema.
- A key matched both by `properties` and by `patternProperties`: both shapes apply, as in JSON Schema; the additional properties are those matched by neither.
- `const` and `enum` compare numbers by value (`1` equals `1.0`), as spec 001 does for enumerations.
- A shape of several types with a default: the default must conform to one of the types.
- A format in 2020-12 written for a reader in annotation mode: the written schema is the same; only the validation option decides whether NTSchema checks it.
- `hostname` and `idn-hostname`: a trailing dot, an empty label, a label starting or ending with `-`, a Punycode label that does not decode; checked as their RFCs state.
- `email` and `idn-email`: quoted local parts, IP literals in brackets; checked as RFC 5321 and RFC 6531 state.
- `uri-reference`, `iri-reference`: the empty text is a valid relative reference.
- `json-pointer`: `~0` and `~1` are the only escapes; `relative-json-pointer`: a non-negative integer prefix followed by a JSON pointer or `#`.
- The `regex` format is a check of the ECMA-262 syntax (Unicode mode): a valid ECMA-262 expression that FR-031 cannot translate is still a valid `regex` text.
- A pattern using a backreference to a group that has not matched: matches the empty text, as in ECMA-262.
- An unanchored pattern: searched anywhere in the text, as spec 001 does.

## Requirements *(mandatory)*

### Functional Requirements

**Model**

- **FR-001**: A property of an object MUST be declarable as required. The absence of a required key MUST give a "missing key" anomaly at the path of the object, naming the key. This amends FR-025 of spec 001: an absent property gives no anomaly unless it is required.
- **FR-002**: An object MUST be able to state that the presence of a key requires other keys, or a shape for the whole object; and to bound its number of properties.
- **FR-003**: The model MUST express the logic keywords: all of several shapes, at least one, exactly one, not a shape, and the condition `if`/`then`/`else`, at any depth and through references.
- **FR-004**: An object MUST be able to give a shape to the keys matching a pattern, and a shape to the key names themselves.
- **FR-005**: A list MUST be able to require that at least a minimum, and at most a maximum, of its items match a shape; a tuple MUST be able to be followed by items of a shape, or by any items.
- **FR-006**: The model MUST express a constant, a union of types with constraints for each type, a shape without type whose constraints apply only to the values of their type, and the `true` and `false` schemas at any place a shape is allowed.
- **FR-007**: The model MUST express anchors, identities inside a document, dynamic references and dynamic anchors, and the keywords on unevaluated properties and items.
- **FR-008**: The model MUST carry the annotations `readOnly`, `writeOnly`, `$comment`, `contentEncoding`, `contentMediaType` and `contentSchema`, written as is and never checked.
- **FR-009**: The construction MUST refuse, with an explicit message, a model that cannot be valid or cannot be written: a required key, or a key that a dependency requires, that a closed object without patterns of keys forbids, on every closed object shape (a deliberate refusal, see the edge cases), a minimum above a maximum (of properties, of matching items), a reference whose target resolves to nothing, a pattern refused by FR-031, and the inconsistencies already refused by spec 001. A dynamic reference whose target carries no dynamic anchor is not refused: it acts as a static reference, as 2020-12 states.

**Formats**

- **FR-020**: Every format defined by draft-07 or 2020-12 MUST be supported and checked as strictly as its RFC states: `date-time`, `date`, `time`, `duration`, `email`, `idn-email`, `hostname`, `idn-hostname`, `ipv4`, `ipv6`, `uri`, `uri-reference`, `iri`, `iri-reference`, `uuid`, `uri-template`, `json-pointer`, `relative-json-pointer`, `regex`, plus the local formats of spec 001.
- **FR-021**: A format MUST be written as is in both dialects, including the formats defined only by 2020-12, and checked by NTSchema in both.
- **FR-022**: The validation options MUST allow turning the checking of formats off (annotation mode); by default formats are checked, as in spec 001.

**Patterns**

- **FR-030**: A pattern MUST have the ECMA-262 meaning (Unicode mode), whatever the behaviour of the platform's regular expressions on the same text.
- **FR-031**: Every ECMA-262 construct that the platform can express MUST be accepted; a construct it cannot express MUST be refused when the model is built, with its name and its position in the pattern. A construct the platform compiles but matches differently from ECMA-262 counts as one it cannot express. The whitelist of spec 001 is replaced by this rule; every pattern it accepted stays accepted with the same matches, except those the platform matched wrongly (SC-005).

**Writing**

- **FR-040**: Every new construct MUST be written with the keywords of the chosen dialect, translated where both dialects express it under different keywords (`dependencies` and `dependentRequired`/`dependentSchemas`, `items` as a list with `additionalItems` and `prefixItems` with `items`, `definitions` and `$defs`, a fragment `$id` and `$anchor`, and a reference with neighbours, wrapped in `allOf` in draft-07 as spec 001 already does).
- **FR-041**: A construct that draft-07 cannot express (unevaluated properties or items, dynamic references and dynamic anchors, a minimum of matching items other than 1 or any maximum of matching items, a minimum or maximum of matching items without the shape they count, a shape that carries both the identity of a document and an anchor, which draft-07 both writes as `$id`) MUST make the writing in draft-07 fail with a message naming the construct and its place in the model; nothing may be dropped or approximated. This keeps FR-011 of spec 001: the dialect changes the keywords, never the constraints.
- **FR-042**: Every written schema MUST stay valid against the meta-schema of its dialect, and the output MUST stay deterministic; a model of spec 001 MUST be written byte for byte as before. A composition built in code with exactly the shape of a form spec 001 writes for a reference (`anyOf` of a reference and `null`, `allOf` of a reference and `not null`, and in draft-07 `allOf` of a single reference with neighbours) is written as that form; reading it back (spec 003) gives the reference of spec 001, whose verdict is the same and whose report differs only in form: the anomalies of the reference itself replace the composition anomalies ("no alternative matches", "forbidden shape").

**Validation and report**

- **FR-050**: The validation MUST give, with the default severities, the verdict of a reference validator on the written schema (spec 001, SC-002), for every new construct, in both dialects, with format checking on. The exceptions are the following, and only them: a format that draft-07 does not define and that a draft-07 validator ignores (`duration`) written in draft-07, which NTSchema checks, as FR-021 states; a format case where the reference validator is looser than the reference grammar of the format (its RFC, or the Internet-Draft of `relative-json-pointer`) or differs from it, where NTSchema follows that grammar, as FR-020 states, each such case being listed by the plan with its RFC rule; and, as one of those cases, the index manipulation of `relative-json-pointer` (`0+1`), which NTSchema accepts in both dialects as the grammar of 2020-12 defines it, since a model has one meaning whatever the dialect it is written in.
- **FR-051**: A value that matches no alternative of "at least one" or "exactly one" MUST give one "no alternative matches" anomaly at its path, holding for each alternative the list of anomalies that a validation of the value against that alternative alone gives, except as FR-057 states; a value that matches several alternatives of "exactly one" MUST give a "several alternatives match" anomaly naming the matching alternatives.
- **FR-052**: Whether a shape matches, wherever the verdict of a shape decides another (alternatives, a forbidden shape, the condition of `if`, the items counted by `contains`, the shape of key names, a dependency), MUST be decided with the default severities, whatever the severities replaced in the options: an alternative whose anomalies are only warnings matches, as JSON Schema accepts the value. When a composition succeeds, the anomalies of its matching alternatives and of the branch that applies are reported at their paths; the anomalies of the condition of `if`, of a forbidden shape, of failing alternatives of a successful composition and of the items that `contains` does not count are never reported. Spec 003, FR-034, amends this requirement for the patterns read from a document: a pattern timeout makes the part that holds it undetermined.
- **FR-053**: The anomalies of "all of", of the branch of a condition that applies, and of a shape required by a dependency MUST be reported directly at their paths; each shape is still evaluated alone (a closed object inside "all of" refuses the keys that only the other shapes declare, as in JSON Schema); a value matching a forbidden shape MUST give a "forbidden shape" anomaly; a key name refused by the shape of key names MUST give an "invalid key name" anomaly at the path of the object, found the key; a count of matching items outside its bounds MUST give a "contains" anomaly; a value met by a `false` schema MUST give a "forbidden value" anomaly, except where spec 001 already names the refusal (an undeclared key of a closed object gives "unknown key", an item beyond a closed tuple gives "wrong size").
- **FR-054**: The report format MUST grow by addition only: an anomaly MAY hold the anomalies of each alternative, with the index of the alternative; the anomalies that hold none, and every category of spec 001, keep their form. Integrators MUST be able to build and merge such anomalies too (spec 001, FR-027).
- **FR-055**: The new categories (missing key, no alternative matches, several alternatives match, forbidden shape, invalid key name, contains, forbidden value) MUST be core categories with stable codes and default severity error, replaceable through the options like any other (spec 001, FR-029).
- **FR-056**: The validation MUST keep every guarantee of spec 001: never an exception because of the data, termination on cyclic data and recursive models, anomalies in the order of the data.
- **FR-057**: When every alternative of "at least one" or "exactly one" is an object that requires one same key and declares for it a constant or an enumeration of constants (through references), no value being fixed by two alternatives under the equality of constants and enumerations (`1` equals `1.0`), the report of a failing value that is an object MUST follow that key. The "no alternative matches" anomaly is always given, at the path of the value: when the value of the key selects an alternative, it holds only the anomalies of that alternative and names it with the key; when the key is absent or its value selects no alternative, it holds the anomaly of the key instead of the details of every alternative ("missing key" at the path of the object; "missing value" at the path of the key for `null`, unless the key's shapes accept null; otherwise "value not in enum" at the path of the key, expected the values of all the alternatives). The verdict is the one of FR-051 either way, and "several alternatives match" cannot occur for an object value under these conditions. A value that is not an object is reported as FR-051 states.

**Kotlin and distribution**

- **FR-060**: Every construct of this spec MUST be expressible through the Kotlin API, and the same schema described through both APIs MUST be written identically.
- **FR-061**: The main module MUST keep zero runtime dependency (spec 001, FR-030), including for the formats and for the translation of patterns.

### Key Entities

- **Composition**: a shape made of other shapes: all of, at least one, exactly one, not, condition with its branches.
- **Required key and dependency**: a key whose presence is required, absolutely or because another key is present.
- **Key shape**: the shape given to keys matching a pattern, or to key names themselves.
- **Containment**: a shape some items of a list must match, with a minimum and a maximum count.
- **Union of types**: a shape accepting several types, each with its own constraints; a shape without type accepts every type.
- **Anchor and dynamic reference**: names inside a document that references resolve to, statically or along the dynamic scope.
- **Alternative report**: the anomalies of one alternative, with its index, held by a composition anomaly.
- **Selecting key**: a key that every alternative requires and fixes to its own values, and that the report follows to show a single alternative.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % of the schemas written by the test suite, in each dialect that can express them, are accepted by the official meta-schema of their dialect.
- **SC-002**: For 100 % of the test data sets of every new construct, the verdict of NTSchema is identical to the one of a reference validator applied to the written schema, in both dialects, apart from the exceptions FR-050 lists.
- **SC-003**: For 100 % of the composition anomalies of the test suite outside the selection of FR-057, the anomalies held for each alternative are identical to those of a validation of the value against that alternative alone.
- **SC-004**: For each format, 100 % of the valid and invalid examples of its corpus (from its RFC and from the format tests of the official JSON Schema test suite) get the expected verdict.
- **SC-005**: For 100 % of the patterns of the test corpus, the pattern is either accepted with the same matches as an ECMA-262 engine on the corpus of texts, or refused with a message naming the construct; 100 % of the patterns accepted by spec 001 stay accepted with the same matches, except those the platform matched wrongly (a lookbehind holding more than one unbounded quantifier on one path), which are now refused as FR-031 requires.
- **SC-006**: 100 % of the constructs that draft-07 cannot express make the draft-07 writing fail with a message naming them; none is written approximately.
- **SC-007**: Every model and output of the spec 001 test suite stays byte for byte identical, and every report of that suite stays identical.
- **SC-008**: The validation of data holding 10,000 values, each checked by an "exactly one of three" composition, terminates in less than 300 ms on a common development machine (median of 5 calls after warm-up); the bound of spec 001 (SC-006) still holds for the models of spec 001.
- **SC-009**: Every construct of this spec has a Kotlin form, and for 100 % of the test models described through both APIs the written outputs are identical.
- **SC-010**: The main module still has zero runtime dependency.
- **SC-011**: For 100 % of the object values of the test models whose alternatives are selected by a key and for which the composition fails with the default severities, the "no alternative matches" anomaly is given and holds only the selected alternative, or the anomaly of the key when none is selected, and the verdict equals the one of the reference validator.

## Assumptions

- The reference validator of spec 001 stays the test-only reference for the verdicts; an ECMA-262 engine may be added as a test-only dependency to compare the matches of patterns.
- The official JSON Schema test suite is used as test data, with its licence respected; running it in full needs the reading of schemas, so its complete run is a success criterion of spec 003.
- The exact codes of the new categories, the order of the new keywords in the written output, the form of the alternatives in the report, the order of the anomalies of one value (the new categories included) and the treatment of identical anomalies coming from several parts of "all of" or from several matching alternatives of "at least one" are fixed by the contracts of the plan.
- For the internationalised formats (`idn-hostname`, `idn-email`, `iri`), the rules come from their RFCs and the Unicode data the platform provides; any gap between that data and the current Unicode tables is documented by the plan.
- The cost of a pattern stays unbounded for the patterns built in code, as in spec 001; the time budget of the patterns read from other authors belongs to spec 003.

### Out of scope

- The draft-04, draft-06 and 2019-09 dialects (`$recursiveRef`, `$recursiveAnchor`, boolean `exclusiveMinimum`).
- Custom vocabularies and meta-schemas (`$vocabulary`), and keywords beyond the two official dialects.
- Decoding content to validate it (`contentSchema` is carried as an annotation, never applied).
- Reading a JSON Schema document, references to other documents and versions: spec 003.
- The JSON Schema output formats (flag, basic, detailed, verbose): NTSchema keeps its own report format.
