package re.neotamia.schema.kotlin

import re.neotamia.schema.AnySchema
import re.neotamia.schema.ArraySchema
import re.neotamia.schema.BooleanSchema
import re.neotamia.schema.EnumSchema
import re.neotamia.schema.IntegerSchema
import re.neotamia.schema.MapSchema
import re.neotamia.schema.NullSchema
import re.neotamia.schema.NumberSchema
import re.neotamia.schema.ObjectSchema
import re.neotamia.schema.RefSchema
import re.neotamia.schema.Schema
import re.neotamia.schema.SchemaBuilder
import re.neotamia.schema.Schemas
import re.neotamia.schema.StringFormat
import re.neotamia.schema.StringSchema
import re.neotamia.schema.TupleSchema
import java.math.BigDecimal
import java.math.BigInteger

/**
 * The metadata and the accepted null value of a shape, written in the trailing block of every factory.
 *
 * <p>Assigning [default] — `null` included — declares a default value; leaving the properties untouched
 * declares nothing. The scope only records what the block wrote: it applies it to the builder of the core
 * afterwards, so the DSL never adds a rule of its own (constitution II).
 */
@SchemaDsl
public open class MetaScope {
    /** The `title` of the shape. */
    public var title: String? = null

    /** The `description` of the shape. */
    public var description: String? = null

    /** The `markdownDescription`; it also becomes the `description` when that one is absent. */
    public var markdownDescription: String? = null

    /**
     * The `default` value of the shape.
     *
     * <p>Assigning it, `null` included, marks the presence of a default: a `null` default is written only for
     * a shape that accepts `null`.
     */
    public var default: Any? = null
        set(value) {
            field = value
            hasDefault = true
        }

    /** The `examples` of the shape, in order. */
    public var examples: List<Any?> = emptyList()

    /** The deprecation message; the empty string stands for the default message, `Deprecated.`. */
    public var deprecated: String? = null

    /** Whether the shape accepts `null`. */
    public var nullable: Boolean = false

    private var hasDefault: Boolean = false

    private val extensions: MutableMap<String, Any?> = LinkedHashMap()

    /**
     * Adds an extension keyword, copied after the standard keywords in addition order.
     *
     * @param keyword the name of the extension, neither `$`-prefixed nor a keyword of the writing contract
     * @param value the generic JSON value
     */
    public fun extension(keyword: String, value: Any?) {
        extensions[keyword] = value
    }

    /**
     * Applies the metadata, then the accepted null value, to a builder of the core.
     *
     * @param builder the builder of the shape
     */
    internal fun applyTo(builder: SchemaBuilder<*, *>) {
        title?.let { builder.title(it) }
        description?.let { builder.description(it) }
        markdownDescription?.let { builder.markdownDescription(it) }
        if (hasDefault) builder.defaultValue(default)
        if (examples.isNotEmpty()) builder.examples(*examples.toTypedArray())
        deprecated?.let { message ->
            if (message.isEmpty()) builder.deprecated() else builder.deprecated(message)
        }
        if (nullable) builder.nullable(true)
        extensions.forEach { (keyword, value) -> builder.extension(keyword, value) }
    }
}

/**
 * The factories of the shapes, available in every block of the DSL.
 *
 * <p>The named parameters are the constraints and the trailing block is the metadata; each factory calls
 * exactly one builder of the core and returns the built shape, so a shape composes in place:
 * `property("servers", list(ref("Server")))`.
 */
public interface ShapeFactory {
    /**
     * A text shape.
     *
     * @param minLength the shortest accepted length, in code points
     * @param maxLength the longest accepted length, in code points
     * @param pattern the accepted ECMA-262 pattern, as declared
     * @param format the standard format the text must match, or a local one
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun string(
        minLength: Int? = null,
        maxLength: Int? = null,
        pattern: String? = null,
        format: StringFormat? = null,
        meta: MetaScope.() -> Unit = {}
    ): StringSchema {
        val builder = Schemas.string()
        minLength?.let { builder.minLength(it) }
        maxLength?.let { builder.maxLength(it) }
        pattern?.let { builder.pattern(it) }
        format?.let { builder.format(it) }
        return built(builder, meta)
    }

    /**
     * An integer shape, the bounds fitting 64 bits.
     *
     * @param min the smallest accepted value, inclusive
     * @param max the greatest accepted value, inclusive
     * @param exclusiveMin the smallest accepted value, excluded
     * @param exclusiveMax the greatest accepted value, excluded
     * @param multipleOf the positive multiple the value must be
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun integer(
        min: Long? = null,
        max: Long? = null,
        exclusiveMin: Long? = null,
        exclusiveMax: Long? = null,
        multipleOf: Long? = null,
        meta: MetaScope.() -> Unit = {}
    ): IntegerSchema {
        val builder = Schemas.integer()
        min?.let { builder.minimum(it) }
        max?.let { builder.maximum(it) }
        exclusiveMin?.let { builder.exclusiveMinimum(it) }
        exclusiveMax?.let { builder.exclusiveMaximum(it) }
        multipleOf?.let { builder.multipleOf(it) }
        return built(builder, meta)
    }

    /**
     * An integer shape whose bounds go beyond 64 bits.
     *
     * <p>A distinct name, because two overloads whose parameters all have a default would be ambiguous.
     *
     * @param min the smallest accepted value, inclusive
     * @param max the greatest accepted value, inclusive
     * @param exclusiveMin the smallest accepted value, excluded
     * @param exclusiveMax the greatest accepted value, excluded
     * @param multipleOf the positive multiple the value must be
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun bigInteger(
        min: BigInteger? = null,
        max: BigInteger? = null,
        exclusiveMin: BigInteger? = null,
        exclusiveMax: BigInteger? = null,
        multipleOf: BigInteger? = null,
        meta: MetaScope.() -> Unit = {}
    ): IntegerSchema {
        val builder = Schemas.integer()
        min?.let { builder.minimum(it) }
        max?.let { builder.maximum(it) }
        exclusiveMin?.let { builder.exclusiveMinimum(it) }
        exclusiveMax?.let { builder.exclusiveMaximum(it) }
        multipleOf?.let { builder.multipleOf(it) }
        return built(builder, meta)
    }

    /**
     * A decimal shape.
     *
     * @param min the smallest accepted value, inclusive
     * @param max the greatest accepted value, inclusive
     * @param exclusiveMin the smallest accepted value, excluded
     * @param exclusiveMax the greatest accepted value, excluded
     * @param multipleOf the positive multiple the value must be
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun number(
        min: BigDecimal? = null,
        max: BigDecimal? = null,
        exclusiveMin: BigDecimal? = null,
        exclusiveMax: BigDecimal? = null,
        multipleOf: BigDecimal? = null,
        meta: MetaScope.() -> Unit = {}
    ): NumberSchema {
        val builder = Schemas.number()
        min?.let { builder.minimum(it) }
        max?.let { builder.maximum(it) }
        exclusiveMin?.let { builder.exclusiveMinimum(it) }
        exclusiveMax?.let { builder.exclusiveMaximum(it) }
        multipleOf?.let { builder.multipleOf(it) }
        return built(builder, meta)
    }

    /**
     * A boolean shape.
     *
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun bool(meta: MetaScope.() -> Unit = {}): BooleanSchema = built(Schemas.bool(), meta)

    /**
     * A null shape: `null` is the only accepted value, and nothing can change that.
     *
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun nul(meta: MetaScope.() -> Unit = {}): NullSchema = built(Schemas.nul(), meta)

    /**
     * An enumeration of scalar values.
     *
     * @param values the accepted values, at least one, no duplicate, no `null`
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun enumOf(vararg values: Any?, meta: MetaScope.() -> Unit = {}): EnumSchema = built(Schemas.enumOf(*values), meta)

    /**
     * An object shape, closed by default: an undeclared key is refused.
     *
     * @param block the properties, the additional properties and the metadata of the shape
     * @return the shape
     */
    public fun obj(block: ObjectScope.() -> Unit): ObjectSchema {
        val scope = ObjectScope()
        scope.block()
        return scope.build()
    }

    /**
     * A list shape.
     *
     * @param items the shape of the items
     * @param minItems the smallest accepted number of items
     * @param maxItems the greatest accepted number of items
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun list(items: Schema, minItems: Int? = null, maxItems: Int? = null, meta: MetaScope.() -> Unit = {}): ArraySchema {
        val builder = Schemas.list(items)
        minItems?.let { builder.minItems(it) }
        maxItems?.let { builder.maxItems(it) }
        return built(builder, meta)
    }

    /**
     * A set shape: a list whose items are unique.
     *
     * @param items the shape of the items
     * @param minItems the smallest accepted number of items
     * @param maxItems the greatest accepted number of items
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun set(items: Schema, minItems: Int? = null, maxItems: Int? = null, meta: MetaScope.() -> Unit = {}): ArraySchema {
        val builder = Schemas.set(items)
        minItems?.let { builder.minItems(it) }
        maxItems?.let { builder.maxItems(it) }
        return built(builder, meta)
    }

    /**
     * A tuple shape: a list of exactly the given shapes, in that order.
     *
     * @param items the shapes of the items, at least one
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun tuple(vararg items: Schema, meta: MetaScope.() -> Unit = {}): TupleSchema = built(Schemas.tuple(*items), meta)

    /**
     * A dictionary shape: an object whose keys are texts and whose values follow one shape.
     *
     * @param values the shape of the values
     * @param minEntries the smallest accepted number of entries
     * @param maxEntries the greatest accepted number of entries
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun map(values: Schema, minEntries: Int? = null, maxEntries: Int? = null, meta: MetaScope.() -> Unit = {}): MapSchema {
        val builder = Schemas.map(values)
        minEntries?.let { builder.minEntries(it) }
        maxEntries?.let { builder.maxEntries(it) }
        return built(builder, meta)
    }

    /**
     * A free shape: any generic value, `null` included.
     *
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun any(meta: MetaScope.() -> Unit = {}): AnySchema = built(Schemas.any(), meta)

    /**
     * A reference to a named definition of the document.
     *
     * @param name the name of the definition
     * @param meta the metadata of the reference: its neighbours in the written schema
     * @return the shape
     */
    public fun ref(name: String, meta: MetaScope.() -> Unit = {}): RefSchema = built(Schemas.ref(name), meta)
}

/**
 * An object shape being written: its properties, its additional properties and its metadata.
 */
@SchemaDsl
public class ObjectScope :
    MetaScope(),
    ShapeFactory {
    private val properties: MutableMap<String, Schema> = LinkedHashMap()
    private val extraNames: MutableList<String> = ArrayList()
    private var additional: Additional = Additional.Closed

    /**
     * Declares a property, in the order of the calls.
     *
     * @param name the name of the property
     * @param schema the shape of its value
     */
    public fun property(name: String, schema: Schema) {
        properties[name] = schema
    }

    /** Closes the object: an undeclared key is refused. It is the default. */
    public fun closed() {
        additional = Additional.Closed
    }

    /** Opens the object: an undeclared key is accepted as it is. */
    public fun open() {
        additional = Additional.Open
    }

    /**
     * Types the undeclared keys with one shape.
     *
     * @param schema the shape of the undeclared keys
     */
    public fun additional(schema: Schema) {
        additional = Additional.Typed(schema)
    }

    /**
     * Admits the given names on a closed object, as `true` schemas.
     *
     * @param names the admitted names
     */
    public fun allowExtra(vararg names: String) {
        extraNames.addAll(names)
    }

    /**
     * Builds the object shape.
     *
     * @return the shape
     */
    internal fun build(): ObjectSchema {
        val builder = Schemas.`object`()
        properties.forEach { (name, schema) -> builder.property(name, schema) }
        when (val kind = additional) {
            Additional.Closed -> builder.closed()
            Additional.Open -> builder.open()
            is Additional.Typed -> builder.additional(kind.schema)
        }
        if (extraNames.isNotEmpty()) builder.allowExtra(*extraNames.toTypedArray())
        applyTo(builder)
        return builder.build()
    }

    /** What an object does with the keys it does not declare. */
    private sealed interface Additional {
        /** An undeclared key is refused. */
        data object Closed : Additional

        /** An undeclared key is accepted as it is. */
        data object Open : Additional

        /** An undeclared key follows one shape. */
        data class Typed(
            val schema: Schema
        ) : Additional
    }
}

/**
 * Builds a shape of the core, then applies the metadata block and the accepted null value to it.
 *
 * @param builder the builder of the shape
 * @param meta the metadata block
 * @return the built shape
 */
internal fun <B : SchemaBuilder<B, S>, S : Schema> built(builder: B, meta: MetaScope.() -> Unit): S {
    val scope = MetaScope()
    scope.meta()
    scope.applyTo(builder)
    return builder.build()
}
