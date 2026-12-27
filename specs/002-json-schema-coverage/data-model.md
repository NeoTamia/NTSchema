# Data Model: Full coverage of the JSON Schema vocabulary

What spec 002 adds to the entities of [spec 001](../001-schema-model-validation/data-model.md), which all
hold unless a line below changes them. The signatures are in [contracts/java-api.md](contracts/java-api.md);
this document gives the fields, the relations and the rules checked at construction. Every built object
stays immutable and thread-safe. The decisions behind each part are in [research.md](research.md).

## Generic JSON value

Unchanged. Two of its uses widen: an enumeration and a constant accept every JSON value, containers included
(R3), and are compared with the JSON equality of spec 001 (`1` equals `1.0`, objects whatever the order of
their keys).

## Schema (shape): common part

Fields every shape has, in addition to `metadata` and `nullable`:

| Field | Type | Rules |
|---|---|---|
| `logic` | `Logic` | empty by default; refused on a `RefSchema` and a `VerdictSchema` |
| `anchor` | `Optional<String>` | `[A-Za-z][-A-Za-z0-9._]*`; only on the root shape of a document or the shape of a definition |
| `dynamicAnchor` | `Optional<String>` | same syntax and place |

### Logic

| Field | Type | Written as | Rules |
|---|---|---|---|
| `allOf` | `List<Schema>` | `allOf` | each call appends |
| `anyOf` | `List<Schema>` | `anyOf` | each call appends |
| `oneOf` | `List<Schema>` | `oneOf` | each call appends |
| `not` | `Optional<Schema>` | `not` | last call wins |
| `condition` | `Optional<Schema>` | `if` | last call wins |
| `then` | `Optional<Schema>` | `then` | last call wins |
| `otherwise` | `Optional<Schema>` | `else` | last call wins |

Each of the three is kept and written even without the others; `condition` alone, and `then` or `otherwise`
without `condition`, have no effect on the verdict, as JSON Schema states.

### Metadata (additive fields)

| Field | Type | Written as |
|---|---|---|
| `readOnly` | `boolean` | `readOnly: true` |
| `writeOnly` | `boolean` | `writeOnly: true` |
| `comment` | `Optional<String>` | `$comment` |
| `contentEncoding` | `Optional<String>` | `contentEncoding` |
| `contentMediaType` | `Optional<String>` | `contentMediaType` |
| `contentSchema` | `Optional<Schema>` | `contentSchema` (both dialects; an annotation in draft-07) |

Never checked (FR-008). `contentSchema` is a shape of the document: its references must resolve and it takes
part in the extraction of definitions, but the validator never applies it.

## New shapes

| Shape | Fields | Construction rules |
|---|---|---|
| `UnionSchema` | `members` (`List<Schema>`), `typed` (`boolean`) | members are `StringSchema`, `IntegerSchema`, `NumberSchema`, `BooleanSchema`, `ObjectSchema`, `MapSchema`, `ArraySchema`, `TupleSchema`; at most one member per JSON type (`integer` and `number` are one type); typed: at least 2 members; untyped: at least 1, no `IntegerSchema` and no `BooleanSchema` member, `nullable` refused; a member carries no metadata, no logic, no anchor and is not `nullable` |
| `ConstSchema` | `value` (`Object`, JSON value) | not `null`; `nullable` refused |
| `VerdictSchema` | `accepts` (`boolean`) | no metadata, no logic, no anchor, not `nullable`; two instances, `Schemas.accept()` and `Schemas.reject()` |

Validation of the new shapes:

- `UnionSchema` typed: `null` passes when `nullable`, else `missing-value`; a value whose JSON type a member
  covers is checked against that member (an integer against the integer or number member, a decimal against
  the number member, or the integer member, which gives `decimal-for-integer` or `wrong-type` as in spec 001);
  any other value is `wrong-type`, expected the list of the member types (`text or integer`).
- `UnionSchema` untyped: a value whose JSON type a member covers is checked against it; any other value,
  `null` included, is checked as a free value (spec 001, `AnySchema`).
- `ConstSchema`: JSON equality, else `not-in-enum`, expected the rendering of the value.
- `VerdictSchema`: `accept()` is checked as a free value (it accepts `null`, as `AnySchema` does, although
  `nullable()` is `false`); `reject()` gives `forbidden-value` for every value, `null` included, except in the
  places listed in [report-format.md](contracts/report-format.md#forbidden-value).

## Changed shapes

| Shape | New fields | New construction rules |
|---|---|---|
| `EnumSchema` | - | values may be any JSON value (containers included); still at least one, no duplicate, no `null` |
| `ObjectSchema` | `required` (`SequencedSet<String>`), `patternProperties` (`SequencedMap<String, Schema>`), `propertyNames` (`Optional<Schema>`), `dependentRequired` (`SequencedMap<String, SequencedSet<String>>`), `dependentSchemas` (`SequencedMap<String, Schema>`), `minProperties`, `maxProperties` (`OptionalInt`, ≥ 0), `unevaluatedProperties` (`Optional<Schema>`) | a key is not required twice; a required key, and a key a dependency requires, of a closed object without patterns of keys is a property or an extra name, on every closed object shape, a union member included (a deliberate refusal, spec FR-009); each pattern compiles (R18) and is not given twice; a dependency key lists no key twice (it may have both required keys and a shape); min ≤ max |
| `ArraySchema` | `contains` (`Optional<Schema>`), `minContains`, `maxContains` (`OptionalInt`, ≥ 0), `unevaluatedItems` (`Optional<Schema>`) | min ≤ max; `minContains`/`maxContains` without `contains` are kept, written, and have no effect |
| `TupleSchema` | `rest` (`Rest`: `CLOSED`, `OPEN` or `TYPED(Schema)`), `minItems`, `maxItems` (`OptionalInt`), `unique` (`boolean`), `contains`, `minContains`, `maxContains`, `unevaluatedItems` | `items` may be empty when `rest` is not `CLOSED`; `minItems` defaults to the number of items; a closed tuple has `minItems` ≤ its items, and its `maxItems`, when set, is not below `minItems` (`items: [a, b], additionalItems: false, maxItems: 2` is accepted; a `maxItems` at or above the prefix changes nothing); min ≤ max; the `contains` rules of `ArraySchema` |
| `MapSchema` | `propertyNames` (`Optional<Schema>`) | - |
| `RefSchema` | `target` (`Reference`) | `name` keeps its meaning for a definition reference (see below); no logic |

Remarks:

- **`required` amends FR-025 of spec 001**: an absent property gives no anomaly unless it is required, and a
  missing required key gives `missing-key` at the path of the object. A present `null` is the `missing-value`
  of spec 001, never a `missing-key`.
- A key matched by `properties` and by a pattern gets both shapes; the additional keys are those matched by
  neither and that are not extra names.
- `TupleSchema` of spec 001 is `rest = CLOSED`, `minItems = items.size()`: written and checked as before.

## Reference

What a `RefSchema` points to. A final class with factories (not a record: it has several components).

| Kind | Fields | Resolves to | Written as (root document) |
|---|---|---|---|
| `DEFINITION` | `name`, optional `documentId` | a definition of the current document, or of the document with that `$id` | `#/$defs/<name>`; an embedded document: its `$id`; another document: `<id>#/$defs/<name>` |
| `ANCHOR` | `name`, optional `documentId` | the static anchor of that name | `#<name>`, or `<id>#<name>` |
| `DOCUMENT` | `documentId` | the root of that document | `<id>` |
| `DYNAMIC` | `name`, optional `documentId` | the anchor of that name in the current document, or in the document with that `$id`, then the dynamic scope (R11) | `$dynamicRef: "#<name>"`, or `"<id>#<name>"` |

`RefSchema.name()` returns the name for the first, second and fourth kinds and the document `$id` for the
third. A reference resolves in the document it is written in (R4). A reference written inside an embedded
document that points outside it is written as an absolute URI built from the `$id` of the root, which must
be absolute.

## SchemaDocument

| Field | Type | Rules |
|---|---|---|
| `embedded` | `SequencedMap<String, SchemaDocument>` | declaration order; names share the namespace of `definitions`; each embedded document has an `$id` |

Rules added to `SchemaDocument.Builder.build()` (`InvalidSchemaException`, location as in spec 001, an
embedded document prefixing `definitions.<name>.` to the locations inside it):

1. Every reference resolves, in each document where it is reachable; a dynamic reference resolves statically
   to an anchor of its document.
2. No cycle of in-place parts (references, logic members, union members, dependent shapes) without a keyword
   that descends into the value (R5). This replaces rule 2 of spec 001, which it contains.
3. Anchors only on a root or a definition shape; a static anchor name once per document; no static and
   dynamic anchor of one name in one document.
4. An embedded document has an `$id`; no two documents of the tree have the same resolved `$id`; a reference
   that leaves an embedded document needs an absolute `$id` on the root document.
5. Each default conforms to its shape (spec 001), validated with the dynamic scope of the documents that lead
   from the root to the shape.

`resolve(RefSchema)` resolves in this document, a dynamic reference to its static target; for a reference
inside an embedded document, call `resolve` on that document.

## StringFormat (`enum`, additive values)

`DURATION`, `IDN_EMAIL`, `HOSTNAME`, `IDN_HOSTNAME`, `IPV4`, `IPV6`, `URI_REFERENCE`, `IRI`, `IRI_REFERENCE`,
`URI_TEMPLATE`, `JSON_POINTER`, `RELATIVE_JSON_POINTER`, `REGEX`, after the values of spec 001. Each is
written `format: "<name>"` in both dialects; the grammar each one checks is in
[contracts/formats.md](contracts/formats.md).

## Category (additive constants)

`MISSING_KEY`, `NO_ALTERNATIVE_MATCHES`, `SEVERAL_ALTERNATIVES_MATCH`, `FORBIDDEN_SHAPE`, `INVALID_KEY_NAME`,
`CONTAINS`, `FORBIDDEN_VALUE`, all `ERROR` by default. Codes and fields:
[report-format.md](contracts/report-format.md#categories).

## Anomaly (additive fields)

| Field | Type | Rules |
|---|---|---|
| `alternatives` | `List<Anomaly.Alternative>` | empty unless the anomaly holds alternatives; in index order |
| `selection` | `Optional<Anomaly.Selection>` | FR-057 only |
| `keyword` | `Optional<String>` | `anyOf` or `oneOf` for every anomaly of the validator that holds alternatives or a selection; written before each header of `format()` |

| Entity | Fields | Rules |
|---|---|---|
| `Anomaly.Alternative` | `index` (`int` ≥ 0), `anomalies` (`List<Anomaly>`) | the anomalies carry full paths (from the root of the validated value) |
| `Anomaly.Selection` | `key` (`String`), `alternative` (`OptionalInt`), `anomalies` (`List<Anomaly>`) | `alternative` set: the key selected it, and `anomalies` is empty; unset: `anomalies` holds the anomaly of the key, one of `missing-key` (key absent, at the path of the object), `missing-value` (key `null` and no alternative accepts `null`, at the path of the key) or `not-in-enum` (any other value, at the path of the key); a selection exists only for an object value |

`prefixed(Path)` moves the held anomalies too; `withSeverity(Severity)` changes the anomaly itself only.

## ValidationReport

Unchanged fields. `isSuccess()`, `errors()` and `warnings()` read the top-level anomalies only;
`withSeverity(Category, Severity)` replaces at every depth; `format()` adds the held lines
([report-format.md](contracts/report-format.md#line-of-format)).

## ValidationOptions

| Field | Type | Rules |
|---|---|---|
| `checkFormats` | `boolean` | default `true`; `false` turns off the standard formats (written as `format`), never the local formats of spec 001 |

## DialectException (package `write`)

| Field | Type | Rules |
|---|---|---|
| `dialect` | `Dialect` | the dialect asked for |
| `refusals` | `List<DialectException.Refusal>` | at least one; in the order the writer meets them |
| `Refusal` | `location` (`String`), `construct` (`String`) | location as in `InvalidSchemaException`; construct as written in JSON Schema (`unevaluatedProperties`, `$dynamicRef`, `minContains: 2`…) |

Thrown by `toJson`, `writeJson` (before anything is appended) and `toTree`. Extends
`IllegalArgumentException`, like `InvalidSchemaException`.

## Internal entities (not API)

| Entity | Role |
|---|---|
| Frame | the evaluation of one shape against one value: anomalies with their emission positions, evaluated keys and items, verdict with the default severities (an enum with room for "undecided", spec 003) |
| Join task | combines the frames of the parts of a shape when they are all complete |
| Emission position | persistent list of iteration indexes, recorded only under a `Join`; sorts the anomalies of merged parts in data order |
| Dynamic scope | persistent list of the documents entered from the root |
| Prepared facts | per shape, computed at `Validator.of`: has logic, has an unevaluated keyword, holds a dynamic reference, selecting key of each composition, static and dynamic resolutions, compiled patterns |
| Clean cache | spec 001's cache of containers validated without an anomaly, keyed by container, shape and annotation flag (R12) |
| ECMA-262 tree | the parse of a pattern, with the code point position of each node (R17) |
| Unicode tables | generated from UCD 15.0.0: default ignorables, case folding (C, S, F), Hangul syllable types, joining types, virama (R16), Script_Extensions and the binary properties of ECMA-262 (R18) |

## Relations

```text
Schema ── logic ──> Logic ──> * Schema (allOf, anyOf, oneOf, not, if, then, else)
Schema ── metadata ──> Metadata ── contentSchema ──> Schema (never applied)
UnionSchema ── members ──> * Schema (typed shapes)
ObjectSchema ──> properties, patternProperties, propertyNames, dependentSchemas, unevaluatedProperties ──> Schema
ArraySchema / TupleSchema ──> items | prefix + rest, contains, unevaluatedItems ──> Schema
RefSchema ── target ──> Reference ···> definition | anchor | document root (static), dynamic anchor (scope)
SchemaDocument ── embedded ──> * SchemaDocument (resources, each with its $id and its definitions)
Validator ──produces──> ValidationReport ──> * Anomaly ── alternatives ──> * Alternative ──> * Anomaly
                                                      └─ selection ──> Selection ──> * Anomaly
SchemaWriter ── dialect ──> text | tree, or DialectException ──> * Refusal
```
