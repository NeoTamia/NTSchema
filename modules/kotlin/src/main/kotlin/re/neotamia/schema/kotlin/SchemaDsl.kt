package re.neotamia.schema.kotlin

import re.neotamia.schema.Schema
import re.neotamia.schema.SchemaDocument

/**
 * Marker of the receiver scopes of the Kotlin DSL.
 *
 * A scope annotated with this marker cannot see the members of an outer scope of the same DSL: an inner
 * block therefore never writes a property of the block that contains it by mistake.
 */
@DslMarker
public annotation class SchemaDsl

/**
 * The scope of a document: its identifier, its named definitions and its root.
 *
 * Every call is handed to the builder of the core as it happens, so the core stays the one that decides: two
 * definitions of the same name are refused at `build()`, with the location and the message of the Java API
 * (constitution II).
 */
@SchemaDsl
public class DocumentScope internal constructor() : ShapeFactory {
    private val builder: SchemaDocument.Builder = SchemaDocument.builder()

    /**
     * The identifier of the document, written as `$id` when it is set.
     *
     * It is handed to the builder of the core as soon as a value is assigned. The core offers no way to drop an
     * identifier: assigning `null` leaves the document without one only if none was assigned before.
     */
    public var id: String? = null
        set(value) {
            field = value
            if (value != null) builder.id(value)
        }

    /**
     * Sets the root shape of the document.
     *
     * @param schema the root, once built
     */
    public fun root(schema: Schema) {
        builder.root(schema)
    }

    /**
     * Declares a named definition, in the order of the calls.
     *
     * @param name the name of the definition, `[A-Za-z0-9._-]+` and never declared twice
     * @param schema the shape of the definition
     */
    public fun define(name: String, schema: Schema) {
        builder.define(name, schema)
    }

    /**
     * Builds the document.
     *
     * @return the document
     */
    internal fun build(): SchemaDocument = builder.build()
}

/**
 * Builds a document: its identifier, its named definitions and its root.
 *
 * ```kotlin
 * val doc = schemaDocument {
 *     define("Server", obj { property("host", string(minLength = 1)) })
 *     root(obj { property("server", ref("Server")) })
 * }
 * ```
 *
 * @param block the document scope
 * @return the document, checked like the one of the Java API
 */
public fun schemaDocument(block: DocumentScope.() -> Unit): SchemaDocument {
    val scope = DocumentScope()
    scope.block()
    return scope.build()
}

/**
 * Builds a single shape, the one the block returns.
 *
 * ```kotlin
 * val text = schema { string(minLength = 1) }
 * ```
 *
 * @param block the factories of the shapes
 * @return the built shape
 */
public fun schema(block: ShapeFactory.() -> Schema): Schema = ShapeFactories.block()

/** The factories of a single shape, without a document around them. */
private object ShapeFactories : ShapeFactory
