# Feature Specification: Schema model, JSON Schema writing and generic data validation

**Feature Branch**: `spec/001-schema-model-validation` (from `main`)

**Created**: 2026-12-01

**Status**: Implemented

**Input**: User description: split of the NTConfig roadmap (`NTConfig/docs/roadmap.md`, spec A). Standalone library, usable outside NTConfig and outside night-config, that describes the expected shape of a tree-shaped value, writes it as JSON Schema in the chosen dialect (draft-07 by default, 2020-12 optionally) and validates generic data by producing a precise report (path, reason, expected, found). A separate module provides an idiomatic API for Kotlin.

## Role of this spec in the whole

This spec defines the **shared contract** used by NTConfig: the schema model and the format of the validation report. The NTConfig specs `001-editor-schema` and `002-config-validation` refer to it without redefining it. Any change to this contract happens here.

## Clarifications

### Session 2026-12-01

- Q: Who sets the severity of an anomaly (in particular "unknown key")? → A: Default severities aligned with JSON Schema (unknown key = error, integer expected/decimal found = warning), changeable per category through the validation options.
- Q: Is the list of anomaly categories closed or open to integrators? → A: Open: a category is a stable text code; the core provides its constants, integrators declare theirs; no more generic "custom" category.
- Q: How to describe a date-time or a time without a time zone offset? → A: "local date-time" and "local time" formats of the model, written as a strict `pattern` and validated by that same pattern (category "invalid format"); `date-time` and `time` stay strict RFC 3339.
- Q: When is a shape written as a shared definition rather than inline? → A: Always for a named definition (even used only once); automatically, under a generated deterministic name, for one same anonymous instance used at least twice; never by plain structural equality.
- Q: How is the path of an anomaly written as text? → A: In RFC 9535 JSONPath by default, dotted form when it is allowed (`$.servers[2].port`, `$['view-distance']`, `$['a.b'].port`, root `$`), plus a rendering in RFC 9535 normalized path (`$['servers'][2]['port']`).

## Actors

- **Integrator developer** (NTConfig first of all): produces a schema model from its own metadata, writes it for the editor and uses it to validate data.
- **Third-party developer**: describes by hand the shape of a value (configuration file, payload) without depending on NTConfig.
- **Kotlin developer**: wants to describe a schema with a concise and idiomatic syntax.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Describe a shape and write it as JSON Schema (Priority: P1)

A developer describes, through a construction API, the expected shape of a value: objects with properties, scalar types, enumerations, lists, dictionaries, allowed or disallowed null values, descriptions, default values and constraints. The developer gets the matching JSON schema in draft-07, as JSON text ready to be written to a file and as a generic tree (dictionaries, lists, scalars).

**Why this priority**: It is the building block the schema generation for the editor in NTConfig depends on, and the most direct demonstration of the library.

**Independent Test**: In a project depending only on the main module, build a model covering every type and every constraint, write it, and compare the output to a reference file; check that the produced text is accepted by a draft-07 meta-schema validator.

**Acceptance Scenarios**:

1. **Given** an object with a text property, a bounded integer property, an enumerated property and a list of texts, **When** the model is written, **Then** the output is a valid draft-07 schema that expresses exactly those types, bounds and allowed values.
2. **Given** an object declared closed, **When** it is written, **Then** undeclared properties are forbidden, except the names explicitly allowed in addition (e.g. the `$schema` key).
3. **Given** a dictionary with text keys whose values have a given shape, **When** it is written, **Then** every key is accepted and each value must follow that shape.
4. **Given** a property with a formatted multiline description, **When** it is written, **Then** the output contains a text description and a formatted description that VS Code displays on hover.
5. **Given** a property that accepts the absence of a value, **When** it is written, **Then** the null value is accepted; without that option, it is not.
6. **Given** two successive writings of the same model, **When** the outputs are compared, **Then** they are identical byte for byte (stable property order).

---

### User Story 2 - Validate generic data and get a precise report (Priority: P1)

A developer validates a generic tree-shaped value (dictionaries, lists, texts, numbers, booleans, null) against a schema model and gets a report listing every anomaly, each with its full path, its category, its severity, the expected value, the found value and a readable message.

**Why this priority**: The format of this report is the contract taken up by the NTConfig validation; it must be stable before NTConfig uses it.

**Independent Test**: Prepare a value containing one anomaly of each category at various depths (including inside list items), validate it, and compare the report to an expected list.

**Acceptance Scenarios**:

1. **Given** a value where the item at index 2 of `servers` has `port: "abc"`, **When** it is validated against a model requiring an integer, **Then** the report contains a "wrong type" anomaly at path `$.servers[2].port`, expected "integer", found `"abc"`.
2. **Given** a value carrying N independent anomalies, **When** it is validated, **Then** the report contains exactly N of them.
3. **Given** a conforming value, **When** it is validated, **Then** the report is empty and reports a success.
4. **Given** a value outside the enumeration, **When** it is validated, **Then** the anomaly lists the allowed values.
5. **Given** a text property in the date format and the value `"2026-13-01"`, **When** it is validated, **Then** the report contains an "invalid format" anomaly stating the expected format.
6. **Given** the decimal value `25565.0` for an integer property, **When** it is validated, **Then** the report contains a **warning** (and not an error) "integer expected, decimal found", and the report stays globally successful if it is the only anomaly.
7. **Given** a key containing a dot or a bracket (e.g. `a.b`), **When** an anomaly is reported under that key, **Then** the displayed path distinguishes it unambiguously from a nesting: `$['a.b'].port` (top-level key named `a.b`), and not `$.a.b.port` (keys `a`, then `b`, then `port`).
8. **Given** a property absent from a value, **When** it is validated, **Then** no anomaly is produced unless the property is declared required (spec 002, FR-001); only a value **present and null** for a property that does not accept absence produces the "missing value" anomaly.

---

### User Story 3 - Choose the 2020-12 dialect (Priority: P2)

A developer writes the same model in 2020-12 instead of draft-07, to benefit from the tools that handle it (yaml-language-server in particular). Only the written form changes.

**Why this priority**: Prepares the evolution without rewriting the generation; useful mostly for YAML. draft-07 stays the default because the JSON service built into VS Code does not handle 2020-12 properly.

**Independent Test**: Write a model covering references, tuples and constraints in both dialects; check each output against the meta-schema of its dialect and check that validating a data set gives the same result with both outputs in a third-party validator.

**Acceptance Scenarios**:

1. **Given** a model containing shared definitions, **When** it is written in draft-07 then in 2020-12, **Then** each output uses the definitions keyword and the dialect declaration specific to its version.
2. **Given** no dialect specified, **When** the model is written, **Then** draft-07 is used.
3. **Given** one same data set, **When** it is validated by a third-party validator against each of the two outputs, **Then** the two verdicts are identical.

---

### User Story 4 - Shared definitions and recursive shapes (Priority: P2)

A developer reuses one same shape in several places and describes recursive shapes (a section that contains sections of the same type). The writing produces references instead of duplicating, and the validation terminates on deeply nested data.

**Why this priority**: Essential for the real configuration models generated by NTConfig (reused sections, trees).

**Independent Test**: Describe a recursive node, write it, check the presence of a reference and the absence of duplication; validate data nested 50 levels deep.

**Acceptance Scenarios**:

1. **Given** a shape used in three places, **When** the model is written, **Then** it appears once as a definition and three times as a reference.
2. **Given** a named definition used only once, **When** the model is written, **Then** it appears as a definition and is referenced.
3. **Given** two distinct but identical anonymous shapes, **When** the model is written, **Then** each one is written inline.
4. **Given** a recursive shape, **When** the model is written and then used to validate nested data, **Then** the writing and the validation terminate and the anomalies carry their full path.

---

### User Story 5 - Idiomatic Kotlin API (Priority: P3)

A Kotlin developer describes a schema with a concise declarative syntax (nested blocks, named parameters), in a separate module that builds on the main module.

**Why this priority**: Comfort for Kotlin users, without imposing the Kotlin runtime on the others.

**Independent Test**: Describe the same schema through the main API and through the Kotlin API; the two written outputs are identical.

**Acceptance Scenarios**:

1. **Given** the same schema described with both APIs, **When** both are written, **Then** the outputs are identical.
2. **Given** a project that only uses the main module, **When** its dependencies are resolved, **Then** the Kotlin runtime is not part of them.

---

### Edge Cases

- Bounds at the limits of 64-bit integers (e.g. 9223372036854775807): written exactly, without rounding through a conversion to decimal.
- Very large numbers or scientific notation, integer/decimal distinction for numeric values that are whole but written in decimal form.
- Texts containing characters to escape in JSON (quotes, line breaks, control characters, Unicode outside the basic plane).
- Invalid text pattern declared in the model: rejected when the model is built, not at validation. A pattern outside the whitelist of the common ECMA-262/Java constructs (Java construct with no equivalent: `\A`, possessive quantifier, atomic group…) is rejected too, with the name of the refused construct.
- Inconsistent bounds (min > max): rejected when the model is built.
- Default value that does not follow the declared shape: rejected when the model is built.
- Data containing types outside the generic model (arbitrary object): reported as "wrong type" with the name of the found type, without exception.
- Cyclic data (a list that contains itself): detected, reported, without an infinite loop.
- Local date-time `2026-02-31T10:00:00`: accepted (the pattern does not check the calendar), as by a third-party validator; `2026-13-01T10:00:00` is an "invalid format". A standard date-time without offset is an "invalid format". A trailing line break (`2026-01-01T10:00\n`) is an "invalid format": the pattern is anchored on the end of the text, as in an editor.
- Empty keys, keys containing `.`, `[`, `]`, `-`, apostrophes or quotes in paths: bracket notation with RFC 9535 escaping (`$['']`, `$['it\'s']`).
- Very large number of anomalies: the report stays complete.

## Requirements *(mandatory)*

### Functional Requirements

**Model and construction**

- **FR-001**: The library MUST allow describing: text, integer, decimal, boolean, null, enumeration of values, object (named and ordered properties), list (shape of the items), set (list without duplicates), tuple (positional shapes), dictionary with text keys (shape of the values), and free shape ("any value").
- **FR-002**: Each shape MUST be able to carry: title, text description, formatted description, default value, examples, "null value accepted" flag and "deprecated" flag.
- **FR-003**: An object MUST be declarable as closed (undeclared properties forbidden), open, or typed (undeclared properties subject to a shape), and list additional allowed property names when it is closed.
- **FR-004**: The following constraints MUST be expressible: inclusive and exclusive numeric bounds (exact up to the limits of 64-bit integers and beyond), multiple of, text format (date, time, date-time, address, e-mail address, unique identifier, in the strict sense of their RFC: time and date-time with a time zone offset; plus local date-time and local time, without offset), text pattern, minimum/maximum text length, minimum/maximum list size.
- **FR-005**: The model MUST support reusable named definitions and references to them, including recursive ones.
- **FR-006**: The construction MUST reject, with an explicit message, an inconsistent model: invalid pattern or pattern outside the whitelist of the ECMA-262/Java constructs (the message names the refused construct), inverted bounds, non-conforming default value, reference to a non-existent definition.
- **FR-007**: The built model MUST be immutable.
- **FR-008**: The model MUST allow attaching named extension keywords (e.g. metadata specific to an editor) that are copied as is when writing.
- **FR-009**: The "local date-time" and "local time" formats MUST be written as a strict text pattern (bounded fields: month 01–12, day 01–31, hour 00–23, etc.), and validated by that same pattern, without any additional calendar check; a non-conforming value is reported as "invalid format" with the expected format. The standard formats stay validated according to their RFC.

**Writing**

- **FR-010**: The library MUST write a model as JSON Schema draft-07 (default) and 2020-12.
- **FR-011**: The choice of dialect MUST NOT change anything but the written keywords (dialect declaration, definitions, tuples, etc.), never the constraints expressed.
- **FR-012**: The writing MUST produce either indented JSON text or a generic tree (dictionaries, lists, scalars).
- **FR-013**: The formatted description MUST be written under the keyword recognized by VS Code for the formatted display on hover, in addition to the text description.
- **FR-014**: The output MUST be deterministic: same model, same dialect, same text.
- **FR-015**: Every named definition MUST be written as a definition and referenced at each use, even if it is used only once. One same instance of an anonymous shape used at least twice MUST be extracted automatically as a definition, under a name generated deterministically (same model, same name) and without collision with the explicit names; two distinct but structurally identical anonymous shapes stay written inline.
- **FR-016**: The "deprecated" flag MUST be written in draft-07 under the extension keyword recognized by VS Code to display a deprecation message, and in 2020-12 under the standard keyword in addition to that message.

**Validation and report (shared contract)**

- **FR-020**: The library MUST validate a generic value (dictionaries with text keys, lists, texts, numbers, booleans, null) against a model and return a report, without throwing an exception for a non-conforming value.
- **FR-021**: The report MUST contain every detected anomaly, in the traversal order of the value.
- **FR-022**: Each anomaly MUST carry: a path (sequence of segments, each one a key or an index), a category, a severity (error or warning), the expected value (readable text), the found value, and a readable message in English.
- **FR-023**: The categories MUST form an open set: a category is identified by a stable text code, the core provides at minimum missing value (null for a shape that does not accept it), unknown key, wrong type, out of bounds, invalid format, pattern mismatch, wrong length, wrong size, duplicate, value not in enum and integer expected/decimal found (warning), and an integrator MUST be able to declare its own categories (e.g. `ntconfig:precision-loss`) without modification of the core. Adding a category to the core is not a break of the contract.
- **FR-024**: The path MUST have a default textual representation that is a valid JSONPath expression (RFC 9535) designating exactly the value: root `$`, index `[2]`, dotted form `.name` when the name follows the shorthand syntax of RFC 9535 (letters, digits and `_`, no leading digit; non-ASCII allowed), otherwise bracket and apostrophe notation with the escaping of RFC 9535 (e.g. `$.servers[2].port`, `$['view-distance']`, `$['a.b'].port`, `$['']`). The path MUST also provide its RFC 9535 normalized form (brackets everywhere: `$['servers'][2]['port']`).
- **FR-025**: A property absent from the value MUST NOT produce an anomaly; the obligation of presence is not a notion of the model. Amended by [spec 002](../002-json-schema-coverage/spec.md), FR-001: a property declared required gives a "missing key" anomaly when it is absent.
- **FR-026**: The report MUST report a global success if and only if it contains no anomaly of severity "error".
- **FR-027**: Integrators MUST be able to build anomalies and reports themselves in the same format, and to merge several reports, to add their own checks to them.
- **FR-028**: The validation MUST terminate on recursive models and on cyclic data.
- **FR-029**: Each category MUST have a default severity aligned with the JSON Schema verdict of the written schema: error for every anomaly that makes the value invalid according to JSON Schema (including "unknown key"), warning for "integer expected, decimal found" (which JSON Schema accepts as an integer). The validation options MUST allow replacing the severity of a given category (e.g. "unknown key" as a warning), without modifying the model; SC-002 is measured with the default severities.

**Distribution**

- **FR-030**: The main module MUST NOT require any library at run time, including the runtime of a language other than the one of the platform.
- **FR-031**: The Kotlin API MUST be shipped in a separate module that depends on the main module.

### Key Entities

- **Shape (schema node)**: description of an expected value (type, constraints, metadata). Immutable.
- **Definition**: named shape (explicitly, or automatically for a reused anonymous instance), reusable, target of references.
- **Dialect**: JSON Schema version targeted when writing (draft-07, 2020-12).
- **Path**: sequence of key/index segments leading to a value in the data; text rendering in RFC 9535 JSONPath (shorthand form by default, normalized form on request).
- **Category**: stable text code identifying the nature of an anomaly; open set (core categories + categories declared by integrators), each one with a default severity.
- **Anomaly**: path, category, severity, expected, found, message.
- **Validation report**: ordered list of anomalies, global success, mergeable.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 100 % of the schemas produced by the test suite are accepted by the official meta-schema of their dialect.
- **SC-002**: For 100 % of the test data sets, the verdict (conforming / non-conforming) of the library is identical to the one of a third-party reference JSON Schema validator applied to the written schema.
- **SC-003**: For a data set containing N independent anomalies, the report contains exactly N of them, each with the right path.
- **SC-004**: The main module has zero runtime dependency.
- **SC-005**: A third-party developer describes, writes and uses to validate a configuration schema of about twenty keys in less than 15 minutes, starting from the documentation and an example.
- **SC-006**: The validation of data holding 10,000 values terminates in less than 100 ms on a common development machine, measured as the median of 5 calls after warm-up. The first call of a fresh JVM, slowed by class loading and the JIT, is reported but not bound.

## Assumptions

- Integrators (NTConfig) translate their own metadata into a schema model; the library reads no annotation and no class.
- The reference validator for SC-002 is a test-only tool, never a dependency of the library.
- The report messages are in English; any translation is up to the integrator, from the category and the values.
- The main module is written in the language of the platform (Java), to satisfy FR-030 and stay consistent with the core of NTConfig; the Kotlin API is a layer on top.

### Out of scope

- Reading or interpreting a third-party JSON Schema (the schema is produced, not consumed). Covered by [spec 003](../003-schema-reading-registry/spec.md).
- The conditional composition and polymorphism keywords (`if/then/else`, `oneOf` with a discriminator, `dependentRequired`, `unevaluatedProperties`, `$dynamicRef`) in this first version. Covered by [spec 002](../002-json-schema-coverage/spec.md), except the discriminator of `oneOf`, which JSON Schema does not define.
- The obligation of presence of a property (`required`). Covered by [spec 002](../002-json-schema-coverage/spec.md).
- The draft-04 and 2019-09 dialects.
- Line numbers in the anomalies (the generic value carries none).
- Schema generation from classes by reflection (that is the role of integrators, like NTConfig).
