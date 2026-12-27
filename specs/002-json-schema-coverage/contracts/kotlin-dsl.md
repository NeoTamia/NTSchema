# Contract: Kotlin DSL (additions of spec 002)

Extends [the DSL contract of spec 001](../../001-schema-model-validation/contracts/kotlin-dsl.md): package
`re.neotamia.schema.kotlin`, `explicitApi()`, KDoc on every public symbol, each function calls exactly one
builder method of the core and checks nothing itself (constitution II), the scopes carry `@SchemaDsl` and
have an `internal constructor`. The existing calls keep compiling (research.md R20); the module is unreleased
and makes no binary-compatibility promise before 1.0.

## Common part: `MetaScope`

Every shape factory already takes a `MetaScope` block; it gains the logic, the anchors and the annotations.

```kotlin
public open class MetaScope {
    // spec 001 members unchanged, plus:
    public fun allOf(vararg shapes: Schema)
    public fun anyOf(vararg shapes: Schema)
    public fun oneOf(vararg shapes: Schema)
    public fun not(shape: Schema)
    /** `if` / `then` / `else`: both branches optional, `if` alone is kept and written. */
    public fun condition(test: Schema, then: Schema? = null, otherwise: Schema? = null)
    /** `then` and `else` without `if`: kept and written, no effect on the verdict. */
    public var then: Schema?
    public var otherwise: Schema?
    public var anchor: String?
    public var dynamicAnchor: String?
    public var readOnly: Boolean
    public var writeOnly: Boolean
    public var comment: String?                // `$comment`
    public var contentEncoding: String?
    public var contentMediaType: String?
    public var contentSchema: Schema?
}
```

A shape made only of a composition is a free shape with logic: `any { oneOf(a, b, c) }`. The DSL has no
top-level `anyOf(…)` factory, so inside `obj { … }`, which is both a `MetaScope` and a `ShapeFactory`,
`anyOf(…)` always adds the logic of that object.

## Typed scopes

```kotlin
public class ArrayScope : MetaScope {
    public fun contains(shape: Schema, min: Int? = null, max: Int? = null)
    public var minContains: Int?               // also settable without contains, with no effect
    public var maxContains: Int?
    public fun unevaluatedItems(shape: Schema)
}

public class TupleScope : MetaScope {
    public fun closed()                        // default
    public fun open()
    public fun rest(shape: Schema)
    public var minItems: Int?
    public var maxItems: Int?
    public var unique: Boolean
    public fun contains(shape: Schema, min: Int? = null, max: Int? = null)
    public var minContains: Int?
    public var maxContains: Int?
    public fun unevaluatedItems(shape: Schema)
}

public class ObjectScope : MetaScope(), ShapeFactory {
    // spec 001 members unchanged, plus:
    public fun required(vararg names: String)
    public fun requiredProperty(name: String, schema: Schema)
    public fun patternProperty(pattern: String, schema: Schema)
    public fun propertyNames(schema: Schema)
    public fun dependentRequired(key: String, vararg required: String)
    public fun dependentSchema(key: String, schema: Schema)
    public var minProperties: Int?
    public var maxProperties: Int?
    public fun unevaluatedProperties(schema: Schema)
}

public class MapScope : MetaScope {
    public fun propertyNames(schema: Schema)
}
```

The block parameters of `list`, `set`, `tuple` and `map` become `ArrayScope.() -> Unit`,
`TupleScope.() -> Unit` and `MapScope.() -> Unit`. Their erased JVM type is unchanged, and a
`MetaScope.() -> Unit` value still fits (the receiver of a function type is contravariant).

## New factories on `ShapeFactory`

```kotlin
public interface ShapeFactory {
    // spec 001 factories unchanged, plus:
    public fun constant(value: Any, meta: MetaScope.() -> Unit = {}): ConstSchema
    public fun union(vararg members: Schema, meta: MetaScope.() -> Unit = {}): UnionSchema
    public fun untyped(vararg members: Schema, meta: MetaScope.() -> Unit = {}): UnionSchema
    public fun accept(): VerdictSchema
    public fun reject(): VerdictSchema
    public fun refAnchor(anchor: String, meta: MetaScope.() -> Unit = {}): RefSchema
    public fun refAnchor(document: String, anchor: String, meta: MetaScope.() -> Unit = {}): RefSchema
    public fun ref(document: String, name: String, meta: MetaScope.() -> Unit = {}): RefSchema
    public fun refDocument(document: String, meta: MetaScope.() -> Unit = {}): RefSchema
    public fun dynamicRef(anchor: String, meta: MetaScope.() -> Unit = {}): RefSchema
    /** The document `$id` first, as `Schemas.dynamicRef(documentId, anchor)` and `Reference.dynamic(documentId, anchor)`. */
    public fun dynamicRef(document: String, anchor: String, meta: MetaScope.() -> Unit = {}): RefSchema
}
```

`ref(name)` of spec 001 keeps its signature. The new formats are the new values of `StringFormat`, passed to
`string(format = …)` as in spec 001.

## Documents and options

```kotlin
public class DocumentScope : ShapeFactory {
    // spec 001 members unchanged, plus:
    public fun embed(name: String, document: SchemaDocument)
}
```

`validationOptions { checkFormats(false) }` goes through the core builder, as every option of spec 001 does.
`toJson`/`toTree` throw the core's `DialectException` for a model draft-07 cannot express. `Anomaly`,
`Anomaly.Alternative` and `Anomaly.Selection` are the core types, seen with Kotlin property syntax.

## Example (same document as the Java example)

```kotlin
val doc = schemaDocument {
    define("Sound", obj {
        requiredProperty("type", constant("sound"))
        requiredProperty("volume", number(min = 0))
    })
    define("Message", obj {
        requiredProperty("type", constant("message"))
        requiredProperty("text", string())
    })
    val sound = ref("Sound")
    val message = ref("Message")
    root(list(any { oneOf(sound, message) }))
}
check(doc.toJson(Dialect.DRAFT_2020_12) == SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(javaDoc)) // SC-009
```

## Checks

- Equivalence (SC-009): for every new golden of the core, the DSL builds the same document and `toJson`
  gives the same text in each dialect that expresses it.
- Errors: a model the core refuses is refused with the core's message and location (spec 001 rules on where
  a shape built by a factory is located).
