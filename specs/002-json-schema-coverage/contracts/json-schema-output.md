# Contract: JSON Schema output (additions of spec 002)

Extends [the output contract of spec 001](../../001-schema-model-validation/contracts/json-schema-output.md),
which holds unchanged: a model built with the API of spec 001 is written byte for byte as before (SC-007).
Every output MUST stay valid against the official meta-schema of its dialect (SC-001) and deterministic
(FR-042). Decisions: [research.md](../research.md) R6 to R8.

## Dialects

Rows added to the table of spec 001:

| | draft-07 | 2020-12 |
|---|---|---|
| dependencies | one `dependencies` object: the keys of `dependentRequired` in model order, then the keys of `dependentSchemas` not written yet; a key with both is written once, at its `dependentRequired` place, as `{"allOf": [{"required": [names…]}, {shape}]}` | `dependentRequired: {…}`, `dependentSchemas: {…}` |
| tuple with a typed rest | `items: [...]`, `additionalItems: {…}` | `prefixItems: [...]`, `items: {…}` |
| tuple with an open rest | `items: [...]` | `prefixItems: [...]` |
| tuple without prefix | no `items` list; a typed rest is `items: {…}` | no `prefixItems`; a typed rest is `items: {…}` |
| anchor | `$id: "#<name>"` | `$anchor: "<name>"` |
| dynamic anchor | refused (`DialectException`) | `$dynamicAnchor: "<name>"` |
| dynamic reference | refused | `$dynamicRef: "#<name>"`, or `"<id>#<name>"` to another document |
| `unevaluatedProperties`, `unevaluatedItems` | refused | as is |
| `contains` | `contains` alone, when `minContains` is absent or 1 and `maxContains` is absent; refused otherwise, and a `minContains` or `maxContains` without `contains` is refused too | `contains`, `minContains`, `maxContains`, each written even without the others |
| a shape with both a document `$id` and an anchor | refused (both are `$id` in draft-07) | `$id` and `$anchor` |
| `contentSchema` | written as is (an annotation draft-07 does not define) | as is |
| a `$ref` with siblings | `allOf: [{"$ref": …}]` + siblings, as in spec 001; the siblings now include an anchor and the `$id` of an embedded document | `$ref` + siblings directly |

Every other new keyword (`required`, `const`, `enum` of containers, `if`/`then`/`else`, `oneOf`, `allOf`,
`anyOf`, `not`, `patternProperties`, `propertyNames`, `minProperties`, `maxProperties`, `readOnly`,
`writeOnly`, `$comment`, `contentEncoding`, `contentMediaType`, `true`, `false`, every `format` name) is
written the same way in both dialects.

### Draft-07 refusals (FR-041)

`SchemaWriter.of(Dialect.DRAFT_07)` refuses a model that holds any construct marked "refused" above: it
throws a `DialectException` listing every such construct with its location in the model, in the order of the
writing, before anything is written (`writeJson` appends nothing). Nothing is dropped or approximated. The
same model is written in 2020-12.

The order of the writing is the one of the text: the root first, then the definitions in their written order
(the named ones, then the extracted ones); inside a shape, a refusal of the shape itself first, then its
keywords and the shapes they hold in the keyword order below, the shapes of one keyword in the order the dialect
writes them (in draft-07, the dependent shapes of the keys of `dependentRequired` first). A shape extracted as a
definition is reported at its definition, located at its first written occurrence, the place its generated name
comes from; a shape met twice is reported once.

## Shape mapping

Rows added to the table of spec 001:

| Shape | Keywords written |
|---|---|
| `UnionSchema` typed | `type: [<member types in member order>]` (`"null"` last when `nullable`), then the keywords of every member, merged in the keyword order below |
| `UnionSchema` untyped | the keywords of every member, merged, and no `type` |
| `ConstSchema` | `const: <value>` (no `type`) |
| `VerdictSchema` | `true` or `false` (the whole schema) |
| `EnumSchema` with containers | `enum: [...]`, the containers written like a default |
| `ObjectSchema` (new keywords) | `patternProperties`, `propertyNames`, `required`, dependencies, `minProperties`, `maxProperties`, `unevaluatedProperties` |
| `ArraySchema` (new keywords) | `contains`, `minContains`, `maxContains`, `unevaluatedItems` |
| `TupleSchema` | tuple form of the dialect (rows above), `minItems` when above 0, `maxItems`, `uniqueItems: true`, the `contains` keywords, `unevaluatedItems` |
| `MapSchema` (new keyword) | `propertyNames` |
| any shape | its logic: `allOf`, `anyOf`, `oneOf`, `not`, `if`, `then`, `else` (each written even without the others: `then` without `if` is written, with no effect); its anchors; its annotations |

A member of a union writes no `type` and no metadata of its own. `required` and the required-key lists keep
their declaration order. A `reject()` written in the place of a schema is `false`: `items: false`,
`additionalProperties: false`, `unevaluatedProperties: false`, `properties: {"x": false}`.

A closed tuple of spec 001 (`rest` closed, `minItems` equal to its items) is written as before:
`items: [...], additionalItems: false, minItems: N` in draft-07, `prefixItems: [...], items: false,
minItems: N` in 2020-12.

## Embedded documents and references

An embedded document is written in the definitions of the document that holds it, as one object:

```json
"list": {
  "$id": "list",
  "type": "array",
  "items": { "$dynamicRef": "#items" },
  "$defs": {
    "items": { "$dynamicAnchor": "items" }
  }
}
```

Its `$id` comes first, its own definitions last (`definitions` in draft-07), and its root's keywords in
between, in the keyword order below. `$schema` is written only at the root of the outermost document.

| Reference | Written from the root document | Written from an embedded document |
|---|---|---|
| definition of the same document | `#/$defs/<name>` | `#/$defs/<name>` |
| definition that is an embedded document | its `$id` as declared | absolute `$id`, resolved against the root `$id` |
| definition of another document | `<id as declared>#/$defs/<name>` | `<absolute id>#/$defs/<name>` |
| static anchor of the same document | `#<name>` | `#<name>` |
| static anchor of another document | `<id>#<name>` | `<absolute id>#<name>` |
| root of a document | `<id>` | `<absolute id>` |
| dynamic reference | `#<name>`, or `<id>#<name>` for another document (`$dynamicRef`) | `#<name>`, or `<absolute id>#<name>` (`$dynamicRef`) |

Draft-07 writes `#/definitions/<name>` instead of `#/$defs/<name>`. A reference written from an embedded
document to another document needs an absolute `$id` on the root document, which the build checks (R4).

The definitions of each document are written in this order: the named definitions in declaration order, the
definitions extracted from that document (spec 001, R9), then the embedded documents in declaration order.
Extraction plans each document on its own and never moves a shape from one document to another.

## Compositions in the shape of a reference form of spec 001 (FR-042)

The writer writes these compositions as the reference of spec 001 they spell (research.md R8). In each, the
references and `nul()` are bare (no metadata, no annotation, no anchor, not nullable), and the free shape
holds nothing but metadata, annotations and that logic.

| Model | Written as | Text |
|---|---|---|
| `any().anyOf(ref(X), nul())` | `ref(X).nullable(true)` with the metadata of the free shape | `anyOf: [{"$ref": …}, {"type": "null"}]` |
| `any().allOf(ref(X), any().not(nul()))`, `X` accepting `null` | `ref(X)` with the metadata of the free shape | `allOf: [{"$ref": …}, {"not": {"type": "null"}}]` |
| draft-07: `any().<neighbour>.allOf(ref(X))`, `X` refusing `null`, at least one neighbour | `ref(X)` with those neighbours | `allOf: [{"$ref": …}]` + neighbours |

The inner reference is written bare even where it would carry the exclusion of `null` on its own. The
validator keeps validating the composition as a composition (its report differs from the reference's only in
form, FR-042).

## Keyword order

Replaces the order of spec 001, every keyword of which keeps its relative place:

```text
$schema,                                          (root of the outermost document only)
$id, $anchor, $dynamicAnchor,                     ($id: documents only; an anchor is `$id: "#name"` in draft-07)
$ref, $dynamicRef,                                (2020-12 reference with neighbours)
$comment,
title, description, markdownDescription, deprecated, deprecationMessage, readOnly, writeOnly,
type, const, enum, format, pattern, minLength, maxLength,
contentEncoding, contentMediaType, contentSchema,
minimum, exclusiveMinimum, maximum, exclusiveMaximum, multipleOf,
properties, patternProperties, additionalProperties, propertyNames, required,
dependencies | dependentRequired, dependentSchemas,
minProperties, maxProperties, unevaluatedProperties,
prefixItems, items, additionalItems, contains, minContains, maxContains,
minItems, maxItems, uniqueItems, unevaluatedItems,
allOf, anyOf, oneOf, not, if, then, else,
default, examples,
<extensions in addition order>,
definitions | $defs                               (root and embedded documents)
```

In draft-07, a reference with neighbours (spec 001) is written with its neighbours in this order and its
`allOf` at the `allOf` place; a reference carries no logic of its own (research.md R2), so that `allOf`
never holds anything but the reference and, for the exclusion of `null`, the `not` of spec 001.

## Reserved keywords

Unchanged: the reserved list of spec 001 already holds every keyword this spec writes.

## Example (2020-12): a plugin action chosen by its `type`

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "array",
  "items": {
    "oneOf": [
      { "$ref": "#/$defs/Sound" },
      { "$ref": "#/$defs/Message" }
    ]
  },
  "$defs": {
    "Sound": {
      "type": "object",
      "properties": {
        "type": { "const": "sound" },
        "volume": { "type": "number", "minimum": 0 }
      },
      "additionalProperties": false,
      "required": ["type", "volume"]
    },
    "Message": {
      "type": "object",
      "properties": {
        "type": { "const": "message" },
        "text": { "type": "string" }
      },
      "additionalProperties": false,
      "required": ["type", "text"]
    }
  }
}
```

The text writer puts one entry per line, as spec 001 states; the lists above are folded for reading only.
