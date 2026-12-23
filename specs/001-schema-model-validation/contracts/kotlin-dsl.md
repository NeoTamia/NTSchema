# Contract: Kotlin DSL (`ntschema-kotlin`)

Package `re.neotamia.schema.kotlin`. The module depends on `ntschema-core` (as `api`) and on `kotlin-stdlib`
(as `api`). Each function of the DSL calls exactly one builder of the core: the DSL adds **no** behavior
(constitution II). `explicitApi()` mode; KDoc on every public symbol.

## Surface

```kotlin
@DslMarker public annotation class SchemaDsl

/** Builds a document (root + definitions). */
public fun schemaDocument(block: DocumentScope.() -> Unit): SchemaDocument

/** Builds a single shape (document without definitions through SchemaDocument.of). */
public fun schema(block: ShapeFactory.() -> Schema): Schema

@SchemaDsl
public class DocumentScope : ShapeFactory {
    public var id: String?              // the last value is applied at build(); null = no `$id`
    public fun root(schema: Schema)
    public fun define(name: String, schema: Schema)
}

/** Shape factories, available in every block. Named parameters = constraints; block = metadata. */
@SchemaDsl
public interface ShapeFactory {
    public fun string(minLength: Int? = null, maxLength: Int? = null, pattern: String? = null,
                      format: StringFormat? = null, meta: MetaScope.() -> Unit = {}): StringSchema
    public fun integer(min: Long? = null, max: Long? = null, exclusiveMin: Long? = null,
                       exclusiveMax: Long? = null, multipleOf: Long? = null,
                       meta: MetaScope.() -> Unit = {}): IntegerSchema
    /** Bounds beyond 64 bits (distinct name: two overloads with defaults would be ambiguous). */
    public fun bigInteger(min: BigInteger? = null, max: BigInteger? = null, /* … */
                          meta: MetaScope.() -> Unit = {}): IntegerSchema
    /** Bounds: BigDecimal as is; BigInteger, Long, Int, Short, Byte exactly; Double, Float through the
     *  double setter of the core (NaN and infinities refused there); any other Number refused. */
    public fun number(min: Number? = null, max: Number? = null, /* … */
                      meta: MetaScope.() -> Unit = {}): NumberSchema
    public fun bool(meta: MetaScope.() -> Unit = {}): BooleanSchema
    public fun nul(meta: MetaScope.() -> Unit = {}): NullSchema
    /** One argument per value: spread an array with enumOf(*array). */
    public fun enumOf(vararg values: Any?, meta: MetaScope.() -> Unit = {}): EnumSchema
    /** The iterable (a collection included) is the list of the values; Kotlin picks it over the vararg one. */
    public fun enumOf(values: Iterable<*>, meta: MetaScope.() -> Unit = {}): EnumSchema
    /** The sequence is the list of the values too. */
    public fun enumOf(values: Sequence<*>, meta: MetaScope.() -> Unit = {}): EnumSchema
    public fun obj(block: ObjectScope.() -> Unit): ObjectSchema
    public fun list(items: Schema, minItems: Int? = null, maxItems: Int? = null,
                    meta: MetaScope.() -> Unit = {}): ArraySchema
    public fun set(items: Schema, minItems: Int? = null, maxItems: Int? = null,
                   meta: MetaScope.() -> Unit = {}): ArraySchema
    public fun tuple(vararg items: Schema, meta: MetaScope.() -> Unit = {}): TupleSchema
    public fun map(values: Schema, minEntries: Int? = null, maxEntries: Int? = null,
                   meta: MetaScope.() -> Unit = {}): MapSchema
    public fun any(meta: MetaScope.() -> Unit = {}): AnySchema
    public fun ref(name: String, meta: MetaScope.() -> Unit = {}): RefSchema
}

@SchemaDsl
public open class MetaScope {
    public var title: String?
    public var description: String?
    public var markdownDescription: String?
    public var default: Any?            // assigning it (even to null) marks the presence of a default
    public fun noDefault()              // withdraws a default assigned before; `default = null` declares one
    public var examples: List<Any?>
    public var deprecated: String?      // message; "" = default message
    public var nullable: Boolean
    public fun extension(keyword: String, value: Any?)
}

@SchemaDsl
public class ObjectScope : MetaScope(), ShapeFactory {
    public fun property(name: String, schema: Schema)
    public fun closed()                  // default
    public fun open()
    public fun additional(schema: Schema)
    public fun allowExtra(vararg names: String)
}

// Writing and validation
public fun SchemaDocument.toJson(dialect: Dialect = Dialect.DRAFT_07): String
public fun SchemaDocument.toTree(dialect: Dialect = Dialect.DRAFT_07): Map<String, Any?>
public fun SchemaDocument.validate(data: Any?, options: ValidationOptions = ValidationOptions.defaults()): ValidationReport
public fun validationOptions(block: ValidationOptions.Builder.() -> Unit): ValidationOptions
```

The `Path`, `Anomaly`, `ValidationReport`, `Category` types of the core are used as is (Java accessors seen
as Kotlin properties); the module creates no equivalent of them.

`DocumentScope`, `ObjectScope`, `MetaScope` and `ShapeFactory` itself carry the `@SchemaDsl` marker: a block
never sees the members of an outer scope of the DSL, so `schema { id = "leaked" }` inside a document does not
compile, and neither does `obj { property("a", schema { nullable = true; string() }) }` (the `nullable` of the
outer object would be the only candidate). The three scopes have an `internal constructor`: the DSL creates
them, an integrator does not.

## Error locations

The DSL checks nothing itself: a scope hands every call to the builder of the core as it happens, so a document
it refuses is refused for the same reason as the Java API, worded the same way. What the document checks itself
is also reported at the same location, so the message is the same too: a definition declared twice
(`definitions.A: this definition is declared twice`), a document without a root
(`root: a document needs a root shape`).

A shape factory returns the built shape (the surface above), so a shape is built as soon as its factory is
called, before the place it holds in the document is known; `obj {}` is such a factory. An inconsistency of the
shape itself — an inverted bound, a pattern ECMAScript refuses, a property declared twice in an object — is
therefore reported where the shape is completed, located by its own keywords: `minLength`, and not
`definitions.Server.properties.port.minLength`; ``properties: `a` is declared twice``, and not
``definitions.S.properties: `a` is declared twice``. The Java API prefixes that location because it receives
the builder of the shape and not the built shape; the two agree only for the root shape itself, which the Java
API does not prefix either. Everything the document checks itself runs on the built shapes and keeps the location of
[data-model.md](../data-model.md), prefixed `definitions.<name>.` under a definition and without prefix at the
root: `definitions.Server.properties.port` (a default that does not conform, a reference to a missing
definition) or `properties.servers.items`. Both kinds are covered by `DslErrorsTest`.

## Example (same document as the Java example)

```kotlin
val doc = schemaDocument {
    define("Server", obj {
        property("host", string(minLength = 1) { description = "Host name" })
        property("port", integer(min = 1, max = 65535) { default = 25565 })
    })
    root(obj {
        property("servers", list(ref("Server")))
        allowExtra("\$schema")
    })
}
check(doc.toJson() == SchemaWriter.draft07().toJson(javaDoc))   // US5 sc. 1
```

## Checks

- Equivalence: for each test case of the DSL, the `toJson` output is identical to the one of the same
  document built with the Java API (US5 sc. 1).
- Isolation: `ntschema-core` never sees `kotlin-stdlib` (US5 sc. 2, `verifyNoRuntimeDependencies`).
