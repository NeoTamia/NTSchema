package re.neotamia.schema.kotlin

/**
 * Marker of the receiver scopes of the Kotlin DSL.
 *
 * A scope annotated with this marker cannot see the members of an outer scope of the same DSL: an inner
 * block therefore never writes a property of the block that contains it by mistake.
 */
@DslMarker
public annotation class SchemaDsl
