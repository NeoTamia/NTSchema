# Research: Full coverage of the JSON Schema vocabulary

Each entry: decision, rationale, discarded alternatives. The entries of this spec are numbered R1 to R24; an
entry of spec 001 is written "001-R8". No clarification stays open in the Technical Context of the
[plan](plan.md). Everything spec 001 decided holds unless an entry below says otherwise.

## R1. Model reshape: extend the sealed hierarchy, do not move to a general node

- **Decision**: keep the typed shapes of spec 001 and their builders, and extend the model in three ways:
  1. **a common part on every shape**: the logic keywords (`allOf`, `anyOf`, `oneOf`, `not`,
     `if`/`then`/`else`), the anchors (`$anchor`, `$dynamicAnchor`) and the new annotations (`readOnly`,
     `writeOnly`, `$comment`, `contentEncoding`, `contentMediaType`, `contentSchema`), set through
     `SchemaBuilder` and read through `Schema.logic()`, `Schema.anchor()`, `Schema.dynamicAnchor()` and
     `Metadata` (R2);
  2. **new keywords on the shapes of their JSON type**: `required`, dependencies, patterns of keys, key
     names, property counts and `unevaluatedProperties` on `ObjectSchema`; `contains`, its bounds and
     `unevaluatedItems` on `ArraySchema` and `TupleSchema`; a rest mode and item bounds on `TupleSchema`;
     key names on `MapSchema`; enumerations of any JSON value (R3);
  3. **three new shapes** in the sealed hierarchy: `UnionSchema` (several types, or no type, each with
     the constraints of its type), `ConstSchema` (`const`) and `VerdictSchema` (the `true` and `false`
     schemas) (R3).
- **Rationale**:
  - SC-007 asks that a model of spec 001 be written, validated and reported byte for byte as before. With
    the typed shapes kept, the writer and the traversal of spec 001 stay the code path of those models;
    the new keywords are absent from them, so the output and the reports cannot move. A general node
    would have to rebuild every rule of spec 001 that has no keyword of its own (closed by default,
    `type` with `null`, `minItems` of a tuple, extra names written `true`, local formats as a pattern)
    from a bag of keywords, and prove them again.
  - The decision 001-R4 still holds: a typed shape cannot carry `minLength` on an integer. A general node
    gives that up for every caller to cover the rare cross-type schema, which `UnionSchema` covers with
    typed members (R3).
  - JSON Schema combines the logic keywords with any other keyword on the same object
    (`{"type": "object", "properties": …, "required": ["type"], "oneOf": […]}`, the form of FR-057).
    Putting the logic on the common part writes that form as it is, instead of `allOf: [object, oneOf]`,
    which is what an editor and a reader of spec 003 expect.
  - It is additive for the callers of spec 001: every new accessor is a method of a sealed interface or of
    a final class, which no integrator implements.
- **The break, and how it is marked**: the permits of `Schema` and `SchemaBuilder` grow (`UnionSchema`,
  `ConstSchema`, `VerdictSchema`, and two builders), so an exhaustive `switch` over `Schema` in an
  integrator stops compiling. The compatibility table of spec 001 (`contracts/java-api.md`) lists exactly
  this as a break: the commits that add a permit are `feat(core)!:` with a `BREAKING CHANGE:` footer, the release notes
  release-please builds from the commits say it, and NTConfig is
  told through its roadmap (constitution, "Development flow"). The break is a compile error, which is the
  safe kind: an integrator that switches on the shapes learns that new ones exist. The alternative below
  that avoids it trades it for a silent change of meaning.
- **Alternatives**:
  - **General schema node with typed views** (one final class holding every keyword, `StringSchema`
    and the others becoming views): refused. It is a larger break (every shape class changes), it loses
    the construction-time type safety of 001-R4, it needs two representations of the same model during
    the transition, and the rules of spec 001 that have no keyword would live in the views anyway.
  - **No new shape at all** (`AnySchema` carrying members and a type list for unions, `EnumSchema`
    carrying a "constant" flag, `AnySchema` with an "accept nothing" flag for `false`): refused. It avoids
    the compile break, but an integrator that reads `AnySchema` as "any value" (NTConfig's editor does)
    would silently misread a constrained one: a silent semantic break is worse than a compile error.
  - **Compositions as separate shapes** (`AllOfSchema`, `OneOfSchema`…): refused. An object with a
    `oneOf` could only be written `allOf: [object, oneOf]`, never in the common form above, and every
    closed object inside it would refuse the keys of the alternatives (FR-053 states that semantics, but a
    user should not be forced into it to write a common schema).

## R2. The common part of every shape

- **Decision**:
  - **Logic** (`Logic`, final class, empty by default): `allOf`, `anyOf`, `oneOf` (lists, appended by each
    call, as `examples` is), `not` (one shape, last call wins), `if` / `then` / `else` (builder methods
    `when`, `then`, `otherwise`, last call wins). Each of the three is kept and written even without the
    others: `when` alone, and `then` or `otherwise` without `when`, have no effect on the verdict, as JSON
    Schema states (the suite tests "ignore then without if" and "ignore else without if").
  - **Anchors**: `anchor(String)` and `dynamicAnchor(String)`, allowed only on the root shape of a document
    and on the shape of a definition (R4).
  - **Annotations** (`Metadata`, additive fields): `readOnly(boolean)`, `writeOnly(boolean)`,
    `comment(String)` (`$comment`), `contentEncoding(String)`, `contentMediaType(String)`,
    `contentSchema(Schema)`. They are written as they are and never checked (FR-008); `contentSchema` is a
    shape of the document (its references are checked and extracted like any other) but the validator
    never applies it.
  - A reference (`RefSchema`) carries metadata, annotations and anchors, but **no logic**: a reference with
    an assertion beside it is `allOf(ref(…), shape)` on another shape. A `VerdictSchema` carries nothing at
    all (a boolean schema has no keyword).
- **Rationale**: the logic and the annotations apply to every JSON type, so they belong to the common
  part; the builder methods are `final` methods of `SchemaBuilder`, like the metadata of spec 001.
  Refusing logic on a reference keeps the writing forms of spec 001 for references unique: a nullable
  reference already uses `anyOf`, and an `anyOf` of its own would need a second level that no reader
  would recognise. Nothing is lost: `allOf(ref, shape)` has the same verdict as `$ref` with neighbours in
  2020-12.
- **Alternatives**: logic on a reference, merged into the `allOf`/`anyOf` that spec 001 writes for it
  (refused: the nullable form and an own `anyOf` cannot share one keyword); a `Condition` value object for
  `if`/`then`/`else` (refused: three plain setters follow the builder style of spec 001 and read well in
  both APIs).

## R3. New shapes and new keywords on the typed shapes

- **Decision**:
  - **`UnionSchema`**, built by `Schemas.union(members…)` (typed: `type` is the list of the member types)
    or `Schemas.untyped(members…)` (no `type`: a value of a type no member covers passes, checked as a free
    value). Each member is a typed shape that gives the constraints of its JSON type: `StringSchema`,
    `IntegerSchema` or `NumberSchema`, `BooleanSchema`, `ObjectSchema` or `MapSchema`, `ArraySchema` or
    `TupleSchema`. Rules: at most one member per JSON type (`integer` and `number` count as one, since
    `number` already accepts integers); a typed union has at least two members, an untyped one at least
    one; a member carries no metadata, no logic, no anchor and no `nullable` (they belong to the union);
    an untyped union refuses an `IntegerSchema` member (the numeric keywords of a shape without type apply
    to every number, so its member is a `NumberSchema`) and a `BooleanSchema` member (it would constrain
    nothing); `null` is accepted through `nullable(true)` of a typed union, written last in `type`; an
    untyped union accepts `null` already and refuses `nullable`. The written object merges the keywords of
    the members, in the keyword order of the contract: each keyword belongs to one JSON type, so the
    members never write the same keyword.
  - **`ConstSchema`** (`Schemas.constant(value)`): any JSON value except `null` (`nul()` says that), no
    `nullable` (`enumOf(value).nullable(true)` says that), written `const`.
  - **`VerdictSchema`** (`Schemas.accept()`, `Schemas.reject()`): written `true` and `false`, allowed
    everywhere a shape is. `accept()` is checked like `any()` (a value outside the model is still
    `wrong-type`); `reject()` gives `forbidden-value`, except where spec 001 already gives a category for
    a refused key or item (see the report contract).
  - **`EnumSchema`** accepts every JSON value, containers included (the refusal of non-scalars of spec 001
    is lifted); `null` still goes through `nullable`. A model of spec 001 only holds scalars, so its
    checks and its `wrong-type` for a container against a scalar enumeration stay as they are.
  - **`ObjectSchema`**: `required(names…)` and `requiredProperty(name, shape)`; `patternProperty(regex,
    shape)`; `propertyNames(shape)`; `dependentRequired(key, names…)`; `dependentSchema(key, shape)`;
    `minProperties`, `maxProperties`; `unevaluatedProperties(shape)`. A key may carry both required keys and
    a shape, as 2020-12 allows; draft-07 writes them as one `dependencies` entry (R7).
  - **`ArraySchema`**: `contains(shape)`, `minContains`, `maxContains`, `unevaluatedItems(shape)`.
    `minContains` and `maxContains` without `contains` are kept and written in 2020-12, with no effect on
    the verdict (the suite tests "minContains without contains is ignored").
  - **`TupleSchema`**: a rest mode like the additional keys of an object: `closed()` (the default of spec
    001: no item after the prefix, written `items: false`), `open()` (no `items` keyword: further items are
    free and *not evaluated*, which matters to `unevaluatedItems`), `rest(shape)`. It also gains
    `minItems` (default: the number of prefix items, as spec 001 writes it), `maxItems`, `unique`, the
    `contains` keywords and `unevaluatedItems`, and may have no prefix item when its rest is open or typed
    (the "array keywords without `items`" a shape without type needs).
  - **`MapSchema`**: `propertyNames(shape)`.
- **Rationale**: every keyword of the two dialects now has a place, and the place of each is the shape of
  its JSON type, which keeps 001-R4. The rest mode of a tuple is the same three-state choice as the
  additional keys of an object, and for the same reason: "not evaluated" and "evaluated by a free shape"
  differ under `unevaluatedItems`. A few models now write the same text (`list(s)` and `tuple().rest(s)`,
  `map(s)` and `object().additional(s)`, which spec 001 already allowed): the round trip of spec 003 only
  needs the text to be stable, and the reader picks one of them.
- **Alternatives**: a union as a list of free constraint groups (refused: it would duplicate the fields of
  every typed shape); `const` as a flag of `EnumSchema` (refused: R1, and a constant may be an object);
  `contains` only through `allOf` with a list (refused: a list writes `items`, which evaluates every item
  and defeats `unevaluatedItems`).

## R4. Identity: embedded documents, anchors, references and dynamic references

- **Decision**:
  - **Resources are documents.** A `SchemaDocument` can be embedded as a definition of another
    (`SchemaDocument.Builder.embed(name, document)`): it carries its own `$id` (mandatory, relative or
    absolute, without a non-empty fragment), its root and its own definitions, and is written as the
    definition object `{"$id": …, <keywords of its root>, "$defs": {…}}`. A `$id` exists only on a document
    (the root one and the embedded ones), never on another subschema.
  - **Anchors** (`$anchor`, `$dynamicAnchor`) are carried by the root shape of a document or by the shape of
    a definition, never by a shape written inline elsewhere, and are syntactically
    `[A-Za-z][-A-Za-z0-9._]*` (the intersection of the 2020-12 anchor syntax and of the draft-07 plain-name
    fragment). Static and dynamic anchors share one namespace per document; a static anchor name is unique
    in its document, a dynamic anchor name may repeat across documents (that is what it is for).
  - **References** (`RefSchema.target()`, a `Reference`): a definition of the current document
    (`Schemas.ref(name)`, spec 001), a definition of another document by its `$id`, a static anchor of the
    current or of another document, the root of a document by its `$id`, and a dynamic reference to an
    anchor of the current or of another document (`Schemas.dynamicRef(name)`,
    `Reference.dynamic(documentId, name)`: the suite's `dynamicRef.json` uses `"extended#meta"` and
    `"inner_scope#thingy"`). A reference resolves in the **document it is written in**, as a relative
    `$ref` does in JSON Schema; a reference to a definition that is an embedded document is written as the
    `$id` of that document.
  - **Written forms**: inside the root document, a definition is `#/$defs/<name>` (spec 001), an embedded
    document is its `$id` as declared (it resolves against the same base as the root), an anchor `#name`.
    A reference that leaves an embedded document is written as an absolute URI resolved against the
    `$id` of the root, which must then be absolute (refused at build otherwise, with the location of the
    reference). A dynamic reference is `$dynamicRef: "#name"`, or `"<id>#name"` for another document
    (resolved the same way).
  - **Extraction** (001-R9) plans each document on its own: a shared instance is extracted into the
    definitions of the document that holds it, never across documents, so a shape always stays in the
    resource it is written in and its references keep their meaning.
- **Rationale**:
  - The dynamic scope of 2020-12 is a list of resources. Its classic patterns (an extensible tree, the
    meta-schema itself) need a resource that holds its own `$defs`: the default target of a
    `$dynamicAnchor` sits in the `$defs` of the extended resource. A document embedded as a definition is
    exactly that, and it is also what spec 003 needs to embed the external definitions it copies while
    keeping their `$id` (spec 003, FR-018): one mechanism serves both.
  - Allowing `$id` and anchors only where the writer places a shape once (a document, a definition) keeps
    the model independent of the place a shape is reached from: an inline shape can be reached twice and
    written twice (extraction does not cross documents), and two copies of one anchor in one resource would
    be ambiguous. Nothing is lost: an inline `$id` or anchor has the same verdict when its subschema moves
    into the definitions and a reference takes its place (entering a resource through a reference enters
    the same resource), which is how spec 003 will read one.
  - Requiring an absolute root `$id` for a reference that leaves an embedded document is the only way to
    write such a reference without knowing the base URI the reader will use.
- **Alternatives**: `$id` and anchors on any subschema (refused: the place of the shape would decide its
  resource, so extraction and sharing would change meanings); definitions nested in any subschema
  (refused: an embedded document is the same thing with an identity, and the only reason to nest
  definitions is a resource); anchor references qualified by a JSON Pointer (refused: pointers into a
  written document depend on the writer's layout).

## R5. Construction rules and termination at construction

- **Decision**: the builders and `SchemaDocument.Builder.build()` refuse, with an `InvalidSchemaException`
  at the location of the faulty part (FR-009), in addition to spec 001:
  - a required key, or a key a dependency requires, that a closed object without patterns of keys forbids
    (neither a property nor an extra name), on every closed object shape, the object member of a union
    included, as a deliberate refusal of a schema JSON Schema accepts (spec FR-009 and its edge case); no
    such check through compositions, patterns of keys or unevaluated properties;
  - a key required twice, a property pattern given twice, a key listed twice in one dependency;
  - `minProperties > maxProperties`, `minContains > maxContains` (with or without `contains`),
    `minItems > maxItems` (a closed tuple may carry a `maxItems`; only one below its `minItems` is refused),
    a closed tuple whose `minItems` exceeds its prefix;
  - logic on a reference; anything on a `VerdictSchema`;
  - the union rules of R3, `constant(null)`, a `nullable` constant;
  - an anchor outside the root or a definition, an invalid anchor name, a static anchor name used twice in
    one document, a static and a dynamic anchor of the same name in one document, an embedded document
    without `$id`, two documents with the same resolved `$id`, a reference leaving an embedded document
    without an absolute root `$id`;
  - a reference whose target resolves to nothing, in each document the reference is reachable in (a dynamic
    reference resolves statically first: to a dynamic or static anchor of the document it names, its own
    by default; a target with no
    dynamic anchor makes it a static reference, as 2020-12 states, and is not refused);
  - a pattern of `pattern` or `patternProperties` that R18 refuses;
  - **a cycle of in-place parts**: a path through references, logic members, union members and dependent
    shapes that comes back to its start without crossing a keyword that descends into the value
    (properties, patterns of keys, additional and unevaluated properties, key names, items, prefix, rest,
    `contains`, unevaluated items, values of a dictionary). It extends the refusal of 001-R9 (`A = ref(B)`,
    `B = ref(A)`) to `A = allOf(ref B)`, `B = anyOf(ref A)`. A dynamic reference counts as an edge towards
    every dynamic anchor of its name in the whole document tree (a conservative over-approximation).
    `contentSchema` is not an edge: it is never applied.
- **What is not refused**, because the official suite expects it to be ignored rather than refused: `then` or
  `otherwise` without `when`, `minContains` or `maxContains` without `contains`, one dependency key with both
  required keys and a shape. They are kept, written, and have no effect (the first two) or both effects (the
  third).
- **Rationale**: the refusals are those FR-009 lists and the consequences of R2 to R4. The in-place cycle is
  the only way the validation could loop without consuming the value (FR-056); refusing it at construction
  is what spec 001 already does for references, and a JSON Schema validator could only stop such a schema
  with an arbitrary depth limit. The over-approximation of dynamic references can only refuse a schema that
  could loop under some dynamic scope; the known patterns (trees, meta-schemas) cross `properties` or
  `items` and pass.
- **Alternatives**: a depth limit at validation (refused in 001-R11: an arbitrary limit and a new category);
  detecting the overlap of `oneOf` alternatives (refused by the spec's edge cases).

## R6. Keyword order

- **Decision**: the order of [json-schema-output.md](contracts/json-schema-output.md#keyword-order): the
  identity keywords first (`$schema`, `$id`, `$anchor`, `$dynamicAnchor`, then `$ref`, `$dynamicRef`), then
  `$comment` and the annotations of the head (`title` … `deprecationMessage`, `readOnly`, `writeOnly`), then
  the assertions grouped by type in the order of spec 001 with the new keywords inserted next to their
  relatives (`const` before `enum`; the content keywords after `maxLength`; `patternProperties` after
  `properties`, then `additionalProperties`, `propertyNames`, `required`, the dependencies, the property
  counts and `unevaluatedProperties`; `contains` and its bounds between `additionalItems` and `minItems`,
  `unevaluatedItems` after `uniqueItems`), then the logic (`allOf`, `anyOf`, `oneOf`, `not`, `if`, `then`,
  `else`), then `default`, `examples`, the extensions and the definitions.
- **Rationale**: every keyword of spec 001 keeps its relative place, so a model of spec 001 is written as
  before (SC-007); the logic stays where spec 001 put `allOf`/`anyOf`/`not`, so the forms of FR-042 have
  the same text as the reference forms of spec 001 (R8); a reader of the file finds the "what is it" keywords
  first and the combination last.
- **Alternatives**: alphabetical order (refused: breaks SC-007); logic first (refused: breaks the relative
  place of the `allOf`/`anyOf` of spec 001).

## R7. Dialect translations and the draft-07 refusals

- **Decision**:
  - Translations (both dialects express the construct under other keywords): dependencies
    (`dependentRequired` and `dependentSchemas` in 2020-12; in draft-07 one `dependencies` object holding
    the keys of `dependentRequired` in model order, then the keys of `dependentSchemas` not written yet; a
    key that has both is written once, at its `dependentRequired` place, as the shape
    `{"allOf": [{"required": [...]}, <its shape>]}`); tuple and rest (`items` list +
    `additionalItems` / `prefixItems` + `items`; an open rest writes no `additionalItems` or `items`);
    definitions (`definitions` / `$defs`, also inside an embedded document); anchors (`$id: "#name"` in
    draft-07 / `$anchor`); the reference with neighbours (wrapped in `allOf` in draft-07, as spec 001
    does, and so is a reference carrying an anchor or an embedded document whose root is a reference,
    since draft-07 ignores every sibling of `$ref`, `$id` included). `contentSchema` is written in draft-07
    too, as an annotation draft-07 does not define (spec 003 reads it back as one).
  - **Draft-07 refusals (FR-041)**: writing in draft-07 fails with a `DialectException` listing every
    construct it cannot express, each with its location in the model: `unevaluatedProperties`,
    `unevaluatedItems`, a dynamic reference, a dynamic anchor, a `minContains` other than 1, any
    `maxContains`, a `minContains` or `maxContains` without `contains` (draft-07 has no keyword to write it,
    and spec 003 refuses such a keyword in a draft-07 document), and a shape that carries both a document
    `$id` and an anchor (draft-07 spells both as `$id`). The check runs before anything is written, so
    `writeJson` appends nothing and `toTree` returns nothing. A `minContains(1)` with `contains` is written as
    the plain `contains` of draft-07, which has the same meaning.
  - **The framework comes first**: `DialectCheck` and `DialectException` land in phase 1 with an empty list
    of refusals, and each later phase adds the refusal of every construct it introduces, in the same PR
    (R22). No phase can write a construct of its own approximately in draft-07.
  - A format that draft-07 does not define (`duration`, `uuid`, both added in 2019-09) is written as is in
    draft-07 (FR-021).
- **Rationale**: FR-040 and FR-041; one exception type, so that spec 003 (FR-008: writing in 2020-12 a model
  whose draft-07 reference neighbours were ignored) uses the same mechanism for its own refusals. The last
  refusal of the list follows from the rule of FR-041 ("a construct draft-07 cannot express"), which the
  spec illustrates with a list of examples.
- **Alternatives**: dropping or approximating the construct (forbidden by FR-041); refusing at build when the
  model contains a construct of one dialect (refused: the model is the same for both dialects, the dialect
  is a choice of the writing).

## R8. Compositions in the shape of a reference form of spec 001 (FR-042)

- **Decision**: the writer treats three compositions as the reference of spec 001 they spell, and writes them
  as that reference would be written:
  1. a free shape (`any()`, metadata and annotations allowed, nothing else) whose only logic is
     `anyOf(r, nul())`, `r` a bare non-nullable reference (no metadata) and `nul()` bare: written as
     `ref(r).nullable(true)` with the metadata of the free shape (`anyOf: [{"$ref"}, {"type": "null"}]`);
  2. a free shape whose only logic is `allOf(r, any().not(nul()))`, all three bare, `r` targeting a
     definition that accepts `null`: written as the non-nullable reference `r`, which is that same form;
  3. in draft-07 only, a free shape with at least one neighbour (metadata or annotation) whose only logic is
     `allOf(r)`, `r` bare and targeting a definition that refuses `null`: written as the reference with
     neighbours, which is that same `allOf`.
  In each form the inner reference is written bare, even where on its own it would be written with the
  exclusion of `null`. The validator still validates the composition as a composition; only the text is
  shared.
- **Rationale**: reading such a text back (spec 003) gives the reference of spec 001, and writing that
  reference must give the text again (spec 003, FR-005). Without the rule, case 1 with a target that
  accepts `null` would write `anyOf: [{"allOf": [{"$ref"}, {"not": …}]}, {"type": "null"}]`, a correct but
  different text. With R6 keeping `allOf`/`anyOf` at the place spec 001 gives them, the other cases have the
  same text already; the rule makes the equality a contract instead of a coincidence.
- **Alternatives**: refusing these compositions (refused: they are valid and FR-042 says how to write them);
  rewriting them into references in the model (refused: their report differs, as FR-042 states, and the
  model keeps what the caller built).

## R9. Validation: frames, sub-evaluations and the verdict with the default severities

- **Decision**:
  - The traversal of spec 001 (001-R11: iterative, explicit stack, data order, no cascade) stays; what it
    gains is a **frame**: the evaluation of one shape against one value, holding its anomalies, its
    annotations (R10) and its verdict. A shape without logic and without unevaluated keywords writes
    straight into the frame of its caller, which is exactly the path of spec 001: models of spec 001 never
    create a frame (SC-007, SC-006).
  - A shape with logic pushes a `Join` task under the checks of its parts, each part in its own child
    frame; when the `Join` pops, every part is complete and it combines them by the rules of FR-051 to
    FR-053. The own keywords of the shape are traversed before its parts, so a container is never on the
    current path twice for the same value (the cycle detection of spec 001 stays correct).
  - **Verdict with the default severities (FR-052)**: a frame fails exactly when it holds an anomaly whose
    category has `ERROR` as its *default* severity, whatever the options replace. The reported severity of
    each anomaly still comes from the options. A frame keeps that flag as it receives anomalies, so no
    second pass is needed. The verdict is an internal enum with room for a third value: spec 003 (FR-034)
    needs "undecided" for a pattern timeout, and adds it there.
  - **What is reported** (FR-052, FR-053): the parts that must pass (`allOf` members, the target of a
    reference, the applying branch of the condition, the dependent shapes) are reported directly at their
    paths; the matching alternatives of a successful `anyOf`/`oneOf` are reported at their paths (their
    anomalies are warnings at most); the items counted by `contains` are reported at their paths; a failing
    `anyOf`/`oneOf` holds the frames of its alternatives inside one anomaly; the condition of `if`, the shape
    of `not`, the failing alternatives of a successful composition and the items `contains` does not count
    are never reported.
  - **No cascade** (spec 001): after `missing-value`, `wrong-type` or `forbidden-value` of the own shape, the
    value gets nothing else, its logic included (the verdict is already false). A free shape and an untyped
    union have no type, so their logic always runs.
  - **Order of one validation**: data order, as spec 001. An anomaly emitted under a `Join` carries the
    position of its emission in the data (a persistent list of iteration indexes, internal); outside any
    `Join` no position is recorded at all, so a model of spec 001 pays nothing for it (SC-006). The position
    list is started by the `Join` at the value it combines, relative to that value. When a `Join` merges several
    parts that hold anomalies, it sorts them by that position, stably, so that the anomalies of one value
    come before those of its children, the children in data order, and the anomalies at one position in the
    order of the parts (own keywords first, then the parts in keyword order). This is FR-053's "as if they
    were one shape". The position is the place of the emission, not the path: the non-text key of a map is
    reported at the path of the map in the place of its entry (spec 001), and keeps that place.
  - **Identical anomalies** coming from several parts (two `allOf` members that both require an integer at
    `$.port`, two matching alternatives that both warn about `25565.0`) are kept once, at their first
    occurrence: same position, path, category, severity, expected, found, message, cycle target and held
    anomalies.
- **Rationale**: the frame is the smallest change that gives the traversal what the logic needs (a verdict
  per part, a choice of what to report) without recursion, so FR-056 keeps the guarantees of spec 001 (no
  exception, no `StackOverflowError` on deep data). Sorting only when a merge mixes parts costs nothing to
  the models of spec 001. Deduplication answers the assumption of the spec on identical anomalies: they are
  one fact about the value.
- **Alternatives**: recursive sub-validations (refused: 001-R11); reporting the parts grouped by keyword
  instead of data order (refused: two `allOf` members on one object would scatter its keys and break the
  order guarantee of FR-056); keeping duplicates (refused: noise with no information).

## R10. Annotations and `unevaluatedProperties` / `unevaluatedItems`

- **Decision**:
  - A frame collects, for its own value only, the **evaluated keys** and the **evaluated items** (an index
    bound for the prefix and a set for the items `contains` counted). They are collected only when an
    enclosing in-place shape has an unevaluated keyword: the check carries a flag, so every other
    validation skips the bookkeeping.
  - Sources, as 2020-12 defines them: `properties` (and the extra names of a closed object, which spec 001
    writes as `properties: {name: true}`), `patternProperties`, `additionalProperties` (closed or typed: all
    the keys they apply to; an open object evaluates none), a dictionary (all its keys), a list (all its
    items), a tuple prefix and a closed or typed rest, `contains` (the items it counts), and the
    annotations of the in-place parts: members of `allOf`, targets of references, union members, the
    applying branch and the passing `if`, dependent shapes, and the alternatives of `anyOf`/`oneOf` **that
    pass**; never `not`, never a failing alternative. An unevaluated keyword evaluates its own keys or items.
  - The unevaluated keyword runs after the own keywords and the logic of its shape, on the keys (items) not
    evaluated, in data order. `unevaluatedProperties: false` gives `unknown-key` for each such key (US6);
    `unevaluatedItems: false` gives `forbidden-value` at each such item; a typed one checks each against its
    shape.
  - **One deliberate simplification of the bookkeeping, with no effect on any verdict**: the parts that
    must pass (allOf members, reference targets, the applying branch, dependent shapes) contribute their
    annotations even when they fail. 2020-12 drops the annotations of a failing subschema, but when such a
    part fails its shape fails anyway, so the extra annotations can only remove `unknown-key` anomalies from
    a value that is already invalid. Without it, a mistyped `port` inside an `allOf` would also be reported
    as an unknown key.
- **Rationale**: US6 sc. 1 lists exactly these sources; collecting only on demand keeps SC-008 and SC-006.
  The proof of the simplification: an annotation of a failing must-pass part P of shape S only reaches the
  unevaluated keyword of S or of an in-place ancestor A; S fails because P fails, and every in-place
  ancestor up to A requires S (it is a must-pass part all the way, since annotations do not flow out of
  `not` or out of failing alternatives), so A fails whatever its unevaluated keyword says.
- **Alternatives**: the exact 2020-12 rule (refused: same verdicts, noisier reports); collecting annotations
  always (refused: cost for every validation of spec 001).

## R11. Dynamic scope

- **Decision**: a check carries the **dynamic scope**, a persistent list of the documents entered from the
  root, outermost first (the root document is the first; following a reference into a document, or
  descending into an embedded one, enters it). A dynamic reference to `name`: resolve it statically in the
  document it is written in, or in the document it names (a static or dynamic anchor named `name`); if that target carries the dynamic
  anchor `name`, walk the scope from the outermost document and take the first one whose root or
  definitions carry a dynamic anchor `name`; otherwise it is a static reference. The resolutions are
  precomputed per document at `Validator.of`, so a dynamic reference costs a walk of a list of a few
  documents.
- **Rationale**: this is the 2020-12 algorithm ("bookending" of the initial target, then the outermost
  dynamic anchor in the scope), restricted to the resources of R4.
- **Alternatives**: `$recursiveRef` semantics (2019-09, out of scope); resolving dynamic references
  statically (refused: wrong verdicts on every extension pattern).

## R12. Termination, repeated values and performance

- **Decision**:
  - **Termination**: the value is finite or cyclic; every step that does not descend into it goes through an
    in-place part, and R5 refuses every in-place cycle, so a chain of in-place steps is bounded by the size
    of the model; every other step descends one level of the value, and a container already on the current
    path gives `cyclic-value` (spec 001). The alternatives multiply the work (an `anyOf` of three nested ten
    times is 3^10 frames at most), never the depth.
  - **Repeated values**: the cache of spec 001 (a container validated against a shape without a single
    anomaly is not traversed again for that shape) keeps working inside frames. Its key becomes the
    container, the shape and the annotation flag of R10: a clean result computed without collecting
    annotations is never reused where an unevaluated keyword needs them (it would hold no evaluated keys and
    give spurious `unknown-key` anomalies), while a result computed with annotations keeps them and serves
    both. A shape whose subtree
    holds a dynamic reference is not cached (its result depends on the scope); a value of a free or untyped
    shape is still checked as a free value (spec 001), so a clean result always means "every value it
    reaches was checked", the property the cache relies on.
  - **Performance (SC-008)**: a composition costs one frame per part, and a frame allocates its anomaly list
    only when an anomaly arrives; the key selection of R14 evaluates one alternative instead of all; the
    precomputed facts (does a shape have logic, an unevaluated keyword, a dynamic reference below it; the
    selecting key of each composition; the dynamic resolutions) are computed once at `Validator.of`, which
    already compiles the patterns. A performance test in `performanceTest` (median of 5 calls after warm-up)
    checks 10,000 values each against a `oneOf` of three objects, on conforming data and on data where every
    value fails, against 300 ms; the two classes of SC-006 of spec 001 keep running unchanged against 100 ms.
- **Rationale**: FR-056 and SC-008, with the same measurement protocol as spec 001.
- **Alternatives**: short-circuiting `anyOf` at the first match (refused: FR-052 reports the anomalies of
  every matching alternative, and `unevaluated*` needs their annotations).

## R13. Report contract: categories, held alternatives, order, integrators

- **Decision**:
  - **New core categories** (FR-055), all `ERROR` by default: `missing-key` (`MISSING_KEY`),
    `no-alternative-matches` (`NO_ALTERNATIVE_MATCHES`), `several-alternatives-match`
    (`SEVERAL_ALTERNATIVES_MATCH`), `forbidden-shape` (`FORBIDDEN_SHAPE`), `invalid-key-name`
    (`INVALID_KEY_NAME`), `contains` (`CONTAINS`), `forbidden-value` (`FORBIDDEN_VALUE`). The fields of each
    are in [report-format.md](contracts/report-format.md#categories).
  - **Held alternatives (FR-054)**: `Anomaly.alternatives()` lists `Anomaly.Alternative` values (an index
    and the anomalies of that alternative, with full paths: they equal the report of a validation of the
    value against that alternative alone, prefixed by the path of the value, which is SC-003);
    `Anomaly.selection()` carries the selecting key of FR-057 (R14). Every other anomaly holds none, and
    every field of spec 001 keeps its meaning. A failing `anyOf`/`oneOf` holds all its alternatives; a
    `several-alternatives-match` holds the matching ones (warnings at most).
  - **Severity and success**: `isSuccess()`, `errors()` and `warnings()` look at the top-level anomalies
    only; a held anomaly counts through the composition anomaly that holds it. `prefixed(Path)` moves the
    held anomalies too; `ValidationReport.withSeverity(Category, Severity)` replaces at every depth;
    `Anomaly.withSeverity(Severity)` changes the anomaly itself only.
  - **`format()`**: a line of spec 001 per top-level anomaly, then, for an anomaly that holds some, one
    header line per alternative (`  anyOf alternative 2:`, `  oneOf alternative 2 (selected by "type"):`, or
    `  oneOf key "type":` for the anomaly of an unselected key, each starting with the keyword of the
    composition when the anomaly has one, tasks.md F7) and the held lines indented by four more spaces, recursively. A report
    without composition anomaly formats exactly as in spec 001.
  - **Order of the anomalies of one value** and **identical anomalies**: R9, written down in the contract.
  - **Integrators** build such anomalies with `Anomaly.Builder.alternative(index, anomalies)`,
    `selection(…)` and `keyword(…)`, and merge reports as in spec 001 (FR-054, FR-027 of spec 001).
- **Rationale**: the clarification of 2026-12-25 (one anomaly at the path of the value, holding the
  anomalies of each alternative) and FR-054 (growth by addition only). Absolute paths in the held anomalies
  let a reader point at the place in the file without recomputing anything (US2 sc. 9).
- **Alternatives**: flattening the alternatives into the top-level list with an alternative index on each
  anomaly (refused: it changes the meaning of `isSuccess()` for integrators that count errors); relative
  paths in the held anomalies (refused: every consumer would have to prefix them).

## R14. Key selection (FR-057)

- **Decision**: at `Validator.of`, for each `anyOf`/`oneOf`, find a selecting key: every alternative
  resolves, through static references, to an `ObjectSchema` that requires the key and declares for it a
  shape that resolves, through static references, to a `ConstSchema` or an `EnumSchema` (its `null` when
  `nullable`); no value is fixed by two alternatives under the JSON equality (`1` equals `1.0`). The key is
  the first key of the `required` order of the first alternative that meets these conditions for all
  alternatives. At validation, when the value is an object (otherwise FR-051 applies):
  - its key holds a value of alternative *i*: only alternative *i* is evaluated; when it fails, the
    `no-alternative-matches` anomaly holds that alternative alone and `selection()` names the key and *i*;
  - the key is absent: the anomaly holds no alternative, and `selection()` holds a `missing-key` anomaly at
    the path of the value, expected the key;
  - its value is `null` and no alternative accepts `null` for it: `selection()` holds the `missing-value`
    anomaly the shape of the key gives to `null`, at the path of the key, expected every value of every
    alternative (a `nullable` enumeration makes `null` a value of its alternative, which it selects);
  - any other value that selects none: `selection()` holds a `not-in-enum` anomaly at the path of the key, expected
    every value of every alternative in alternative order, with the suggestion of spec 001 in the message
    (`"sond"` gives "did you mean "sound"").
- **Rationale**: under these conditions every other alternative fails on the key, so the verdict equals the
  one of FR-051 and "several alternatives match" cannot occur for an object value (SC-011), while a value
  that is not an object, `null` included, gets the plain report of FR-051; evaluating one alternative instead of
  ten is also the fast path of SC-008. Following only static references keeps the selection decidable at
  construction.
- **Alternatives**: OpenAPI's `discriminator` (refused by the clarification: no keyword outside JSON
  Schema); selecting at validation from the data (refused: undecidable cases and a cost per value).

## R15. Formats

- **Decision**: `StringFormat` gains `DURATION`, `IDN_EMAIL`, `HOSTNAME`, `IDN_HOSTNAME`,
  `IPV4`, `IPV6`, `URI_REFERENCE`, `IRI`, `IRI_REFERENCE`, `URI_TEMPLATE`, `JSON_POINTER`,
  `RELATIVE_JSON_POINTER`, `REGEX`. Every check is a single-pass scanner or a regular expression whose
  groups repeat a bounded number of times (001-R7: no recursion per character), written in `internal`, and
  checks exactly the grammar of [formats.md](contracts/formats.md), which names the RFC section of each.
  **Strictness wins** (FR-020, SC-004): a format follows its RFC, and where the reference validator is
  looser than the RFC or differs from it, NTSchema follows the RFC and the case is one of the exceptions of
  FR-050 (amended accordingly), listed with its RFC rule in the plan. The points the RFC leaves open are
  decided in formats.md, and the official suite decides when it tests them:
  - `duration`: the ABNF of RFC 3339 Appendix A, whose elements are chained: `dur-year` is followed only by an
    optional `dur-month`, itself followed only by an optional `dur-day`; `dur-hour` by an optional
    `dur-minute`, itself by an optional `dur-second`. So `P1Y2D` and `PT1H2S` are refused (suite 1.041 tests
    both), weeks stand alone, integers only;
  - `ipv4`: RFC 2673 §3.2 dotted-quad, no leading zero (the suite treats them as octal), ASCII digits only;
  - `ipv6`: RFC 4291 §2.2 text forms (the nine forms of `IPv6address` of RFC 3986 §3.2.2), no zone identifier;
  - `hostname`: RFC 1123 §2.1 labels, 63 octets per label, 253 in total, no empty label and therefore no
    trailing dot (suite 1.041 has `"example."` as invalid), plus the A-label rule of RFC 5890 §2.3.2.1: a
    label whose prefix is `xn--` in any case (`XN--` included, the suite tests it) must decode through RFC
    3492 into a valid U-label;
  - `relative-json-pointer`: the grammar of draft-bhutton-relative-json-pointer-00 (the reference of 2020-12,
    with index manipulation `0+1`) in both dialects. A grammar per dialect is not cheap: the validator does
    not receive the dialect, and giving it one would make the meaning of a model depend on the dialect,
    which spec 001 (FR-011) excludes. draft-handrews-relative-json-pointer-01 (draft-07) is a subset of
    -00, so the only difference is that the forms with `+`/`-` after the prefix are accepted in draft-07
    too: it is a named exception of the amended FR-050;
  - `regex`: the ECMA-262 2025 syntax of R17 (Unicode mode), independent of what R18 can translate.
- **Format checking off (FR-022)**: `ValidationOptions.Builder.checkFormats(false)` turns off the check of
  every format written as `format`; the local formats of spec 001 stay checked, since they are written as a
  `pattern`, which every validator asserts. Default: on, as in spec 001.
- **Known differences of the reference validator** (networknt 3.0.9, read from its `Formats` and
  `DurationFormat` classes, each matched with `Matcher.matches()`), the starting list of the plan's
  exceptions, each completed by the corpora:
  - `duration`: its regular expression does not chain the elements, so it accepts `P1Y2D` and `PT1H2S`
    (RFC 3339 Appendix A refuses them); its non-strict variant also accepts signs and fractions;
  - `hostname`: no bound on the total length (RFC 1123 §2.1: 253 octets in text form) and no decoding of
    `xn--` labels (RFC 5890 §2.3.2.1);
  - `json-pointer`: refuses `#` in a reference token (`[^/#~]`), which RFC 6901 §3 allows (`unescaped`
    covers U+0023);
  - `relative-json-pointer`: the -01 grammar (no index manipulation), and the same refusal of `#` in tokens;
  - `uri-template`: its literal class accepts the space, `'` and `\`, which RFC 6570 §2.1 excludes.
- **Rationale**: FR-020 to FR-022, zero dependency (FR-061). The reference validator checks several formats
  with a loose regular expression, so it cannot be the arbiter of the formats: the corpora of SC-004 are, as
  001-R7 decided for the six formats of spec 001.
- **Alternatives**: `java.net.URI` for the URI family (refused: it accepts forms RFC 3986 refuses and refuses
  IRIs); the -01 grammar of relative pointers (refused: a 2020-12 schema would refuse what its dialect
  defines; the superset only differs from draft-07 on forms a draft-07 author has no reason to write);
  making the check depend on the dialect (refused above); following the reference validator where it is
  looser (refused: FR-020 asks for the strictness of the RFC); accepting a trailing dot in `hostname`
  (refused: the suite refuses it).

## R16. IDN data: what the platform gives, and the gap

- **Decision**:
  - `idn-hostname` and the domain of `idn-email` follow IDNA2008: RFC 5890 (definitions), RFC 5891 §5.3 and
    §5.4 (A-label and U-label validation), RFC 5892 (derived property of each code point and the
    CONTEXTJ/CONTEXTO rules of its appendix A), RFC 5893 (Bidi rule), RFC 3492 (Punycode, implemented in
    `internal`), with NFC required of a U-label (RFC 5891 §5.2 on what a label must already be). No UTS #46
    mapping is applied: the text must already be a valid label, as JSON Schema asks of a format.
  - **Data taken from the JDK** (JDK 21 implements Unicode 15.0): General_Category (`Character.getType`),
    Script (`Character.UnicodeScript`), Bidi_Class (`Character.getDirectionality`), blocks
    (`Character.UnicodeBlock`), NFC and NFKC (`java.text.Normalizer`), White_Space and
    Noncharacter_Code_Point (the binary properties of `java.util.regex`).
  - **Data the JDK does not give**, embedded as generated range tables in `internal` (code, not a
    dependency), from the Unicode Character Database 15.0.0: Default_Ignorable_Code_Point (IgnorableProperties,
    RFC 5892 §2.3), full case folding (`CaseFolding.txt`, statuses C and F, for the "Unstable" category of RFC
    5892 §2.2; statuses C and S also serve the `i` modifier of R18), Hangul_Syllable_Type (the OldHangulJamo
    category of RFC 5892 §2.9: types L, V and T), Joining_Type (CONTEXTJ rule of ZERO WIDTH NON-JOINER) and the
    Virama combining class (CONTEXTJ rules). The exceptions of RFC 5892 §2.6 are a fixed list. The same
    generator also builds the property tables of R18 (Script_Extensions and the binary properties). A
    test-scope generator rebuilds every table from the UCD files copied in the test resources, and a test
    fails when the committed tables differ from what it generates.
  - **`java.net.IDN` is not used**: it implements IDNA2003 (RFC 3490, Nameprep over Unicode 3.2), which maps
    case and compatibility characters away, accepts symbols IDNA2008 disallows, removes or maps the
    characters IDNA2008 keeps (`ß`, `ς`, the joiners) and refuses everything assigned after Unicode 3.2.
  - **Documented gap**: a derived property combines the Unicode version of the running JDK (for the data it
    gives) and 15.0.0 (for the embedded tables). On JDK 21 both are 15.0 and the result equals the IANA table
    of 15.0.0 (R21). On a later JDK, a code point assigned after 15.0 is no longer UNASSIGNED and gets its
    property from the newer category data but from the 15.0 tables for case folding, default ignorables and
    joining types, so it may differ from the IANA table of the newer version. The documentation of the format
    says so, and says that UTS #46 processing (the mapping browsers apply before lookup) is not done:
    `ＥＸＡＭＰＬＥ.com` and an upper-case non-ASCII label are refused.
- **Rationale**: the assumption of the spec ("the rules come from their RFCs and the Unicode data the
  platform provides; any gap is documented"), with the missing data embedded rather than approximated: a
  case folding approximated by `toLowerCase` gets the "Unstable" category wrong for characters such as
  U+0130 and the Cherokee letters.
- **Alternatives**: `java.net.IDN` (refused above); ICU4J (refused: a runtime dependency); the IANA table of
  derived properties embedded as is (refused for the main code: it fixes every property to one Unicode
  version, where the JDK data follows the platform; it is used as the test oracle instead, see R21).

## R17. ECMA-262 regular expressions: one parser

- **Decision**: one internal parser of the ECMA-262 `Pattern` grammar in Unicode mode (the `u` flag), pinned
  to **ECMA-262 2025** (16th edition: named groups, lookbehind, property escapes, duplicate named groups in
  different alternatives, pattern modifiers), with its early errors (a backreference to a missing group,
  `\k` without named groups, `{n,m}` with `n > m`, a class range out of order, a lone `{`, `}` or `]`, an
  invalid escape in Unicode mode, a duplicate group name in one alternative, a quantifier on an assertion).
  It produces a syntax tree with the position of every node (an index in code points). The `regex` format
  (R15) is "the parser accepts the text"; the patterns (R18) are "the parser accepts it and the translator
  can express every node". The Unicode version of the syntax is the one of the reference engine, 16.0 (R24):
  the property names and the characters a group name holds come from tables of that version, not from the
  JDK.
- **Rationale**: the edge case of the spec ("a valid ECMA-262 expression that FR-031 cannot translate is
  still a valid `regex` text") needs a syntax check independent of the translation, and a tree lets the
  translator name the construct and its position (FR-031).
- **Alternatives**: a check through `Pattern.compile` (refused: Java accepts what ECMA-262 refuses and the
  reverse); the `v` flag (refused: JSON Schema patterns are `u`-mode; `v` changes the class syntax).

## R18. Translating ECMA-262 patterns to `java.util.regex`

- **Decision**: the translator walks the tree of R17 and writes a `java.util.regex` pattern with the
  ECMA-262 meaning (FR-030), searched with `find()` (an unanchored pattern is searched anywhere, spec 001).
  The inventory below is normative; [patterns.md](contracts/patterns.md) repeats it as the contract.
  - **Kept as is** (same meaning): literals, `|`, `^` (start of input without multiline), groups `(…)` and
    `(?:…)`, lookahead `(?=…)` `(?!…)`, the quantifiers `* + ? {n} {n,} {n,m}` and their lazy forms, `\d`
    `\D` `\w` `\W` (ASCII in Unicode mode without `i`), `\t \n \f \r`, `\xHH`, `\uHHHH`.
  - **Translated**:
    - `\v` → `\x{B}` (Java's `\v` is the whole vertical white-space class);
    - `$` → `\z`; `.` → `[^\n\r\u2028\u2029]`; `\s`/`\S` → the WhiteSpace and LineTerminator set of ECMA-262
      and its complement, inside a class too; `\b`/`\B` outside a class → the assertions built on the ASCII
      word class (001-R8, unchanged);
    - `[\b]` (backspace inside a class) → `\x{8}`; `\0` → `\x{0}`; `\cX` → the control character of `X`;
      `\u{…}` → `\x{…}`; a surrogate pair `\uD83D\uDE00` → one code point `\x{1F600}`;
    - `[]` (matches nothing) → `(?!)`; `[^]` (any code point) → `[\x{0}-\x{10FFFF}]`;
    - inside a class, the characters Java reads as syntax but ECMA-262 as literals (`[`, `&`, a `#` or a
      space are literals in both) are escaped: `[[]` → `[\[]`, `[a&&b]` → `[a\&\&b]`;
    - named groups: every group name (an ECMA-262 IdentifierName, `année` or `$x` included, `\u` escapes in
      it decoded) is renamed to a synthetic Java name, and `\k<name>` follows it; duplicate names in
      different alternatives get one synthetic name each;
    - **backreferences** `\N` and `\k<name>`: ECMA-262 matches the empty text when the group has not
      participated (forward reference, other alternative, reference inside its own group), where Java
      fails. Each referenced group gets an empty marker group at its end, which participates exactly when
      the group completes, and `\N` becomes `(?:\M\N|(?!\M))`: the marker set requires the text of the
      group, the marker unset matches empty. A reference to a duplicated name tries each of its groups the
      same way;
    - **pattern modifiers** `(?ims-ims:…)`, the only way an `i`, `m` or `s` reaches a pattern (a JSON Schema
      pattern carries no flags): `m` → `^` and `$` become assertions on the four ECMA-262 line terminators;
      `s` → `.` becomes any code point; `i` → every literal, escape and class is replaced by its case
      closure under simple case folding (Unicode `CaseFolding.txt` statuses C and S, embedded by R16: the
      closure of a set adds every code point whose folding equals the folding of a member), as ECMA-262
      compares canonicalized characters. An escape that denotes a complement (`\P{…}`, `\S`, `\D`, `\W`) is
      complemented first and closed after (`/\P{Lu}/iu` matches `"A"`); a negated class `[^…]` is closed
      first and complemented after (`/[^\p{Lu}]/iu` does not match `"A"`), both checked on V8 and on JDK 21;
      `\w` and
      `\b`/`\B` gain U+017F and U+212A, and `\W` loses them, as the WordCharacters of ECMA-262 do in Unicode
      mode with `i`;
    - **property escapes** `\p{…}`/`\P{…}`: `General_Category` (`gc`, every value and alias, the bare form
      `\p{Lu}` included) → the Java category; `Script` (`sc`) → `\p{IsScript}` with the long name (both
      checked against the UCD 15.0 files by R21); `Script_Extensions` (`scx`) and **every binary property of
      the ECMA-262 table** (`Alphabetic`, `ID_Start`, `Hex_Digit`, `Emoji`, `Math`, …, plus `Any`, `ASCII` and
      `Assigned`) → an explicit class built from the tables R16 generates from UCD 15.0.0. No binary property
      of `java.util.regex` is used: some differ from Unicode (Java's `\p{IsHex_Digit}` matches U+0660, which
      Unicode's Hex_Digit does not);
    - **backreferences to a group inside a lookaround**: from outside a negative lookaround that holds the
      group → the empty text (ECMA-262 leaves every capture of a negative lookaround undefined once it
      succeeds);
  - **Refused** at construction, naming the construct and its position (FR-031), because `java.util.regex`
    cannot express it with the ECMA-262 meaning:
    - every other backreference to a group inside a lookaround (positive or negative, ahead or behind, the
      reference inside or outside it): `java.util.regex` does not restore the groups set inside a lookaround
      when it backtracks out of it, nor from one `find()` start position to the next, so a stale capture
      survives where ECMA-262 has none (`/^(?:(?=(a))b|a)\1$/u` matches `"a"` in ECMA-262 and not in Java,
      with or without a marker; `/(?=(?:(a)|b)\1c)..Z/u` matches `"aacXbcZ"` at index 4 in ECMA-262 while its
      translation `(?=(?:(a())|b)(?:\2\1|(?!\2))c)..Z` finds nothing on JDK 21, so a reference inside the
      same lookaround is refused too);
    - a backreference inside an `i` scope: ECMA-262 compares the canonicalized text (simple case folding),
      Java compares with its own upper- and lower-case mappings, and the two differ (U+0130, U+0131);
    - a lookbehind whose translation `Pattern.compile` refuses, such as `(?<=(?:ab)+)c` (JDK 21: "Look-behind
      group does not have an obvious maximum length"). Every other lookbehind is kept, as 001-R8 kept "a
      lookbehind if `java.util.regex` compiles it": JDK 21 compiles and matches `(?<=a+)b`, `(?<=a*)b` and
      `(?<=a{2,})b`, so refusing them would break FR-031 and SC-005;
    - a lookbehind that holds more than one unbounded quantifier (`*`, `+`, `{n,}`, lazy included, nested lookarounds not counted), or exactly one that sits inside an alternation branch or a quantified group (`?` included) or next to anything of variable length (`(?<=\d+\.\d+)x`, `(?<=a+b|c)d`, `(?<=a+b?b?b?)c`): JDK 21
      and 25 compile many of them but match them wrongly (`(?<=\d+\.\d+)x` finds nothing in `1.5x`), with no
      documented cause (the behaviour looks like an unchecked addition of the maximum lengths). A lookbehind is kept
      only with no unbounded quantifier, or exactly one outside alternations and quantified groups, the rest of
      fixed length; this rule had no wrong match in a fuzz of 6,000 shapes on JDK 21 and 25 against V8. It also
      refuses some lookbehinds Java matches correctly (`(?<=a+|b+)c`, `(?<=a+b+c+)d`), deliberately, as the exact
      boundary is undocumented. Spec 001 accepted some of these patterns and matched them wrongly: refusing them
      fixes that bug, and is the one exception to SC-005's "every pattern spec 001 accepted stays accepted";
    - a backreference inside a lookbehind: ECMA-262 matches a lookbehind from right to left, so the text it
      compares differs from Java's;
    - a backreference to a group nested in a quantifier that can repeat (`{n,m}` with `m > 1`, `*`, `+`):
      ECMA-262 resets the captures of a quantified atom at each iteration and Java keeps the last one;
    - a quantifier count above `Integer.MAX_VALUE`.
  - Everything ECMA-262 refuses in Unicode mode (identity escapes of letters, octal escapes, a quantifier
    after an assertion, `\c` without a letter, the Java-only syntax `\Q`, `\A`, `\z`, possessive quantifiers,
    `(?>…)`, `[a-z&&[^e]]` read as an intersection) is a syntax error of R17, reported the same way.
- **Rationale**: the clarification of 2026-12-25 and FR-030/FR-031: translate what the platform can express
  with the ECMA-262 meaning, refuse the rest by name. Outside lookarounds, Java restores a group's capture
  when it backtracks out of the group, so "marker set" is the same as "the group completed on the current
  path"; the two cases where Java keeps a capture ECMA-262 discards (the iterations of a repeated quantifier,
  and backtracking out of a lookaround) are refused, and a group of a negative lookaround is always undefined
  outside it. The case folding of `i` and the property tables come from the same generated UCD 15.0.0 data
  as the IDN check, so no new kind of data enters the library; the refused list holds only what
  `java.util.regex` cannot express at all, as FR-031 requires.
- **Alternatives**: an embedded ECMA-262 engine (refused in 001-R8 and again: a dependency or a large engine
  in a core without runtime dependency); refusing modifiers and backreferences as 001-R8 did (refused by the
  clarification: they are expressible).

## R19. Replacing the whitelist of 001-R8 without changing an accepted pattern

- **Decision**: R17 and R18 replace `internal/Patterns` behind the same internal entry point
  (`Patterns.compile(pattern, location)`), so `Traversal`, `Formats` and `LocalPatterns` do not change.
  Every construct the whitelist accepted keeps the translation 001-R8 gave it (`$`, `.`, `\s`, `\S`, `\b`,
  `\B`, `\u{…}`), and every construct it refused is now either translated or refused by R18. The proof of
  SC-005 is a test: the whitelist translator of spec 001 is copied into the test sources as
  `LegacyPatterns`, and for every pattern of the spec 001 test suite plus a generated corpus of patterns
  built only from whitelisted constructs, the new translation and the legacy one both compile and give the
  same `find()` result on a corpus of texts that covers the differences of 001-R8 (U+0085, U+00A0, U+FEFF,
  combining marks, trailing `\n`). The tests of spec 001 that expect the refusal of a construct now
  translated (`\1`, `\k<…>`, `\p{L}`, `[]`, `[^]`, `\cX`, `(?i:…)`, `\0`) become acceptance tests: they
  covered refusals, never a written output or a report, so SC-007 does not apply to them.
- **Rationale**: SC-005 ("every pattern accepted by spec 001 stays accepted with the same matches") is a
  statement about two translators; keeping the old one as a test oracle checks it directly instead of
  arguing it.
- **Alternatives**: rewriting the old tests without an oracle (refused: no proof of "same matches").

## R20. Kotlin DSL

- **Decision**: every construct gets a Kotlin form that calls exactly one builder method of the core
  (constitution II), listed in [kotlin-dsl.md](contracts/kotlin-dsl.md):
  - logic, anchors and the new annotations go into `MetaScope`, the block every shape factory already takes:
    `string(maxLength = 16) { anyOf(a, b); comment = "…"; readOnly = true }`, and a shape that is only a
    composition is `any { oneOf(a, b, c) }`. No top-level `anyOf(…)` factory exists, so `obj { anyOf(…) }`
    always means the logic of that object;
  - the conditional is `condition(test, then = a, otherwise = b)` (`if` and `else` are Kotlin keywords);
  - typed scopes extend `MetaScope` for the keywords of one shape: `ArrayScope` (`contains`,
    `minContains`, `maxContains`, `unevaluatedItems`), `TupleScope` (rest mode, item bounds, `unique`, the
    same), and `ObjectScope` gains `required`, `requiredProperty`, `patternProperty`, `propertyNames`,
    `dependentRequired`, `dependentSchema`, `minProperties`, `maxProperties`, `unevaluatedProperties`, and a
    `MapScope` holds `propertyNames`. The block parameter of `list`, `set`, `tuple` and `map` becomes
    `ArrayScope.() -> Unit`, `TupleScope.() -> Unit` or `MapScope.() -> Unit`:
    the erased signature is unchanged and a `MetaScope.() -> Unit` value still fits, so the existing calls keep
    compiling. The module is unreleased and makes no binary-compatibility promise: before 1.0 its API may
    break, and no ABI check is run;
  - new factories: `constant`, `union`, `untyped`, `accept`, `reject`, `refAnchor`, `dynamicRef`, `ref` to
    another document; `DocumentScope.embed(name, document)`; `checkFormats` through the options builder.
- **Rationale**: FR-060 and SC-009; the existing shape of the DSL (named parameters for the constraints
  spec 001 had, a block for the rest) extended, keeping the existing calls.
- **Alternatives**: new named parameters on `list`/`tuple` (refused: the keywords of one shape stay
  together in its typed scope, and the named parameters stay those of spec 001); composition factories (refused: they clash with the logic members inside
  `ObjectScope`, which is both a `MetaScope` and a `ShapeFactory`).

## R21. Test strategy

- **Decision**:
  - **Reference validator (SC-002)**: networknt `json-schema-validator` 3.0.9 stays the reference in both
    dialects; it implements `unevaluatedProperties`, `unevaluatedItems` and `$dynamicRef` (2020-12), every
    format name of FR-020, and accepts a pluggable regular expression engine (`RegularExpressionFactory`).
    Its own `GraalJSRegularExpressionFactory` is **not** used: it sets the `u` flag only from draft 2019-09
    on (`unicode = order >= DRAFT_2019_09`), so in draft-07 it would compile `\p{L}`, `\u{…}` and a `.` on an
    astral character without Unicode mode and break SC-002. The test sources hold their own factory,
    `UnicodeRegularExpressionFactory`, which compiles every pattern as `new RegExp(p, "u")` through the same
    polyglot context as the ECMA-262 oracle below, in both dialects, so the `pattern`, `patternProperties`
    and `regex` format of networknt follow ECMA-262 in Unicode mode, which removes the pattern exclusions of
    001-R8. Its format checks are looser than their RFC for some formats (R15): there, NTSchema follows the
    RFC and the case is an exception of the amended FR-050, listed with its RFC rule. dev.harrel
    `json-schema` stays the documented fallback of 001-R2, behind the `ReferenceValidator` interface, should
    networknt diverge from the official suite on a keyword.
  - **ECMA-262 engine (tests only)**: GraalJS 25.0.1, the version networknt 3.0.9 builds against, with the
    artifacts networknt lists (`org.graalvm.sdk:graal-sdk`, `org.graalvm.js:js-language`,
    `org.graalvm.truffle:truffle-runtime`), run on the JDK 21 toolchain in interpreter mode. The polyglot
    context sets `js.ecmascript-version=2025`, so the modifiers and the duplicate group names of ECMA-262
    2025 are on (R17). Its regular expression engine (TRegex) implements the ECMA-262 grammar, Unicode mode,
    lookbehind, named and duplicate groups and modifiers, and passes the RegExp part of test262. It is the
    oracle of the **matching semantics** only: the property values change between Unicode versions, so the
    membership of every `\p{…}` table, the case folding and the IDN data are checked against the UCD 15.0.0
    files themselves. One engine serves three oracles: the matches of SC-005 (a pattern and a text
    corpus, compared with the translation of R18 for every accepted pattern, and a refusal by R18 checked to
    name a construct), the `regex` format (`new RegExp(p, "u")` throws exactly when R17 refuses), and the
    patterns of networknt. The syntax tables (the names of the properties, the characters of a group name)
    are generated from UCD 16.0.0, the version of the engine (R24), so the oracle and R17 agree by
    construction; the differential corpora of the memberships only use code points whose properties are the
    same in UCD 15.0.0 (R18) and in 16.0.0, the version of GraalJS. Refused: Rhino and Nashorn (incomplete ES2018+ regular expressions: lookbehind,
    property escapes, named groups), Joni (Oniguruma semantics, ECMAScript syntax only approximated),
    J2V8/Javet (native V8 binaries per platform), an external Node.js process (not reproducible offline).
  - **Format corpora (SC-004)**: per format, the valid and invalid examples of its RFC (copied with the
    section they come from) and the `optional/format/<name>.json` files of the official test suite, both
    dialects, copied verbatim like spec 001's. For the IDN formats, the cross-check of the derived property
    of every code point against the IANA registry "IDNA Rules and Derived Property Values" for Unicode
    15.0.0 (a test resource), restricted to the code points the running JDK assigns.
  - **Official JSON Schema Test Suite**: stays pinned at the tag of spec 001
    (`Test-JSON-Schema-Acceptance-1.041`), whose layout is `tests/<dialect>/…`. The `main` branch has since
    moved the suite to `validation/tests` with per-dialect compatibility markers; moving to it is a decision
    of spec 003, whose SC-010 runs the full suite through the reader. Spec 002 builds **no test-only
    reader**: it would be a throwaway copy of spec 003's FR-001 and would anticipate its refusal and warning
    rules. It uses the suite in two ways: the files whose schema is a single keyword on a single value
    (`optional/format/*`, `optional/ecmascript-regex.json`, `pattern.json`) are read as data, as spec 001
    does; for the keyword files (`required`, `dependentRequired`, `dependentSchemas`, `dependencies`,
    `allOf`, `anyOf`, `oneOf`, `not`, `if-then-else`, `const`, `enum`, `contains`, `minContains`,
    `maxContains`, `patternProperties`, `propertyNames`, `prefixItems`, `items`, `additionalItems`,
    `boolean_schema`, `anchor`, `ref`, `dynamicRef`, `unevaluatedProperties`, `unevaluatedItems`,
    `infinite-loop-detection`), a curated catalog of cases (`SuiteCase`: file, case description, the model
    built by hand in Java) is checked four ways: the suite's expected verdict, networknt on the suite's own
    schema, networknt on the schema NTSchema writes, and NTSchema; the data and the expected verdicts are
    read from the copied files by description, never retyped.
  - **Goldens**: one golden per new construct per dialect that expresses it
    (`golden/<case>.<dialect>.json`), each validated against its meta-schema (SC-001); the goldens of spec
    001 stay untouched and their tests unchanged (SC-007); the draft-07 refusals are tests of the
    `DialectException`, not goldens. The DSL tests compare `toJson` of each new case with the Java golden
    (SC-009).
  - **Data sets (SC-002, SC-003, SC-011)**: `datasets/<case>/{valid,invalid}/*.json` per new construct,
    compared with networknt in both dialects; for each composition anomaly of the suite outside FR-057, a
    test validates the value against each alternative alone and compares with the held anomalies (SC-003);
    for each FR-057 case, the selected or key anomaly is asserted (SC-011).
- **Rationale**: constitution V (verdicts compared with a third-party reference) and the success criteria;
  every oracle is test-only and checked out of the runtime classpath by `verifyNoRuntimeDependencies`.
- **Alternatives**: a test-only reader running the whole suite now (refused above); Node.js for the
  patterns (refused above).

## R22. Delivery slicing

- **Decision**: eleven PR-sized phases, each green on its own (`build`, `performanceTest`, the goldens and
  reports of spec 001), each with its Java API, its Kotlin forms, its tests, and the draft-07 refusal of
  every construct it introduces (R7):

  | Phase | Content | Based on |
  |---|---|---|
  | 1 | US1 (P1) on frames: the frame and `Join` of R9 (exercised from the start by `dependentSchemas`, plus internal tests of the merge and the verdict), `required`, dependencies, property counts, `missing-key`, the keyword order of R6, the dependency translations, `DialectCheck` and `DialectException` with an empty refusal list | - |
  | 2 | US2 (P1): `Logic` on every shape, `ConstSchema`, composition categories, held alternatives and selection, data-order merge and deduplication, in-place cycle refusal, FR-042 forms, SC-008 | 1 |
  | 3a | US3 (P1), part 1: the ECMA-262 parser (R17), the `regex` format, the GraalJS harness (`UnicodeRegularExpressionFactory`, oracle context), `checkFormats` | 2 |
  | 3b | US3, part 2: `duration`, `ipv4`, `ipv6`, `uri-reference`, `iri`, `iri-reference`, `uri-template`, `json-pointer`, `relative-json-pointer`, `hostname` without the A-label decoding, with their corpora | 3a |
  | 3c | US3, part 3: the UCD generator and the Unicode tables, Punycode, IDNA2008, the A-labels of `hostname`, `idn-hostname`, `idn-email`, the IANA cross-check | 3b |
  | 4 | US4 (P2): patterns of keys, key names, `contains` and its bounds, tuple rest modes and bounds, `UnionSchema`, `VerdictSchema`, enumerations of containers, the annotations of R2; refusals of `minContains`/`maxContains` in draft-07 | 3c |
  | 5 | US5 (P2): the translator of R18, the property tables (Script_Extensions, binary properties) added to the generator of 3c, `i` case closure, `LegacyPatterns`, SC-005 | 4 |
  | 6a | US6 (P3), part 1: embedded documents, anchors, the static `Reference` kinds; refusal of a shape with both a document `$id` and an anchor in draft-07 | 5 |
  | 6b | US6, part 2: annotation collection and `unevaluatedProperties`/`unevaluatedItems`; their draft-07 refusals | 6a |
  | 6c | US6, part 3: dynamic anchors and references, the dynamic scope; their draft-07 refusals | 6b |
  | 7 | README, AGENTS.md, the `BREAKING CHANGE:` footers of R1 checked, quickstart run end to end | 6c |

  The phases form one linear stack (`gh stack`) in this order, each based on the previous one: 6c needs the
  `unevaluated*` of 6b and the `contains` bounds of 4 (its refusal test holds every draft-07 refusal, and the
  "strict-tree" case of the suite uses `unevaluatedProperties: false`), and 5 needs the `patternProperties` of
  4.
- **Rationale**: the order of the priorities (the three P1 stories first) and of the dependencies: the frame
  is the base of every composition, the parser serves both the `regex` format and the patterns, the UCD
  generator serves both IDNA and the property escapes. Landing the refusal framework in phase 1 means no
  phase ever writes one of its constructs approximately in draft-07 (FR-041). Merging the frame into US1
  gives it a real user from its first PR.
- **Alternatives**: a frame-only refactoring PR before US1 (refused: code no test of the spec exercises); one
  PR per keyword (refused: forty PRs that each touch the traversal); patterns before formats (refused: US3
  is P1 and the parser is shared anyway).

## R23. Compatibility with spec 003

- **Decision**: the design keeps open what spec 003 needs, and says what it leaves to it:
  - **Round trip** (spec 003, FR-005): every form the writer produces maps back to one model that writes the
    same text: a typed union is a `type` list of at least two non-null types; a single type with `null` is the
    `nullable` of spec 001; an untyped union is type keywords without `type`; a free shape with logic is the
    logic without type keywords; `true`/`false` are `VerdictSchema` (except `properties: {name: true}` of a
    closed object, which is an extra name as in spec 001); the forms of R8 are references; an embedded
    document is a definition holding `$id`.
  - **Reference forms of spec 001** are kept intact and R8 makes the compositions that spell them write the
    same text (spec 003 edge case on these forms).
  - **Draft-07 neighbours of `$ref`** (spec 003, FR-008): the writer of spec 002 never writes a sibling beside
    a `$ref` in draft-07 (identity included, R7), so spec 003 can give that form to the ignored neighbours it
    reads, and refuse their 2020-12 writing through the `DialectException` of R7.
  - **External references** (spec 003, FR-011): `Reference` already names a definition, an anchor, a dynamic
    anchor or the root of a document by `$id` (`"extended#meta"`, `"inner_scope#thingy"` of the suite's
    `dynamicRef.json` included); spec 003 lets that `$id` be a document of the registry instead of an
    embedded one.
    Embedding (spec 003, FR-018) is `SchemaDocument.Builder.embed`.
  - **Inline `$id` and anchors** of a third-party document: spec 003 reads them as an embedded document or a
    definition with a reference in their place (R4 shows the verdict is the same).
  - **Pattern budget** (spec 003, FR-030 to FR-034): patterns are evaluated in one internal place, and the
    verdict of a frame has room for "undecided" (R9).
  - **Preserved annotations and unknown formats** (spec 003, FR-004): `Metadata` grows by addition, so a slot
    for preserved keywords (an unknown `format` name included) can be added there.
  - **Ignored keywords the suite tests** (spec 003, SC-010): `then`/`else` without `if` and
    `minContains`/`maxContains` without `contains` are kept and written with no effect, and one dependency key
    may carry both required keys and a shape (R5), so none of those cases needs an exclusion. A draft-07
    `dependencies` entry written as `{"allOf": [{"required": […]}, shape]}` reads back as a shape and writes
    the same text.
  - **Deliberate refusals** (spec 003, FR-007): the construction refusals of specs 001 and 002 that JSON
    Schema accepts are refusals spec 003 has to list; the parent thread updates that list on the spec 003
    branch. They are listed in the plan ("Open points").
- **Rationale**: the brief ("the 002 design does not block spec 003").
- **Alternatives**: none; this entry is a check, not a choice.

## R24. Unicode versions: the syntax level and the membership level

- **Decision (user, 2026-12-28)**: the **syntax** level of a pattern follows **Unicode 16.0**, the version of
  the reference engine (R21: GraalJS 25.0.1). The verdict of the `regex` format, the patterns the reader
  accepts and the early errors of R17 depend on that version and on nothing else: the names of `\p{…}` are
  the tables of `EcmaProperties` and the characters a group name holds are the ranges of `EcmaIdentifier`,
  both generated from the 16.0.0 files of the Unicode Character Database committed under the test resources.
  A verdict is therefore the same whatever JDK the application runs on (JDK 21 assigns Unicode 15.0, JDK 25
  assigns 16.0, and a validator cannot depend on that). The seven scripts of 16.0 (`Garay`, `Gurung_Khema`,
  `Kirat_Rai`, `Ol_Onal`, `Sunuwar`, `Todhri`, `Tulu_Tigalari`, with their short names) are accepted; the four
  of 17.0 (`Sidetic`, `Tolong_Siki`, `Beria_Erfe`, `Tai_Yo`, with their short names) are refused, as the engine
  refuses them. The 172 script entries of the 16.0.0 `PropertyValueAliases.txt` become 176 there, and those
  four are the difference.
- **The membership is a separate matter**: which code points a property covers belongs to the translator of
  R18, which reads the data of its milestone (UCD 15.0.0 today) and may refuse a property it has no table
  for. The patterns contract reads that refusal as the "refused" outcome, not as a syntax error, so a
  `regex` text can be valid while the same text as a `pattern` is refused with the construct named.
- **Rationale**: the oracle of the syntax is the engine, and a syntax verdict that followed the JDK would
  change with the runtime of the application.
- **The toolchain** stays JDK 21, and the tables the IDN formats read (R16) stay at UCD 15.0.0: a test asserts
  the Unicode version the JDK reports (through a code point assigned in 15.0 and not before), so that a
  toolchain change makes the drift of the *membership* data visible instead of silent.
- **Alternatives**: following the JDK (refused: a `regex` text would be valid on one machine and refused on
  another); keeping the syntax at 15.0.0 and refusing the scripts of 16.0 (refused by the user: the reference
  engine is the oracle).
