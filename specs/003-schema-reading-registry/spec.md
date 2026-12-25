# Feature Specification: Schema reading, registry of shared documents and versioned schemas

**Feature Branch**: `spec/003-schema-reading-registry` (from `main`, after spec 002)

**Created**: 2026-12-25

**Status**: Draft

**Input**: User description: read JSON Schema documents back into the NTSchema model (import), resolve cross-document `$ref` by `$id` through a schema registry (shared stable definitions published online, e.g. the Spigot/Bukkit `Material` enumeration, a shared "item" definition of the NeoTamia menu plugin), and version schemas with NTConfig's `config-version` so that the changes between configuration versions are covered. Policy for the keywords the model does not represent.

## Role of this spec in the whole

Specs 001 and 002 produce schemas and never consume them. This spec makes the model readable, so that schemas can be shared between projects and kept per version:

- a definition published once (an enumeration of game materials, the shape of a menu item) is reused by every plugin through a reference instead of a copy;
- each version of a configuration has its schema, NTSchema can tell what changed between two versions, and it validates a value against the schema of the version the value declares.

The model, the writing and the report format of specs 001 and 002 stay the shared contract; this spec extends them without changing what they already promise. It covers the "reading a third-party JSON Schema" item of the out-of-scope list of spec 001.

This spec comes after spec 002, which brings the model to the whole assertion and applicator vocabulary of draft-07 and 2020-12. The reading therefore accepts almost every schema of those two dialects, and refuses only what stays outside the model: the other dialects, custom vocabularies, a keyword that only the other dialect defines and that takes part in the verdict, and the few constructs that the construction refuses on purpose (FR-007), such as a default that does not conform to its shape, which an integrator filling absent keys would otherwise write into files.

NTConfig adopts the rule of FR-020 to name its versioned schema files, through an update of its own spec. NTConfig consumes this spec in `001-editor-schema` (shared definitions in the written schemas, name of the versioned schema files) and `002-config-validation` (validation against the schema of the file's version).

## Clarifications

### Session 2026-12-25

- Q: Where does NTSchema find a document referenced by `$id`? → A: Local first, then online: the documents supplied by the application (resources, a folder, documents in memory) are searched first, then the online registry is queried over HTTPS, and every downloaded document is kept in a local cache. A server without network works from the supplied documents and the cache. (The cache is therefore searched before the network: see FR-012.)
- Q: What happens to a keyword the model does not represent (`oneOf`, `patternProperties`, `if`/`then`/`else`, `$dynamicRef`, ...) when a document is read? → A: A keyword that changes the verdict is refused, with its location in the document, so that a read model never validates differently from a real validator. The unknown annotations (`$comment`, `x-` keywords, `readOnly`) are kept and written back as is. Later the same day, the coverage of the whole vocabulary was moved into spec 002, before this spec: the keywords named in the question are now part of the model and read, and the rule applies to what stays outside it.
- Q: What does NTSchema bring to versioning, beyond the schema per version that NTConfig already writes? → A: Identity, comparison and automatic choice: a document carries a version that is part of its identity and the registry resolves an exact version; two schemas can be compared into a list of changes, each classified by its effect on existing values; and a value can be validated against the schema of the version it declares.
- Q: Must the cost of a pattern read from an imported document be bounded? → A: Yes: each evaluation of an imported pattern has a time budget, and exceeding it gives a dedicated anomaly instead of freezing the validation. The validation options can raise the budget, lower it, extend it to the patterns built in code, or lift it.
- Q: JSON Schema accepts a `default` that does not conform to its shape, and a document whose minimum of matching items is above its maximum. Must reading accept them? → A: No: badly made schemas are refused on purpose. The refusal says that JSON Schema would accept the document and why NTSchema does not, and the documentation lists every deliberate refusal.
- Q: In draft-07, the keywords beside a `$ref` are ignored by validators, though authors often expect them to apply. How is such a document read? → A: Faithfully: the neighbours are ignored as draft-07 states, kept and written back in draft-07, and the reading warns about each of them. Writing that model in 2020-12, where they would apply, fails with an error naming them.

## Actors

- **Integrator developer** (NTConfig first of all): loads the schema of a configuration, its shared definitions and its previous versions, and validates files against the right version.
- **Publisher of shared definitions**: writes a definition once (in code or as a JSON Schema document), gives it a stable identity and a version, and publishes it to the online registry.
- **Plugin developer**: references a published definition from the schema of its own configuration instead of copying it.
- **Server administrator** (indirectly): runs a server that may have no network access; their files must still be validated.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Read a JSON Schema document into the model (Priority: P1)

A developer gives NTSchema a JSON Schema document, as JSON text or as a generic tree, in draft-07 or 2020-12, and gets back the schema model of specs 001 and 002: the same model they could have built in code, ready to be written, compared or used to validate.

**Why this priority**: Every other story of this spec needs it: a shared definition, a previous version and a registry entry all arrive as documents to read.

**Independent Test**: Write every model of the test suites of specs 001 and 002 in each dialect that can express it, read each output back, write it again, and compare the two texts byte for byte; run the official JSON Schema test suite of both dialects through the reading and the validation; read a set of third-party documents and compare the verdicts of the read model with those of a reference validator on data sets.

**Acceptance Scenarios**:

1. **Given** a document written by NTSchema from a model, including its nullable references, its references with neighbours and its exclusions of `null`, **When** it is read then written again in the same dialect, **Then** the two texts are identical byte for byte.
2. **Given** a third-party draft-07 document using `required`, `oneOf`, `if`/`then`/`else`, `patternProperties` and the `hostname` format, **When** it is read, **Then** the model validates every data set with the same verdict as a reference validator applied to the original document.
3. **Given** a draft-07 document holding `prefixItems` (a keyword only 2020-12 defines) in the shape of the property `mode`, **When** it is read, **Then** the reading is refused with a message naming the keyword `prefixItems` and its location `/properties/mode/prefixItems`, and no model is returned.
4. **Given** a document carrying `$comment`, `readOnly` and an unknown `x-editor-hint` keyword, **When** it is read then written, **Then** all three are kept and written back unchanged.
5. **Given** a document declaring a dialect other than draft-07 and 2020-12 (e.g. draft-04), **When** it is read, **Then** the reading is refused with a message naming the declared dialect.
6. **Given** a document carrying several refused keywords, **When** it is read, **Then** the refusal lists every one of them with its location, not only the first.
7. **Given** a document holding a pattern with a construct the platform cannot express (spec 002, FR-031), **When** it is read, **Then** the reading is refused at the location of the pattern, naming the construct.

---

### User Story 2 - Reference shared definitions through a registry (Priority: P1)

A plugin developer references, from their own schema, a definition published by someone else (for instance the `Material` enumeration of a Minecraft version, or the "item" shape of the NeoTamia menu plugin). NTSchema finds the referenced document by its `$id`: first among the documents the application supplies, then in the local cache, then in the online registry, and keeps every downloaded document in that cache. The reference can be written from code or come from a document being read.

**Why this priority**: It is the reason for reading schemas at all: a stable definition is published once and reused everywhere instead of being copied into every plugin.

**Independent Test**: Publish two documents on a local test server; load a schema referencing both, once with network (they are downloaded and cached), then with the server stopped (they come from the cache), then with an empty cache and no server (the loading fails with a message naming the missing `$id` and the sources tried).

**Acceptance Scenarios**:

1. **Given** a schema whose property `icon` references the `$id` of a published `Material` document, **When** the schema is loaded with an empty cache and network access, **Then** the document is downloaded, stored in the cache, and a value `icon: "DIAMOND_SWORD"` validates while `icon: "DIAMOND_SORD"` gives a "value not in enum" anomaly at `$.icon`.
2. **Given** the same schema and the document already in the cache, **When** it is loaded without network access, **Then** the loading succeeds without any network request.
3. **Given** a document supplied by the application under the same `$id` as an online one, **When** the schema is loaded, **Then** the supplied document is used and the registry is not queried.
4. **Given** a referenced `$id` found nowhere, **When** the schema is loaded, **Then** the loading fails with a message naming the `$id`, the document and location that reference it, and each source tried.
5. **Given** a downloaded document whose declared `$id` differs from the requested one, **When** it is received, **Then** it is refused and not cached.
6. **Given** two documents that reference each other (recursive shapes across documents), **When** they are loaded and used to validate nested data, **Then** the loading and the validation terminate.
7. **Given** a model referencing an external definition, **When** it is written with the default options, **Then** the output contains a reference to the external `$id`; **When** it is written with the embedding option, **Then** the external definitions are copied into the definitions of the output and the output references nothing outside itself.
8. **Given** a schema already loaded, **When** a value is validated against it, **Then** the validation makes no network request.

---

### User Story 3 - Version a schema and compare two versions (Priority: P2)

A publisher or an integrator gives each version of a schema an identity made of a family and a version (the values NTConfig's `config-version` accepts: an integer or a semantic version `major.minor.patch`). The registry resolves an exact version. Between two versions, NTSchema lists what changed, and says for each change whether a value valid under the old version may become invalid under the new one.

**Why this priority**: The migrations of NTConfig need to know which changes break existing files; without this, the only check is to run the new schema on every file.

**Independent Test**: Build pairs of versions covering each kind of change; compare them and check the list of changes and their classification; for each change classified as breaking, check that the test suite holds a value valid under the old version and invalid under the new one.

**Acceptance Scenarios**:

1. **Given** a family `menu-item` in versions `1` and `2`, **When** a reference designates version `1`, **Then** the registry resolves version `1`, never another one.
2. **Given** version 2 that removes the key `lore` from a closed object, **When** versions 1 and 2 are compared, **Then** the list contains a "property removed" change at `/properties/lore`, classified as breaking.
3. **Given** version 2 that widens the bound of `amount` from a maximum of 64 to 99, **When** compared, **Then** the change is classified as compatible.
4. **Given** version 2 that only changes descriptions and examples, **When** compared, **Then** every change is classified as annotation only, and the comparison reports that no value changes verdict.
5. **Given** version 2 that changes a pattern, **When** compared, **Then** the change is classified as undetermined (the effect of two patterns on all texts cannot be decided), not as compatible.
6. **Given** version 2 that adds a property `x` of type integer to an open object, **When** compared, **Then** the change is classified as breaking, since `x: "abc"` was accepted by version 1 and is refused by version 2.
7. **Given** the same two versions compared twice, **When** the lists are compared, **Then** they are identical, in the same order.

---

### User Story 4 - Validate a value against the schema of its version (Priority: P2)

An integrator validates a configuration file without knowing in advance which version it is in. NTSchema reads the version the value declares under a configured key (for instance `config-version`), finds the schema of that version in the registry, and validates the value against it.

**Why this priority**: A file left in an older version must be checked against its own schema, not reported wrongly by the newest one; this is the server-side counterpart of the schema reference per version that NTConfig writes for the editor.

**Independent Test**: With versions 1, 2 and 3 of a family in the registry, validate values declaring each version and compare each report with a direct validation against the matching version; validate a value without version key, one declaring an unknown version, and one whose version document cannot be obtained.

**Acceptance Scenarios**:

1. **Given** a value declaring `config-version: 2`, **When** it is validated against the family, **Then** the report is identical to a direct validation against version 2.
2. **Given** a value without the version key, **When** it is validated, **Then** the default version supplied by the integrator is used, as NTConfig does today.
3. **Given** a value declaring a version absent from every source, **When** it is validated, **Then** the report contains an "unknown version" anomaly at the path of the version key, found the declared version, and no exception is thrown.
4. **Given** a version key holding a list, **When** it is validated, **Then** the report contains a "wrong type" anomaly at the path of the version key; **Given** the text `"v2"`, **Then** it contains an "invalid format" anomaly expecting an integer or `major.minor.patch`.
5. **Given** a declared version whose document cannot be obtained (a source fails, e.g. a download timeout) or is refused (a refused keyword), **When** it is validated, **Then** the report contains a "schema unavailable" anomaly at the path of the version key, with the reason, and no exception is thrown.

---

### User Story 5 - Bound the time of an imported pattern (Priority: P3)

A server validates files against schemas that come from the registry, written by authors other than its own developer. A pattern with catastrophic backtracking (e.g. `^(a+)+$`) must not freeze the validation: each evaluation of an imported pattern has a time budget, and a value that exceeds it gets a dedicated anomaly. The integrator can change the budget.

**Why this priority**: Only reachable once documents are read from other authors; the risk is a frozen server, not a wrong verdict.

**Independent Test**: Read a document holding `^(a+)+$`, validate a text of 40 `a` followed by `!`, and measure the time and the report; repeat with a raised budget, with the budget lifted on a harmless pattern, with the budget extended to a pattern built in code, and with a list of 1,000 such texts.

**Acceptance Scenarios**:

1. **Given** an imported pattern `^(a+)+$` and the value `"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!"`, **When** it is validated with the default budget, **Then** the validation returns within twice the budget, with a "pattern timeout" anomaly at the path of the value, expected the pattern, found the value.
2. **Given** a raised budget in the validation options, **When** a slow but finite pattern is validated, **Then** it completes and gives its normal verdict.
3. **Given** a pattern built in code, **When** it is validated with the default options, **Then** no budget applies to it, as in specs 001 and 002; **When** the options extend the budget to every pattern, **Then** it applies.
4. **Given** the budget lifted in the options, **When** an imported pattern is validated, **Then** no budget applies.
5. **Given** a list of 1,000 texts checked by the same catastrophic pattern, **When** it is validated, **Then** the validation returns within twice the budget plus the time of a validation without that pattern, the first text carries a "pattern timeout" anomaly and each of the 999 others a "pattern not evaluated" anomaly.

---

### Edge Cases

- `$schema` absent from a document: the dialect given by the caller is used, draft-07 when none is given, as for writing. The usual spellings of the two dialect URIs (with or without the trailing `#`, `http` or `https`) are recognised.
- JSON text that repeats a key in one object, holds a number of more digits than the writer of spec 001 accepts (10,000, stated in its data model and its contract of JSON Schema output), or nests deeper than the limit the plan fixes: refused at reading, with the location, so that reading never exhausts memory or the stack. NTSchema never writes such a text, so the round trip of FR-005 is unaffected.
- `type` holding a list: `[T, "null"]` for a single type `T` is read as `T` accepting null (the form spec 001 writes); any other list is read as the union of types of spec 002.
- `format` naming a format no standard defines (`color`, `minecraft-id`): kept as an annotation and not checked, as reference validators do.
- A pattern equal character for character to the pattern spec 001 writes for the local date-time or the local time: read back as that local format, so that its anomalies keep the "invalid format" category; any other pattern is read as a pattern.
- `definitions` in a 2020-12 document and `$defs` in a draft-07 document: both read as definitions, an exception to the rule on the keywords of the other dialect, as the writing of the other dialect would keep them as such.
- A keyword that takes part in the verdict and that only the other dialect defines (`prefixItems`, `dependentRequired`, `dependentSchemas`, `unevaluatedProperties`, `unevaluatedItems`, `minContains`, `maxContains`, `$anchor`, `$dynamicRef`, `$dynamicAnchor` in a draft-07 document; `dependencies`, `additionalItems` and `items` holding a list in a 2020-12 document): refused, since a validator of the document's dialect ignores it while writing in the other dialect would turn it into a check. An annotation keyword of the other dialect (`contentSchema` in draft-07, as spec 002 writes it) is read as an annotation.
- A keyword that neither draft-07 nor 2020-12 defines but draft-04, draft-06 or 2019-09 does (`$recursiveRef`, a boolean `exclusiveMinimum`): refused, as the document was most likely written for that dialect; any other unknown keyword is an annotation (FR-004).
- The forms spec 001 writes for a reference (`anyOf` of a reference and `{"type": "null"}`, `allOf` of a reference and `{"not": {"type": "null"}}`, the draft-07 `allOf` wrapping a reference with neighbours): read as the reference of spec 001, never as a composition of spec 002.
- A `$ref` with a JSON Pointer fragment into another document (`.../item/2.json#/$defs/lore`): resolved into that definition; a pointer to nothing is a loading failure naming the pointer.
- A `$ref` with sibling keywords: in 2020-12, the siblings apply together with the reference, as that dialect states. In draft-07, outside the forms spec 001 writes, they are ignored as draft-07 states: kept on the model and written back in draft-07, never checked, and the reading gives a warning for each one that would take part in the verdict in 2020-12 (FR-008).
- A relative `$ref` (including `#/definitions/X`): resolved against the base URI of the document, its `$id` or, without one, the location it was read from. A `$id` or an anchor placed inline in a subschema, which the model of spec 002 holds only on documents and definitions, is read as a definition carrying it, with a reference in its place, so that the base URI, the dynamic scope and the verdict are kept. A `$id` inside a subschema changes the base URI of what it holds, except in draft-07 beside a `$ref`, where it is ignored like every sibling of a reference (it does not change the base URI, and it is kept and written back as is), and anchors (a draft-07 `$id` that is only a fragment, `$anchor`) are read as the anchors of spec 002; the embedding of FR-018 keeps the `$id` of each copied document, so that its own relative references keep resolving.
- Two `$id` that differ only by an empty fragment (`a.json#` and `a.json`) designate the same document. A document `$id` with a non-empty fragment is refused in both dialects: the meta-schema of 2020-12 forbids it, and in draft-07 the model refuses it too (FR-007).
- Two supplied documents with the same `$id`: refused when the sources are set up, naming both origins.
- A downloaded document larger than the size limit, an answer that is not JSON, a redirect to plain HTTP, a timeout: the download fails with the reason, nothing is cached.
- A `$id` using plain `http`: not downloaded unless the integrator allows it; a supplied or cached document with that `$id` is still used.
- A cache directory that cannot be written: the loading still succeeds with the downloaded document, and the failure to cache is reported to the integrator, not thrown.
- Versions compared as NTConfig's `config-version` compares them: `1` and `1.0.0` are the same version, and the integer `2` and the text `"2"` are the same version. A text that is neither an integer nor `major.minor.patch` (`"v2"`, `"1.0"`) is not a version. A decimal (`2.0`, `2.5`) is not a version either: this deliberately departs from NTConfig, which today keeps the integer part of any number, because truncating `2.5` to `2` would validate a file against a version it does not declare.
- Comparing two schemas of different families: allowed; the comparison does not require a common family. Renaming a definition without changing its shape is not a change. The comparison terminates on recursive definitions.
- Classification of common changes (for the default severities):
  - an enumeration value removed: breaking; added: compatible;
  - a bound tightened: breaking; loosened: compatible;
  - integer widened to decimal: compatible; decimal narrowed to integer: breaking;
  - null newly accepted: compatible; no longer accepted: breaking;
  - a property added to a closed object: compatible, unless its name was among the additional allowed names, then compared like a change of shape;
  - a property added to an open object: breaking, unless its shape accepts every value; to a typed object: compared with the shape of the undeclared properties;
  - an object closed: breaking; opened: compatible;
  - a key made required: breaking; no longer required: compatible;
  - an alternative added to "at least one of": compatible; removed: breaking; any change of "exactly one of", of a condition or of a forbidden shape: undetermined unless the library can prove its class;
  - a default, a description, an example or an annotation changed: annotation only.

## Requirements *(mandatory)*

### Functional Requirements

**Reading**

- **FR-001**: The library MUST read a JSON Schema document, given as JSON text or as a generic tree, in draft-07 and 2020-12, into the schema model of specs 001 and 002.
- **FR-002**: The dialect MUST be taken from the `$schema` of the document; without it, from the dialect given by the caller; without either, draft-07. Any other declared dialect MUST be refused.
- **FR-003**: Reading MUST accept every keyword of the dialect of the document that the model of specs 001 and 002 expresses, with the meaning that dialect gives it, and the annotations of FR-004. It MUST refuse: a keyword that takes part in the verdict and that only the other dialect defines, a keyword that neither draft-07 nor 2020-12 defines but draft-04, draft-06 or 2019-09 does, a custom vocabulary or meta-schema, and any construct that the construction of specs 001 and 002 refuses. A `$vocabulary` that names only the standard vocabularies is accepted, and the official meta-schemas of both dialects are built-in documents of the registry. Every refusal MUST be listed with its keyword and its location in the document (JSON Pointer), in a single refusal.
- **FR-004**: The annotations the model carries (`title`, `description`, `default`, `examples`, `deprecated`, the editor keywords spec 001 writes, and those of spec 002, FR-008) MUST be read into the model. A `format` that no standard defines, and every keyword that neither dialect nor an older one defines, MUST be kept on the shape that carries it and written back unchanged, as a preserved annotation when its name falls outside the extension-name rule of spec 001, as an extension keyword otherwise.
- **FR-005**: For every document written by NTSchema, reading it then writing it again in the same dialect MUST give the same text byte for byte.
- **FR-006**: A model read from a document MUST be accepted by the same validation as a model built in code; for the forms the model represents, its verdict MUST be the one of a reference validator on the original document, measured with format assertion on, as in spec 002 by default, a format no standard defines being ignored, with the exception of spec 002, FR-050.
- **FR-007**: Reading MUST refuse with an explicit message a document that the construction of specs 001 and 002 would refuse (invalid pattern or construct the platform cannot express, inverted bounds, a minimum of matching items above the maximum, non-conforming default, reference to nothing), naming its location in the document as a JSON Pointer. The refusals of a document that JSON Schema accepts are deliberate: a default that does not conform to its shape; an empty interval of any pair of bounds (lengths, numbers, items, properties, matching items, a closed tuple whose minimum of items exceeds its prefix); an enumeration that is empty or repeats a value; a required key, or a key a dependency requires, that a closed object without patterns of keys forbids, on any closed object shape, a union member included; a cycle of references or of in-place parts (compositions, conditions, dependencies, union members) that never descends into the value; a number of more than 10,000 digits; a definition or anchor name outside the names the model allows; a reference between embedded resources when the root has no absolute `$id` and no retrieval location; a document `$id` with a non-empty fragment, in draft-07 too; and the pattern constructs the platform cannot express. The plans of specs 001 and 002 hold the exact rule of each. Their message MUST say that JSON Schema would accept the document and why NTSchema refuses it, and the documentation of the library MUST list each of them.
- **FR-008**: Reading MUST return, with the model, the list of its warnings, each with its location (JSON Pointer) and a message; a warning never stops the reading. The neighbours of a draft-07 reference that would take part in the verdict in 2020-12 MUST each give a warning, saying that draft-07 ignores them. A model holding such ignored neighbours MUST be written back unchanged in draft-07, and its writing in 2020-12 MUST fail with an error naming each of them, so that their meaning never changes silently.

**Identity and registry**

- **FR-010**: A document MUST be able to carry an identity (`$id`), written and read back; a document resolvable through the registry MUST have an absolute `$id`.
- **FR-011**: A model MUST be able to reference a definition of another document by its `$id`, with an optional JSON Pointer fragment, whether the model is built in code or read.
- **FR-012**: The references to other documents MUST be resolved when the document is loaded, through an ordered list of sources: first the documents supplied by the application (in memory, resources, a folder), then the local cache, then the online registry. The first source that holds the `$id` wins. The checks that spec 001 runs when a document is built and that depend on a referenced definition (the target exists, a default conforms to its shape) run at loading for the external references; a document whose external references are not loaded is refused by the creation of a validator, as a programming error, in the same way as a `null` document in spec 001.
- **FR-013**: The online registry MUST be queried over HTTPS only, unless the integrator allows plain HTTP; a download MUST be bounded in time and in size; a downloaded document MUST declare the `$id` that was requested, compared after removing an empty fragment, and is refused otherwise.
- **FR-014**: Every accepted downloaded document MUST be stored in the local cache, unless the cache cannot be written, in which case the loading still succeeds and the failure is reported to the integrator (Edge Cases), and a document found in the cache MUST be used without network access. A cached document is never refreshed implicitly: a published version does not change, and refreshing an unversioned document is an explicit action of the integrator.
- **FR-015**: A failed resolution MUST fail the loading with a message naming the missing `$id`, the document and location that reference it, and each source tried with its reason.
- **FR-016**: Resolution MUST terminate on documents that reference each other, and the validation MUST terminate on the recursive shapes they form.
- **FR-017**: The validation against a loaded schema MUST make no network request and keep the guarantees of spec 001 (never an exception because of the data). Only the validation against a family (FR-024) may query the registry.
- **FR-018**: Writing MUST keep the references to other documents as references to their `$id` by default, and MUST offer an option that copies the referenced definitions into the definitions of the output, under deterministic names, so that the output references nothing outside itself.
- **FR-019**: The whole of this spec MUST keep the main module free of any runtime dependency (spec 001, FR-030): the download uses only what the platform provides.

**Versions**

- **FR-020**: A document MUST be able to carry a family and a version (an integer, or a text holding an integer or `major.minor.patch`; a decimal is refused, departing from NTConfig, which keeps its integer part), written so that the output stays valid against the meta-schema of its dialect. The versioned `$id` MUST be derived from the family and the version by a documented deterministic rule, which writes the version in one canonical form so that equal versions (FR-021) give the same `$id`, and so that a version can be located without listing the registry; the rule MUST be public, so that an integrator (NTConfig, for the versioned schema files of its `001-editor-schema`, FR-024) names its files with it and the editor and the server resolve the same document.
- **FR-021**: A reference to a family and a version MUST resolve exactly that version. Among the values this spec accepts as versions, two versions MUST be equal exactly when NTConfig's `config-version` considers them equal (`1` and `1.0.0`, `2` and `"2"`).
- **FR-022**: The library MUST compare two schemas and return the list of their changes, in a deterministic order, each with its location, its kind (property added or removed, type changed, bound tightened or loosened, enumeration value added or removed, pattern or format changed, closedness changed, nullability changed, annotation changed, ...), its old and new values, and its class: **breaking** (a value exists whose report is a success under the old schema and not under the new one, with the default severities), **compatible** (every value whose report is a success under the old schema still is under the new one), **annotation only** (no report changes), or **undetermined** (the library cannot decide, e.g. two patterns).
- **FR-023**: The comparison MUST never classify as compatible or annotation only a change it cannot prove to be so, and MUST terminate on recursive definitions.
- **FR-024**: The library MUST validate a value against a family: it reads the version under a key configured by the integrator, uses the default version supplied by the integrator when the key is absent, obtains the schema of that version through the registry, and validates the value against it.
- **FR-025**: In a validation against a family, nothing MUST be thrown because of the value or of the registry: a declared version that every source answers as absent gives an "unknown version" anomaly; a version document that a source failed to provide (unreachable, timeout, invalid answer) or that reading refused gives a "schema unavailable" anomaly with the reason; a version key holding neither an integer nor a text, a decimal included (`2.0`, `2.5`), gives a "wrong type" anomaly expecting an integer or a text; a text that is not a version gives an "invalid format" anomaly. Each is reported at the path of the version key, as an error by default.

**Pattern budget**

- **FR-030**: Each evaluation of a pattern read from a document MUST be bounded by a time budget; a value whose evaluation exceeds it MUST give a "pattern timeout" anomaly (error by default) at its path, and the validation MUST go on with the rest of the value.
- **FR-031**: A pattern that has exceeded its budget once in a validation MUST NOT be evaluated again in that validation: each later value it applies to gets a "pattern not evaluated" anomaly at once, which names the earlier timeout, so that a catastrophic pattern costs one budget per validation, not one per value, and no value is reported as having timed out when it did not.
- **FR-032**: The validation options MUST allow changing the budget, lifting it, and extending it to the patterns built in code; by default it applies only to the patterns read from a document.
- **FR-033**: The categories "unknown version", "schema unavailable", "pattern timeout" and "pattern not evaluated" MUST be core categories with stable codes, whose severity the options can replace like any other (spec 001, FR-029).
- **FR-034**: This amends spec 002, FR-052 for the patterns read from a document. A "pattern timeout" or a "pattern not evaluated" makes the evaluation of the shape holding the pattern **undetermined**, never a match nor a non-match. Wherever the verdict of a shape decides another:
  - "all of", a forbidden shape (`not`), the condition of `if`, the shape of key names and a pattern of keys deciding which keys are additional: an undetermined part makes the enclosing shape fail, and the timeout anomaly is reported at its path, unless the shape already fails for a decided reason; neither branch of an undetermined `if` is applied;
  - the items counted by `contains`: an undetermined item makes `contains` fail, with its timeout reported, only when the count is not decided without it (the minimum not yet reached by the decided matches, or the maximum that the item could exceed); otherwise it is ignored;
  - "at least one of": the composition succeeds when another alternative matches, and the undetermined alternative is then not reported, as FR-052 states for every failing alternative of a successful composition; otherwise it fails, and the timeout anomaly is reported, held by the composition anomaly;
  - "exactly one of": since an undetermined alternative might have matched, the composition fails whenever one is undetermined, and the timeout anomaly is reported, held by the composition anomaly, unless the composition already fails for a decided reason (two decided matches).
  A shape that fails only because of an undetermined part is itself **undetermined** for whatever encloses it, at any depth; a shape that fails for a decided reason as well (`allOf: [false, slow]`, a "one of" with two decided matches) is a decided non-match, and its undetermined part is not reported: `not: {allOf: [{pattern: slow}]}` fails with the timeout reported, it never accepts the value. A reported timeout keeps its severity (error by default), so the report is not a success; a timeout that a successful "at least one of" made irrelevant leaves no trace in the report.

### Key Entities

- **Schema document**: a model with its dialect, its optional identity (`$id`), its optional family and version.
- **Family and version**: the stable name of a schema and one of its versions; together they give the versioned `$id`.
- **Source**: a place that may hold a document for a given `$id`: supplied documents, local cache, online registry.
- **Registry**: the ordered list of sources a loading goes through.
- **Reading refusal**: the list of refused keywords or forms, each with its location, or the construction error of the read model.
- **Reading warning**: a location and a message about something read faithfully but likely not meant by the author (the ignored neighbours of a draft-07 reference).
- **Preserved annotation**: a keyword read from a document that never takes part in the verdict, kept on its shape and written back.
- **Schema change**: location, kind, class (breaking, compatible, annotation only, undetermined), old and new values.
- **Pattern budget**: the time allowed to one evaluation of a pattern, and the patterns it applies to.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: For 100 % of the models of the test suites of specs 001, 002 and of this spec, written in each dialect that can express them, reading then writing again gives the same text byte for byte.
- **SC-002**: For 100 % of the third-party documents of the test corpus that reading accepts, the verdict of the read model on each data set equals the one of a reference validator on the original document, with the format mode of FR-006.
- **SC-003**: For 100 % of the documents of the test corpus carrying a keyword or a form that takes part in the verdict and that the model does not represent, the reading is refused and the refusal names every such keyword or form with its location; no such keyword is ever dropped silently.
- **SC-004**: With the registry unreachable (connection refused), a schema referencing three documents already in the cache loads successfully without any network request; with an empty cache, it fails in less than the configured download timeout plus one second for each missing document, with a message naming every missing `$id`.
- **SC-005**: For 100 % of the changes classified as breaking in the comparison test suite, the suite holds a value whose report is a success under the old version and not under the new one; for 100 % of those classified as compatible or annotation only, no value of the data sets loses its success.
- **SC-006**: For 100 % of the values of the versioned test data sets, the report of a validation against the family equals the one of a direct validation against the declared version.
- **SC-007**: The validation of a value against an imported catastrophic pattern returns in less than twice the configured budget, and a list of 1,000 values against that pattern in less than twice the budget plus the time of the same validation without the pattern.
- **SC-008**: The main module still has zero runtime dependency.
- **SC-009**: Loading a schema of about two hundred properties with three external documents, all in the cache, takes less than 100 ms on a common development machine, measured as the median of 5 loadings after warm-up.
- **SC-010**: 100 % of the cases of the official JSON Schema test suite that apply to draft-07 or 2020-12 (by its compatibility markers) pass, the documents of its remote references being supplied as documents: the cases that expect formats as annotations run with format checking off (spec 002, FR-022), the format assertion cases with it on. The only cases excluded are those of the out-of-scope list and of the deliberate refusals of FR-007, each one listed by the plan with its reason.

## Assumptions

- The online registry is a set of static JSON documents reachable over HTTPS, each at its `$id`; publishing to it (hosting, upload, its own CI) is not part of this library.
- The documents are loaded synchronously; an integrator that runs on a thread that must not block (a game server tick) loads them elsewhere or ahead of time. A validation against a family may load a version document, and is therefore subject to the same advice.
- The default pattern budget, the download timeout, the size limit, the location of the cache and the keyword names that carry the family and the version are fixed by the plan, and each value can be changed by the integrator.
- Data migration between versions stays the role of NTConfig; this library only tells what changed and validates against the declared version.
- The test corpus of third-party documents is a set of documents chosen for the tests (including published schemas of Minecraft configuration formats), stored in the repository with their licences respected.

### Out of scope

- Hosting, publishing or administering the online registry.
- Verifying the authenticity of a downloaded document (signature, pinned hash).
- The draft-04, draft-06 and 2019-09 dialects, and custom vocabularies and meta-schemas: refused at reading.
- Aliases such as "latest version" in references: a reference always names an exact version.
- Migrating data from one version to another.
- A linear-time pattern engine: the patterns keep the syntax of spec 002, bounded in time instead.
