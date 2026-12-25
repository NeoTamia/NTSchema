package re.neotamia.schema.kotlin

import re.neotamia.schema.AnySchema
import re.neotamia.schema.ArraySchema
import re.neotamia.schema.BooleanSchema
import re.neotamia.schema.ConstSchema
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
 * The metadata, the accepted null value and the logic of a shape, written in the trailing block of every factory.
 *
 * Assigning [default], `null` included, declares a default value, and [noDefault] withdraws it; leaving the
 * properties untouched declares nothing. The scope only records what the block wrote: it applies it to the builder of the core
 * afterwards, so the DSL never adds a rule of its own (constitution II).
 *
 * The scope is also a [ShapeFactory], so the shapes of the logic are built in the block itself, as in
 * `any { oneOf(ref("Sound"), ref("Message")) }`: under [SchemaDsl], the factories of an enclosing scope cannot be
 * called implicitly. A factory result that is not handed to a member of the scope is discarded.
 */
@SchemaDsl
public open class MetaScope internal constructor() : ShapeFactory {
    /** The `title` of the shape. */
    public var title: String? = null

    /** The `description` of the shape. */
    public var description: String? = null

    /** The `markdownDescription`; it also becomes the `description` when that one is absent. */
    public var markdownDescription: String? = null

    /**
     * The `default` value of the shape.
     *
     * Assigning it, `null` included, marks the presence of a default; [noDefault] withdraws it, since `null`
     * cannot. A `null` default is only accepted by a shape that accepts `null`: the document refuses any other
     * one, because a default must conform to its shape (data-model.md, rule 3 of `SchemaDocument`).
     */
    public var default: Any?
        get() = defaultValue
        set(value) {
            defaultValue = value
            hasDefault = true
        }

    /** The `examples` of the shape, in order. */
    public var examples: List<Any?> = emptyList()

    /** The deprecation message; the empty string stands for the default message, `Deprecated.`. */
    public var deprecated: String? = null

    /** Whether the shape accepts `null`. */
    public var nullable: Boolean = false

    private var defaultValue: Any? = null

    private var hasDefault: Boolean = false

    /**
     * Withdraws the default declared by an earlier assignment of [default], so the shape declares none.
     *
     * Assigning `null` declares a `null` default, it does not withdraw one; after this call [default] reads
     * `null` again and the shape has no default, as if [default] had never been assigned.
     */
    public fun noDefault() {
        defaultValue = null
        hasDefault = false
    }

    private val extensions: MutableMap<String, Any?> = LinkedHashMap()

    private val allOfShapes: MutableList<Schema> = ArrayList()

    private val anyOfShapes: MutableList<Schema> = ArrayList()

    private val oneOfShapes: MutableList<Schema> = ArrayList()

    private var notShape: Schema? = null

    private var conditionShape: Schema? = null

    /**
     * The `then` of the shape: it applies when the value matches the [condition]. Without a condition it is
     * kept and written, with no effect on the verdict.
     */
    public var then: Schema? = null

    /**
     * The `else` of the shape: it applies when the value does not match the [condition]. Without a condition it
     * is kept and written, with no effect on the verdict.
     */
    public var otherwise: Schema? = null

    /**
     * Adds shapes the value must all match, written `allOf`; each call appends.
     *
     * @param shapes the shapes
     */
    public fun allOf(vararg shapes: Schema) {
        allOfShapes += shapes
    }

    /**
     * Adds alternatives of which the value must match at least one, written `anyOf`; each call appends.
     *
     * @param shapes the alternatives
     */
    public fun anyOf(vararg shapes: Schema) {
        anyOfShapes += shapes
    }

    /**
     * Adds alternatives of which the value must match exactly one, written `oneOf`; each call appends.
     *
     * @param shapes the alternatives
     */
    public fun oneOf(vararg shapes: Schema) {
        oneOfShapes += shapes
    }

    /**
     * Sets the shape the value must not match, written `not`; the last call wins.
     *
     * @param shape the forbidden shape
     */
    public fun not(shape: Schema) {
        notShape = shape
    }

    /**
     * Sets the condition `if`, and the branches given with it: `then` applies when the value matches the
     * condition, `else` when it does not. A branch left out keeps the value of [then] or [otherwise]; a
     * condition alone is kept and written, with no effect on the verdict. The last call wins.
     *
     * @param test the shape of the condition, written `if`
     * @param then the shape that applies when the value matches the condition
     * @param otherwise the shape that applies when it does not, written `else`
     */
    public fun condition(test: Schema, then: Schema? = null, otherwise: Schema? = null) {
        conditionShape = test
        then?.let { this.then = it }
        otherwise?.let { this.otherwise = it }
    }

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
        if (allOfShapes.isNotEmpty()) builder.allOf(*allOfShapes.toTypedArray())
        if (anyOfShapes.isNotEmpty()) builder.anyOf(*anyOfShapes.toTypedArray())
        if (oneOfShapes.isNotEmpty()) builder.oneOf(*oneOfShapes.toTypedArray())
        notShape?.let { builder.not(it) }
        conditionShape?.let { builder.`when`(it) }
        then?.let { builder.then(it) }
        otherwise?.let { builder.otherwise(it) }
    }
}

/**
 * The factories of the shapes, available in every block of the DSL.
 *
 * The named parameters are the constraints and the trailing block is the metadata; each factory calls
 * exactly one builder of the core and returns the built shape, so a shape composes in place:
 * `property("servers", list(ref("Server")))`.
 *
 * A factory only returns the shape: it does not register it anywhere. A shape is part of the document only once
 * it is handed to [ObjectScope.property], [DocumentScope.root], [DocumentScope.define] or another factory; a
 * result left unused is silently discarded, so `obj { string(minLength = 1) }` builds an object without any
 * property, and nothing reports it.
 *
 * It carries [SchemaDsl] like the scopes it is mixed into: a block received as a [ShapeFactory] does not see
 * the members of an outer scope, so `schema { id = "leaked" }` inside a document does not compile. It is not
 * sealed: the contract publishes it as an interface, and an integrator may implement it.
 *
 * A factory returns the built shape, so the shape is built there, before its place in the document is known:
 * an inconsistency of the shape itself (an inverted bound, a pattern ECMAScript refuses, a property declared
 * twice) is located by its own keywords (`minLength`, `properties`), not by its path
 * (`definitions.Server.properties.port.minLength`). Everything the document checks itself works on the built
 * shapes and keeps the location of the contract, for example `definitions.Server.properties.port` or
 * `properties.servers.items`; the Java API prefixes the first kind because it receives the builder of the
 * shape rather than the built shape. See the "Error locations" section of the kotlin-dsl contract.
 */
@SchemaDsl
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
     * A distinct name, because two overloads whose parameters all have a default would be ambiguous.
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
     * A bound is any [Number] the core keeps exactly: a [BigDecimal] as it is, a [BigInteger], a [Long], an
     * [Int], a [Short] or a [Byte] as its exact decimal, so `number(min = 0, max = BigDecimal("1.5"))` mixes
     * them. A [Double] or a [Float] goes to the `double` setter of the core, which refuses `NaN` and the
     * infinities at `build()` and writes a finite one as its shortest decimal, `0.5` for `0.5`; a [Float] is
     * widened to its `double` value first, so `0.3f` becomes `0.30000001192092896`. Any other [Number] is
     * refused with an [IllegalArgumentException].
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
        min: Number? = null,
        max: Number? = null,
        exclusiveMin: Number? = null,
        exclusiveMax: Number? = null,
        multipleOf: Number? = null,
        meta: MetaScope.() -> Unit = {}
    ): NumberSchema {
        val builder = Schemas.number()
        min?.let { bound("min", it, builder::minimum, builder::minimum) }
        max?.let { bound("max", it, builder::maximum, builder::maximum) }
        exclusiveMin?.let { bound("exclusiveMin", it, builder::exclusiveMinimum, builder::exclusiveMinimum) }
        exclusiveMax?.let { bound("exclusiveMax", it, builder::exclusiveMaximum, builder::exclusiveMaximum) }
        multipleOf?.let { bound("multipleOf", it, builder::multipleOf, builder::multipleOf) }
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
     * Each argument is one value: an array handed as is would be a single, non-scalar value, so spread it with
     * `enumOf(*array)`. A collection, an iterable or a sequence is taken by the overloads below as the list of
     * the values.
     *
     * @param values the accepted values, at least one, no duplicate, no `null`
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun enumOf(vararg values: Any?, meta: MetaScope.() -> Unit = {}): EnumSchema = built(Schemas.enumOf(*values), meta)

    /**
     * An enumeration of scalar values, given as an iterable, a collection included.
     *
     * The iterable is the list of the values, not one value: Kotlin picks this overload over the `vararg`
     * one, so `enumOf(listOf("easy", "hard"))` declares two values. An array is not an iterable: spread it with
     * `enumOf(*array)`.
     *
     * @param values the accepted values, in iteration order, at least one, no duplicate, no `null`
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun enumOf(values: Iterable<*>, meta: MetaScope.() -> Unit = {}): EnumSchema = built(Schemas.enumOf(values.toList()), meta)

    /**
     * An enumeration of scalar values, given as a sequence.
     *
     * The sequence is the list of the values, not one value, like an [Iterable]; it is iterated once, here.
     *
     * @param values the accepted values, in iteration order, at least one, no duplicate, no `null`
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun enumOf(values: Sequence<*>, meta: MetaScope.() -> Unit = {}): EnumSchema = enumOf(values.toList(), meta)

    /**
     * An object shape, closed by default: an undeclared key is refused.
     *
     * A factory called in the block only returns its shape: hand it to [ObjectScope.property] to declare it,
     * since a result left unused is silently discarded (`obj { string() }` is an object without property).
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
     * A constant, written `const`: one JSON value, containers included, matched under the JSON equality (`1`
     * equals `1.0`).
     *
     * @param value the value, a value of the generic model; `null` is refused by the core, [nul] says it
     * @param meta the metadata of the shape
     * @return the shape
     */
    public fun constant(value: Any, meta: MetaScope.() -> Unit = {}): ConstSchema = built(Schemas.constant(value), meta)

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
 * An object shape being written: its properties, its additional properties, its required keys, its dependencies,
 * its bounds and its metadata.
 *
 * Only the members of the scope change the object: the factories the scope inherits from
 * [ShapeFactory] return a shape without declaring it, so a factory result that is not handed to [property] or
 * [additional] is silently discarded.
 *
 * Every call is handed to the builder of the core as it happens, and the properties [minProperties] and
 * [maxProperties], like the metadata, when the object is built, so the core stays the one that decides: two
 * properties of the same name are refused at `build()`, for the reason the Java API gives (constitution II).
 * The object is built by [ShapeFactory.obj], before its place in the document is known, so the duplicate is
 * located by the keyword of the object alone, `properties`, like any other inconsistency of a shape itself:
 * the Java API reports `definitions.S.properties` for the builder of an object handed to a definition, and
 * the same `properties` at the root. See the "Error locations" section of the kotlin-dsl contract.
 */
@SchemaDsl
public class ObjectScope internal constructor() :
    MetaScope(),
    ShapeFactory {
        private val builder: ObjectSchema.Builder = Schemas.`object`()

        /**
         * Declares a property, in the order of the calls.
         *
         * @param name the name of the property, never declared twice
         * @param schema the shape of its value
         */
        public fun property(name: String, schema: Schema) {
            builder.property(name, schema)
        }

        /** Closes the object: an undeclared key is refused. It is the default. */
        public fun closed() {
            builder.closed()
        }

        /** Opens the object: an undeclared key is accepted as it is. */
        public fun open() {
            builder.open()
        }

        /**
         * Types the undeclared keys with one shape.
         *
         * @param schema the shape of the undeclared keys
         */
        public fun additional(schema: Schema) {
            builder.additional(schema)
        }

        /**
         * Admits the given names on a closed object, as `true` schemas.
         *
         * @param names the admitted names
         */
        public fun allowExtra(vararg names: String) {
            builder.allowExtra(*names)
        }

        /**
         * Requires keys: the absence of each one is a `missing-key` anomaly at the path of the object. Each call
         * appends, in order; the core refuses a key required twice, and a key a closed object forbids.
         *
         * @param names the required keys
         */
        public fun required(vararg names: String) {
            builder.required(*names)
        }

        /**
         * Declares a property and requires its key, as [property] then [required].
         *
         * @param name the name of the property, never declared twice
         * @param schema the shape of its value
         */
        public fun requiredProperty(name: String, schema: Schema) {
            builder.requiredProperty(name, schema)
        }

        /**
         * Requires keys when a key is present, written `dependentRequired` in 2020-12 and inside `dependencies` in
         * draft-07. Each call appends to the keys of its key.
         *
         * @param key the key whose presence requires the others
         * @param required the required keys
         */
        public fun dependentRequired(key: String, vararg required: String) {
            builder.dependentRequired(key, *required)
        }

        /**
         * Requires a shape of the whole object when a key is present, written `dependentSchemas` in 2020-12 and
         * inside `dependencies` in draft-07. A key may also require keys through [dependentRequired].
         *
         * @param key the key whose presence requires the shape
         * @param schema the shape the object must then match too
         */
        public fun dependentSchema(key: String, schema: Schema) {
            builder.dependentSchema(key, schema)
        }

        /** The smallest accepted number of entries, `minProperties`; `null` sets none. */
        public var minProperties: Int? = null

        /** The greatest accepted number of entries, `maxProperties`; `null` sets none. */
        public var maxProperties: Int? = null

        /**
         * Applies the bounds, the metadata and the accepted null value, then builds the object shape.
         *
         * @return the shape
         */
        internal fun build(): ObjectSchema {
            minProperties?.let { builder.minProperties(it) }
            maxProperties?.let { builder.maxProperties(it) }
            applyTo(builder)
            return builder.build()
        }
    }

/**
 * Hands a bound of a decimal shape to the setter of the core that keeps it as given.
 *
 * @param parameter the name of the parameter of [ShapeFactory.number], for the message of a refused type
 * @param value the bound
 * @param exact the setter taking an exact decimal
 * @param binary the setter taking a `double`, which refuses `NaN` and the infinities
 */
internal fun bound(parameter: String, value: Number, exact: (BigDecimal) -> Unit, binary: (Double) -> Unit) {
    when (value) {
        is BigDecimal -> exact(value)
        is BigInteger -> exact(BigDecimal(value))
        is Long, is Int, is Short, is Byte -> exact(BigDecimal.valueOf(value.toLong()))
        is Double, is Float -> binary(value.toDouble())
        else -> throw IllegalArgumentException(
            "$parameter: a ${value.javaClass.name} is not a supported number; " +
                "pass a BigDecimal, a BigInteger, a Long, an Int, a Short, a Byte, a Double or a Float"
        )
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
