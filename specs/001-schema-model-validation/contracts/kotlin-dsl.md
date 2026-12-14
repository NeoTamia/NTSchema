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
    public var id: String?
    public fun root(schema: Schema)
    public fun define(name: String, schema: Schema)
}

/** Shape factories, available in every block. Named parameters = constraints; block = metadata. */
public interface ShapeFactory {
    public fun string(minLength: Int? = null, maxLength: Int? = null, pattern: String? = null,
                      format: StringFormat? = null, meta: MetaScope.() -> Unit = {}): StringSchema
    public fun integer(min: Long? = null, max: Long? = null, exclusiveMin: Long? = null,
                       exclusiveMax: Long? = null, multipleOf: Long? = null,
                       meta: MetaScope.() -> Unit = {}): IntegerSchema
    /** Bounds beyond 64 bits (distinct name: two overloads with defaults would be ambiguous). */
    public fun bigInteger(min: BigInteger? = null, max: BigInteger? = null, /* … */
                          meta: MetaScope.() -> Unit = {}): IntegerSchema
    public fun number(min: BigDecimal? = null, max: BigDecimal? = null, /* … */
                      meta: MetaScope.() -> Unit = {}): NumberSchema
    public fun bool(meta: MetaScope.() -> Unit = {}): BooleanSchema
    public fun nul(meta: MetaScope.() -> Unit = {}): NullSchema
    public fun enumOf(vararg values: Any?, meta: MetaScope.() -> Unit = {}): EnumSchema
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
