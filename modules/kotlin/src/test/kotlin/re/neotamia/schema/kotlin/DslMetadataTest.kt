package re.neotamia.schema.kotlin

import re.neotamia.schema.ObjectSchema
import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.Schemas
import re.neotamia.schema.StringSchema
import re.neotamia.schema.validate.Category
import re.neotamia.schema.validate.Severity
import re.neotamia.schema.validate.Validator
import re.neotamia.schema.write.SchemaWriter
import java.util.Optional
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * User Story 5: the metadata, the accepted null value, the additional properties of an object and the
 * helpers of writing and validation of the DSL.
 *
 * Each case checks the shape the DSL built against the shape of the Java API: the DSL adds no behaviour,
 * it only calls the builders of the core.
 */
class DslMetadataTest {
    @Test
    fun marksThePresenceOfADefaultOnlyWhenItIsAssigned() {
        val explicit = schema { string { default = null } }
        assertTrue(explicit.metadata().hasDefault(), "assigning `null` marks a default")
        assertEquals(null, explicit.metadata().defaultValue())

        val absent = schema { string() }
        assertFalse(absent.metadata().hasDefault(), "without an assignment there is no default")
    }

    @Test
    fun readsTheDeprecationMessage() {
        val message = schema { string { deprecated = "Use x." } }
        assertEquals(Optional.of("Use x."), message.metadata().deprecationMessage())

        val default = schema { string { deprecated = "" } }
        assertTrue(default.metadata().deprecated(), "an empty message marks the deprecation")
        assertEquals(Optional.of("Deprecated."), default.metadata().deprecationMessage())

        assertFalse(schema { string() }.metadata().deprecated(), "no message, no deprecation")
    }

    @Test
    fun acceptsNullWhenNullableIsSet() {
        assertTrue(schema { string { nullable = true } }.nullable())
        assertFalse(schema { string() }.nullable())
        assertFalse(schema { integer { nullable = false } }.nullable())
    }

    /**
     * The scopes, [ShapeFactory] included, carry the `@SchemaDsl` marker, so a block never writes a property
     * of the block that contains it. The shadowing is a compilation rule and cannot be asserted here:
     * `obj { property("a", schema { nullable = true; string() }) }` does not compile, the compiler answering
     * that `var nullable` cannot be called with an implicit receiver. What is asserted is the way the metadata
     * of an inner shape is written — the trailing block of its factory — and that it stays on that shape.
     */
    @Test
    fun writesTheMetadataOfAnInnerShapeOnThatShapeOnly() {
        val outer = assertIs<ObjectSchema>(schema { obj { property("a", string { nullable = true }) } })

        assertFalse(outer.nullable(), "the object keeps its own accepted null value")
        assertTrue(assertIs<StringSchema>(outer.properties()["a"]).nullable(), "the property accepts null")
    }

    @Test
    fun copiesTheExtensionsInAdditionOrder() {
        val extensions = schema {
            string {
                extension("x-vendor", 1)
                extension("x-other", "two")
            }
        }.metadata().extensions()

        assertEquals(listOf("x-vendor", "x-other"), extensions.keys.toList(), "in addition order")
        assertEquals(1, extensions["x-vendor"])
        assertEquals("two", extensions["x-other"])
    }

    @Test
    fun buildsTheAdditionalPropertiesOfAnObject() {
        val closed = assertIs<ObjectSchema>(schema { obj { property("a", string()) } })
        assertIs<ObjectSchema.Additional.Closed>(closed.additional(), "closed by default")

        val open = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    open()
                }
            }
        )
        assertIs<ObjectSchema.Additional.Open>(open.additional())

        val typed = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    additional(integer())
                }
            }
        )
        val additional = assertIs<ObjectSchema.Additional.Typed>(typed.additional())
        assertEquals(Schemas.integer().build(), additional.schema())

        val withExtras = assertIs<ObjectSchema>(
            schema {
                obj {
                    property("a", string())
                    allowExtra("b", "c")
                }
            }
        )
        assertEquals(listOf("b", "c"), withExtras.extraNames().toList())
        assertIs<ObjectSchema.Additional.Closed>(withExtras.additional(), "extra names keep it closed")
    }

    @Test
    fun validatesWithTheOptionsOfTheDsl() {
        val document = schemaDocument {
            root(obj { property("a", string()) })
        }
        val options = validationOptions { severity(Category.UNKNOWN_KEY, Severity.WARNING) }

        assertEquals(
            Validator.of(document, options).validate(mapOf("b" to 1)).format(),
            document.validate(mapOf("b" to 1), options).format()
        )
        assertTrue(
            document.validate(mapOf("b" to 1), options).isSuccess,
            "an unknown key downgraded to a warning is a success"
        )
    }

    @Test
    fun writesTheTreeOfTheJavaApi() {
        val document = schemaDocument {
            define("Server", obj { property("host", string()) })
            root(obj { property("servers", list(ref("Server"))) })
        }

        assertEquals(SchemaWriter.draft07().toTree(document), document.toTree())
    }

    @Test
    fun buildsASingleShape() {
        assertEquals(Schemas.string().minLength(1).build(), schema { string(minLength = 1) })
        assertEquals(Schemas.list(Schemas.string()).build(), schema { list(string()) })
    }

    @Test
    fun writesTheIdentifierOfTheDocument() {
        val withId = schemaDocument {
            id = "https://example.com/x.json"
            root(obj {})
        }
        assertEquals("https://example.com/x.json", withId.id().orElse(null))
        assertTrue(withId.toJson().contains("\"${'$'}id\": \"https://example.com/x.json\""), withId.toJson())

        val withoutId = schemaDocument { root(obj {}) }
        assertEquals(Optional.empty<String>(), withoutId.id())
        assertFalse(withoutId.toJson().contains("\"${'$'}id\""), "no `\$id` without an identifier")
    }

    @Test
    fun buildsADocumentWithoutDefinitions() {
        val document: SchemaDocument = schemaDocument { root(obj { property("a", string()) }) }

        assertTrue(document.definitions().isEmpty())
        assertEquals(SchemaDocument.of(Schemas.`object`().property("a", Schemas.string()).build()), document)
    }
}
