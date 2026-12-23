# Contract: JSON Schema output

What `SchemaWriter` produces for a `SchemaDocument`. Any output MUST be valid according to the official
meta-schema of its dialect (SC-001), and the same input MUST produce the same text byte for byte (FR-014).

## Dialects

| | draft-07 (default) | 2020-12 |
|---|---|---|
| `$schema` | `http://json-schema.org/draft-07/schema#` | `https://json-schema.org/draft/2020-12/schema` |
| definitions | `definitions` | `$defs` |
| reference | `#/definitions/<name>` | `#/$defs/<name>` |
| tuple | `items: [...]`, `additionalItems: false` | `prefixItems: [...]`, `items: false` |
| deprecated | `deprecationMessage` | `deprecated: true` + `deprecationMessage` |
| `$ref` with neighbors, without exclusion of `null` | `allOf: [{"$ref": …}]` + neighbors | `$ref` + neighbors directly |

The dialect never changes the constraints expressed (FR-011).

`$id` is the identifier of the document as given, written in both dialects. The model refuses at build
(location `$id`) an identifier that is not a URI reference, and one with a non-empty fragment: the 2020-12
meta-schema only allows an empty one (`^[^#]*#?$`), and a model must write a valid document in either
dialect, so `https://example.com/a.json#` is written and `https://example.com/a.json#anchor` is refused for
draft-07 too.

At the root, `$schema` and `definitions` are neighbors like the others, and draft-07 ignores every sibling of
a `$ref`: a draft-07 document whose root is a reference is therefore written `allOf: [{"$ref": …}]`, with
`$schema`, `$id` and `definitions` beside `allOf`. 2020-12 keeps the root `$ref` direct.

## Shape mapping

| Shape | Keywords written |
|---|---|
| `StringSchema` | `type: "string"`, `format`, `pattern`, `minLength`, `maxLength` |
| — format `LOCAL_DATE_TIME` / `LOCAL_TIME` | `pattern` (pattern of [research.md](../research.md) R7), no `format` |
| `IntegerSchema` | `type: "integer"`, `minimum`, `exclusiveMinimum`, `maximum`, `exclusiveMaximum`, `multipleOf` |
| `NumberSchema` | `type: "number"`, same bounds |
| `BooleanSchema` | `type: "boolean"` |
| `NullSchema` | `type: "null"` |
| `EnumSchema` | `enum: [...]` (no `type`) |
| closed `ObjectSchema` | `type: "object"`, `properties` (declared properties, then each name of `extraNames` → `true`), `additionalProperties: false` |
| open `ObjectSchema` | `type: "object"`, `properties` (no `additionalProperties`) |
| typed `ObjectSchema` | `type: "object"`, `properties`, `additionalProperties: {…}` |
| `ArraySchema` | `type: "array"`, `items: {…}`, `minItems`, `maxItems`, `uniqueItems: true` for a set |
| `TupleSchema` | `type: "array"`, tuple form of the dialect, `minItems: N` |
| `MapSchema` | `type: "object"`, `additionalProperties: {…}`, `minProperties`, `maxProperties` |
| `AnySchema` | `{}` (plus the possible metadata) |
| `RefSchema` without neighbor nor exclusion of `null` | `{"$ref": "<reference>"}` |

An empty `properties` is not written. An absent bound, length or size is not written. A `pattern` is
written as declared in the model, never rewritten: the translations of [research.md](../research.md) R8
(`$`, `.`, `\s`, `\b`, `\B`, `\u{…}`) only serve the internal compilation.

### Standard formats and third-party verdicts

The six standard formats are written `format: "<name>"` in both dialects, which is the right output: the
keyword is the same, only its default status differs. In 2020-12, `format` belongs to the
`format-annotation` vocabulary, so a validator left at the default of the specification treats it as an
annotation and accepts a text that this library reports as `invalid-format`; draft-07 leaves the assertion
optional too. The "same verdict in both dialects" of FR-011 therefore holds for the formats only with a
validator that asserts `format`: the comparison of SC-002 enables it explicitly
(`formatAssertionsEnabled(true)` in the test adapter of networknt), and a third-party verdict on a
standard format must be read with that setting in mind. The local formats are written as a `pattern`, which
every validator asserts, so they are not concerned.

## Accepted null value (`nullable`)

| Shape | Writing |
|---|---|
| shape with `type` | `type: ["<type>", "null"]` |
| `EnumSchema` | `null` added at the end of `enum` |
| `AnySchema`, `NullSchema` | unchanged |
| `RefSchema` | `anyOf: [{"$ref": …}, {"type": "null"}]` (the metadata stay next to `anyOf`) |

## Reference to a definition that accepts `null`

A definition **accepts `null`** if it is `nullable()`, or if it is a `NullSchema` or an `AnySchema`. A
`RefSchema` accepts `null` only if it is `nullable()`: even if its target accepts it, the validator
reports `missing-value` at the reference itself (FR-023).

A non-`nullable` `RefSchema` whose target definition accepts `null` excludes `null` at the reference:
`allOf: [{"$ref": …}, {"not": {"type": "null"}}]`. A bare `$ref` would accept `null`, since the target
accepts it, whereas the validator reports `missing-value` for a non-`nullable` value (FR-023). This is also
true when the target is an `AnySchema`: `null` data on a non-`nullable` reference to an `AnySchema`
definition → `missing-value`, and the writer excludes `null` the same way, through the same `allOf`.

- The item `{"not": {"type": "null"}}` joins the `allOf` that already carries the neighbors of the
  reference (`description`, `default`…), instead of being nested in a second `allOf`; the metadata stay
  next to `allOf`, as the rule on `$ref` neighbors requires ([research.md](../research.md) R9).
- The form is the same in both dialects: the dialect only changes its own keywords (FR-011), and `not`
  under `allOf` is valid everywhere. In 2020-12 too, this exclusion therefore goes through `allOf`: the
  direct neighbors of `$ref` are only allowed without exclusion of `null` (row of the dialects table).
- A `nullable` `RefSchema` keeps the `anyOf` form of the table above; a reference whose target already
  refuses `null` stays a bare `$ref`.

## Metadata

| Metadata | Writing |
|---|---|
| title | `title` |
| description | `description` |
| formatted description | `markdownDescription`; if no text description is provided, `description` also receives the formatted text |
| default | `default` |
| examples | `examples` (list, absent if empty) |
| deprecated | see dialects table; default message `Deprecated.` |
| extensions | copied after the standard keywords, in addition order |

## Definitions

- All the named definitions, in their declaration order, then the automatically extracted definitions, in
  order of first encounter (rules and naming: [research.md](../research.md) R9).
- A named definition is always written, even used once or never.
- One same instance of an anonymous shape encountered at least twice is extracted; two equal but distinct
  instances stay inline.
- The name of an extracted definition is the path of its first written occurrence, its segments joined by
  `.` — a property name, `items`, `items.N`, `values`, `additionalProperties`, prefixed by the name of the
  definition the path is written in, the final name of an extracted one included — with the other characters
  replaced by `_`, an empty segment written `_`, an extracted root named `root`, and the suffix `-2`, `-3`…
  when the name is already taken (rules and naming: [research.md](../research.md) R9).

## Keyword order (determinism)

In each schema object, the keywords present appear in this order:

```text
$schema, $id,                                   (root only)
$ref,                                           (2020-12, reference with neighbors)
title, description, markdownDescription, deprecated, deprecationMessage,
type, enum, format, pattern, minLength, maxLength,
minimum, exclusiveMinimum, maximum, exclusiveMaximum, multipleOf,
properties, additionalProperties, minProperties, maxProperties,
prefixItems, items, additionalItems, minItems, maxItems, uniqueItems,
allOf, anyOf, not,
default, examples,
<extensions in addition order>,
definitions | $defs                             (root only)
```

The properties follow the order of the model; the values (defaults, examples, extensions) keep the iteration
order they had at the construction of the model.

### Reserved keywords

An extension name cannot start with `$`, and it cannot be a keyword of **either** dialect: every name of the
`properties` of the two official meta-schemas is reserved, even the ones this version writes nothing of
(`required`, `const`, `if`/`then`/`else`, `oneOf`, `patternProperties`, `propertyNames`, `dependencies`,
`dependentRequired`/`dependentSchemas`, `contains`, `minContains`/`maxContains`, `prefixItems`,
`unevaluatedItems`/`unevaluatedProperties`, `contentEncoding`/`contentMediaType`/`contentSchema`,
`$anchor`/`$dynamicRef`/`$dynamicAnchor`/`$vocabulary`/`$recursiveRef`/`$recursiveAnchor`, `$comment`,
`readOnly`/`writeOnly`, `deprecated`…). An extension that took such a name would make the written schema say
something else than the model. `markdownDescription` and `deprecationMessage`, written by NTSchema itself, are
reserved too; any other vendor name (`x-…`) passes through untouched.

## JSON text

- 2-space indentation; `"key": value`; one entry per line; empty `{}` and `[]` on one line; line endings
  `\n`; final line break.
- Text escaping: `\"`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, other U+0000-U+001F and isolated surrogates as
  `\u00xx` / `\uxxxx` (lowercase hexadecimal); everything else as is (UTF-8 expected when writing the file).
- Numbers, according to the value: a whole value is written in digits, without exponent nor `.0`
  (`9223372036854775807`, `25565`), whatever its exponent: a whole value of 301 digits stays written in
  301 digits, never in an exponent form. A non-whole value is written without trailing zeros, in decimal
  notation if its decimal exponent is in [-6, 21], otherwise in scientific notation (`1.5E-7`).
- Bound: a number is written with at most **10 000 digits**, counted on the value without materialising it:
  a whole value counts its digits, trailing zeros included (`1E+9999` has 10 000 and passes, `1E+10000`
  has 10 001), any other value counts its significant digits (`1E-1000000000` has one). The model refuses a
  longer number at `build()` with an `InvalidSchemaException` at its location (`minimum`, `multipleOf`,
  `values`, `defaultValue.limits[]`, `extension.x-max`…), in every place a number reaches the output: the
  bounds of an integer or a decimal shape, the values of an enumeration, the default, the examples and the
  extensions. Without it, `number().maximum(new BigDecimal("1E+1000000000"))` would ask the writer for a
  billion digits.

## Generic tree (`toTree`)

Same structure as the text: unmodifiable `Map<String, Object>` (order above), `List`, `String`, `Boolean`,
whole numbers as `Long` (or `BigInteger` beyond 64 bits), non-whole numbers as `BigDecimal`. Writing this
tree with the text writer gives back exactly `toJson`.

## Depth of the model

The validation is iterative and terminates whatever the depth of the model or of the data (FR-028), but the
writer is not: building the tree (`toTree`) and freezing it recurse once per level of nesting of the model,
and the text writer of `toJson`, which writes that same tree, recurses too. A model nested deeply enough
therefore ends the write with a `StackOverflowError` instead of a document. With the default thread stack of
a 64-bit JDK 21 (1 MiB), a rough measurement gives the first overflow between about 600 and 1,300 levels of
objects nested through one property each, and around 1,300 levels of lists or dictionaries, the exact figure
depending on the JIT state and on the stack the caller already uses. A model of a few hundred levels is
written; a deeper one needs a larger stack (`-Xss`, or a `Thread` created with a larger stack size) until the
writer becomes iterative. A recursive model is not deep in this sense: its recursion goes through a
reference, written once as a definition.

## Example (draft-07)

Model of the example of [java-api.md](java-api.md#usage-example-non-normative):

```json
{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "type": "object",
  "properties": {
    "servers": {
      "type": "array",
      "items": {
        "$ref": "#/definitions/Server"
      }
    },
    "$schema": true
  },
  "additionalProperties": false,
  "definitions": {
    "Server": {
      "type": "object",
      "properties": {
        "host": {
          "description": "Host name",
          "type": "string",
          "minLength": 1
        },
        "port": {
          "type": "integer",
          "minimum": 1,
          "maximum": 65535,
          "default": 25565
        }
      },
      "additionalProperties": false
    }
  }
}
```

In 2020-12, only the value of `$schema`, the `$defs` key and the `#/$defs/Server` reference change.
