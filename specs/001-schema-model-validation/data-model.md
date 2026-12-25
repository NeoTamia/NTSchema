# Data Model: Schema model, writing and validation

Entities of the core (package `re.neotamia.schema` and sub-packages). The exact signatures are in
[contracts/java-api.md](contracts/java-api.md); this document defines the fields, the relations and the rules
checked at construction. All the built objects are immutable and thread-safe.

## Generic JSON value

It is not a class: it is the convention shared by the values of the model (defaults, examples, enumerations,
extensions), the written tree and the validated data.

| Nature | Accepted Java types |
|---|---|
| object | `Map<String, ?>` (any implementation; non-null `String` keys) |
| list | `List<?>` |
| text | `String` |
| integer | `Byte`, `Short`, `Integer`, `Long`, `BigInteger` |
| decimal | `Float`, `Double`, `BigDecimal` (finite) |
| boolean | `Boolean` |
| null | `null` |

- **In the model** (default, examples, enumeration, extensions): any other value, a `NaN`/infinity, a
  number written with more than 10 000 digits ([json-schema-output.md](contracts/json-schema-output.md#json-text)),
  a non-text key, two keys of the same text in one map or a cyclic structure makes the construction fail.
  The value is copied deeply into unmodifiable `Map` (original iteration order preserved) and `List`.
- **In the validated data**: any other value gives a `wrong-type` anomaly (found: name of the class), never
  an exception. A `NaN` or an infinity (`Float`, `Double`) is classified `wrong-type` before any conversion
  to `BigDecimal`, hence never converted; the found value is rendered `NaN`, `Infinity` or `-Infinity`.
- **JSON equality** (enumeration, duplicates, check of the defaults): numbers equal by mathematical value
  (`1` == `1.0` == `BigDecimal("1.00")`), texts by exact equality (case included), objects by set of keys
  and values, lists by order and values. The keys are compared by their text, whatever the lookup of the
  map (an `IdentityHashMap` compares them by identity, a sorted map by its comparator). A map with a non-text
  key is outside the model and equal to no other map: it is reported `wrong-type` on its own, never as a
  duplicate. A map holding two keys of the same text (two distinct `String` instances of an
  `IdentityHashMap`) is no JSON object either, and equal to no other map: it is reported `wrong-type`
  (expected `unique key`, found the text, at the path of the map, once per text), never as a duplicate;
  the first entry of the text is validated, the next ones are not, since they would share its path. Any
  other value outside the model, nested in a container, is equal only to itself (the same instance): its
  own `equals` belongs to the data and is never called, since it could throw or overflow the stack. A
  cyclic value is not a JSON value: in a set, it is a duplicate only of itself (the same instance), never
  of another cycle of the same shape.
- **Written equality** (`equals`/`hashCode` of the model): the same, except that objects compare their
  entries in iteration order, since the writer keeps it; see [java-api.md](contracts/java-api.md#shapes).

## SchemaDocument

| Field | Type | Rules |
|---|---|---|
| `root` | `Schema` | mandatory |
| `definitions` | `SequencedMap<String, Schema>` | declaration order; names `[A-Za-z0-9._-]+`, unique |
| `id` | `Optional<String>` | written as `$id` if present; a URI reference (absolute or relative) without a non-empty fragment: `x.json` and `x.json#` pass, `x.json#a` is refused at `$id` (the 2020-12 meta-schema requires `^[^#]*#?$`, and the model is the same for both dialects) |

Rules checked by `SchemaDocument.Builder.build()` (`InvalidSchemaException`, with the location in the
model): the location is the path of the faulty shape in the model, prefixed `definitions.<name>.` under a
definition and without prefix at the root, for example `definitions.Server.properties.port` or
`properties.servers.items`.

1. Each `RefSchema` targets an existing definition.
2. No cycle of references without an intermediate container (`A → ref B → ref A`).
3. Each default value conforms to its shape (validation with the default severities; a warning is
   tolerated, an error is refused). This check is done here, and not at the `build()` of the shape,
   because a shape may contain references that only resolve in the document.

`SchemaDocument.of(Schema)` creates a document without definitions.

## Schema (shape): `sealed interface`

Fields common to all shapes:

| Field | Type | Rules |
|---|---|---|
| `metadata` | `Metadata` | see below |
| `nullable` | `boolean` | default `false`; `true`: `null` accepted |

Shapes (`final` classes) and their own fields:

| Shape | Fields | Construction rules |
|---|---|---|
| `StringSchema` | `minLength`, `maxLength` (`OptionalInt`, ≥ 0), `pattern` (`Optional<String>`), `format` (`Optional<StringFormat>`) | min ≤ max; pattern read in ECMA-262 (`u`) and compilable after check and translation (R8); local format and `pattern` mutually exclusive |
| `IntegerSchema` | `minimum`, `maximum`, `exclusiveMinimum`, `exclusiveMaximum` (`Optional<BigInteger>`), `multipleOf` (`Optional<BigInteger>`, > 0) | non-empty interval (e.g. min 5 / exclusiveMax 5 refused) |
| `NumberSchema` | same bounds as `Optional<BigDecimal>`, `multipleOf` (`Optional<BigDecimal>`, > 0) | non-empty interval |
| `BooleanSchema` | - | - |
| `NullSchema` | - | `nullable` has no effect (always true) |
| `EnumSchema` | `values` (`List<Object>`, JSON scalars, order preserved) | at least one value; no duplicate (JSON equality); `null` forbidden in the list (go through `nullable`) |
| `ObjectSchema` | `properties` (`SequencedMap<String, Schema>`), `additional` (`Additional`: `CLOSED`, `OPEN` or `TYPED(Schema)`), `extraNames` (`SequencedSet<String>`) | unique names; `extraNames` only if `CLOSED`, without overlap with `properties`; default: `CLOSED` |
| `ArraySchema` | `items` (`Schema`), `unique` (`boolean`; true = set), `minItems`, `maxItems` (`OptionalInt`) | min ≤ max |
| `TupleSchema` | `items` (`List<Schema>`, ≥ 1) | exact size = number of shapes |
| `MapSchema` | `values` (`Schema`), `minEntries`, `maxEntries` (`OptionalInt`) | min ≤ max |
| `AnySchema` | - | any generic value, `null` included; the validator traverses it like a declared container, so a value outside the model inside it is `wrong-type` (expected `generic value`), a non-text key of a map inside it is `wrong-type` (expected `text key`, at the path of the map), two keys of the same text in a map inside it are `wrong-type` (expected `unique key`, at the path of the map) and a container met again on its path is `cyclic-value` |
| `RefSchema` | `name` (`String`) | syntactically valid name; existence checked by the document |

Remarks:

- Object **closed** by default: it is the common case of NTConfig (FR-003 of the NTConfig spec 001); `open()`
  and `additional(Schema)` are explicit.
- The undeclared keys of an `open()` object, and the extra names of a closed one, take any generic value:
  their values are checked as an `AnySchema`.
- An object never has a mandatory property (FR-025).
- `TupleSchema` requires exactly as many items as shapes (`wrong size` otherwise).

## Metadata

| Field | Type | Written as |
|---|---|---|
| `title` | `Optional<String>` | `title` |
| `description` | `Optional<String>` | `description` |
| `markdownDescription` | `Optional<String>` | `markdownDescription` (and `description` if the latter is absent) |
| `defaultValue` | `hasDefault()` + `defaultValue()` (may be `null`) | `default` |
| `examples` | `List<Object>` | `examples` |
| `deprecated` | `boolean` | draft-07: `deprecationMessage`; 2020-12: `deprecated: true` + `deprecationMessage` |
| `deprecationMessage` | `Optional<String>` (`Deprecated.` when `deprecated()` is set without a message) | `deprecationMessage` |
| `extensions` | `SequencedMap<String, Object>` | copied as is, after the standard keywords |

Rules: an extension name does not start with `$` and is not a keyword NTSchema writes (list in
[json-schema-output.md](contracts/json-schema-output.md#reserved-keywords)); its values are generic JSON
values.

## StringFormat (`enum`)

`DATE`, `TIME`, `DATE_TIME`, `URI`, `EMAIL`, `UUID`, `LOCAL_DATE_TIME`, `LOCAL_TIME`. Writing and check:
[research.md](research.md) R7.

## Dialect (`enum`)

`DRAFT_07` (default), `DRAFT_2020_12`. Changes only the written keywords (FR-011).

## Path and PathSegment

| Entity | Fields | Rules |
|---|---|---|
| `Path` | segments (persistent linked list) | `Path.root()`; `key(String)`, `index(int ≥ 0)` create a child; equality by segments |
| `PathSegment` | `sealed`: `Key(String name)`, `Index(int index)` | - |

Text renderings: [report-format.md](contracts/report-format.md#path).

## Category

| Field | Type | Rules |
|---|---|---|
| `code` | `String` | core: `[a-z0-9-]+`; integrator: `[a-z0-9-]+:[a-z0-9-]+` (mandatory namespace) |
| `defaultSeverity` | `Severity` | - |

Equality and `hashCode` by `code`. List of the core categories:
[report-format.md](contracts/report-format.md#categories).

## Severity (`enum`)

`ERROR`, `WARNING`.

## Anomaly

| Field | Type | Rules |
|---|---|---|
| `path` | `Path` | mandatory |
| `category` | `Category` | mandatory |
| `severity` | `Severity` | mandatory (the one of the category after options, or fixed by the integrator) |
| `expected` | `String` | readable text, non-null (may be empty) |
| `found` | `String` | rendering of the found value (see report-format) |
| `message` | `String` | English, non-empty |
| `cycleTarget` | `Optional<Path>` | for `cyclic-value`: path of the first occurrence of the container, rendered in `found` |

Built by the validator, or by an integrator through `Anomaly.builder()`. `withSeverity(Severity)` and
`prefixed(Path)` return a copy; `prefixed(Path)` moves the `cycleTarget` too, with the `found` that renders
it and the generated message.

## ValidationReport

| Field | Type | Rules |
|---|---|---|
| `anomalies` | `List<Anomaly>` | traversal order of the value; addition order for a report built by hand |

Derived: `isSuccess()` ⇔ no `ERROR` anomaly (FR-026); `errors()`, `warnings()`. Operations:
`ValidationReport.of(...)`, `empty()`, `merge(ValidationReport...)` (concatenation in the order of the
arguments), `prefixed(Path)` (rebases all the anomalies under a path), `format()` (one line per anomaly).

## ValidationOptions

| Field | Type | Rules |
|---|---|---|
| `severityOverrides` | `Map<Category, Severity>` | any category, core or integrator |

`ValidationOptions.defaults()`: no replacement (basis of SC-002).

## Validator

Prepared once from a `SchemaDocument` and options (`Validator.of(document, options)`), reusable and
thread-safe. `validate(Object data)` → `ValidationReport`, raises nothing for any value (only a null
`document` argument is a programming error).

## Relations

```text
SchemaDocument 1 ── root ──> Schema
SchemaDocument 1 ── definitions ──> * Schema (by name)
ObjectSchema ── properties ──> * Schema ; ── additional(TYPED) ──> Schema
ArraySchema / MapSchema ──> Schema ; TupleSchema ──> * Schema
RefSchema ··· name ···> definition of the document
Validator ──> SchemaDocument + ValidationOptions ──produces──> ValidationReport ──> * Anomaly ──> Path, Category, Severity
SchemaWriter ──> Dialect ──reads──> SchemaDocument ──produces──> JSON text | generic tree
```

No life cycle: every built object is frozen; "modifying" goes through `toBuilder()` and produces a new
object.
