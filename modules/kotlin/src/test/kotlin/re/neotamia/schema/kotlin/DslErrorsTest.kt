package re.neotamia.schema.kotlin

import re.neotamia.schema.InvalidSchemaException
import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.Schemas
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/**
 * User Story 5: the errors of the DSL are the errors of the Java API.
 *
 * A scope forwards every call to the builder of the core, so a document the DSL refuses is refused for the
 * same reason, worded the same way, as one the Java API refuses. What the document checks itself keeps the
 * same location; an inconsistency of a shape itself is located without the path the shape holds.
 */
class DslErrorsTest {
    @Test
    fun refusesAPropertyDeclaredTwiceAtTheRootLikeTheJavaApi() {
        val dsl = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                root(
                    obj {
                        property("a", string())
                        property("a", integer())
                    }
                )
            }
        }
        val java = assertFailsWith<InvalidSchemaException> {
            SchemaDocument
                .builder()
                .root(Schemas.`object`().property("a", Schemas.string()).property("a", Schemas.integer()))
                .build()
        }

        assertEquals("properties", dsl.location(), "the location of the duplicate")
        assertEquals(java.message, dsl.message, "the message of the duplicate")
        assertEquals("properties: `a` is declared twice", dsl.message)
    }

    /**
     * `obj {}` builds the object before `define` receives it, so a property declared twice in a definition is
     * located by the keyword of the object alone, where the Java API, handed the builder, prefixes the place of
     * the definition. The reason is the same.
     */
    @Test
    fun locatesAPropertyDeclaredTwiceInADefinitionWithoutItsPath() {
        val dsl = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                define(
                    "S",
                    obj {
                        property("a", string())
                        property("a", integer())
                    }
                )
                root(obj {})
            }
        }
        val java = assertFailsWith<InvalidSchemaException> {
            SchemaDocument
                .builder()
                .define("S", Schemas.`object`().property("a", Schemas.string()).property("a", Schemas.integer()))
                .root(Schemas.`object`())
                .build()
        }

        assertEquals("properties", dsl.location(), "the keyword of the object, without its path")
        assertEquals("properties: `a` is declared twice", dsl.message)
        assertEquals("definitions.S.properties", java.location(), "the path the Java API prefixes")
        assertEquals("definitions.S.properties: `a` is declared twice", java.message, "the same reason")

        val nested = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                root(
                    obj {
                        property(
                            "inner",
                            obj {
                                property("a", string())
                                property("a", integer())
                            }
                        )
                    }
                )
            }
        }
        assertEquals("properties", nested.location(), "a nested object is located the same way")
    }

    @Test
    fun refusesADefinitionDeclaredTwiceLikeTheJavaApi() {
        val dsl = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                define("A", string())
                define("A", integer())
                root(obj {})
            }
        }
        val java = assertFailsWith<InvalidSchemaException> {
            SchemaDocument
                .builder()
                .define("A", Schemas.string())
                .define("A", Schemas.integer())
                .root(Schemas.`object`())
                .build()
        }

        assertEquals("definitions.A", dsl.location(), "the location of the duplicate")
        assertEquals(java.message, dsl.message, "the message of the duplicate")
        assertEquals("definitions.A: this definition is declared twice", dsl.message)
    }

    @Test
    fun refusesADocumentWithoutARoot() {
        val dsl = assertFailsWith<InvalidSchemaException> { schemaDocument {} }

        assertEquals("root", dsl.location())
        assertEquals("root: a document needs a root shape", dsl.message)
    }

    @Test
    fun locatesANestedShapeUnderItsDefinition() {
        // The example of data-model.md: `definitions.<name>.<path>` under a definition, the path alone at the
        // root.
        val missingReference = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                define("Server", obj { property("port", ref("Missing")) })
                root(obj {})
            }
        }
        assertEquals("definitions.Server.properties.port", missingReference.location())

        val badDefault = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                define("Server", obj { property("port", integer { default = "x" }) })
                root(obj {})
            }
        }
        assertEquals("definitions.Server.properties.port", badDefault.location())

        val items = assertFailsWith<InvalidSchemaException> {
            schemaDocument { root(obj { property("servers", list(ref("Missing"))) }) }
        }
        assertEquals("properties.servers.items", items.location())
    }

    /**
     * The limitation the kotlin-dsl contract documents: a shape is built by the factory that returns it, so an
     * inconsistency of the shape itself is raised where the shape is completed — its own keywords, without the
     * path it holds in the document. The Java API prefixes that location because it receives the builder of
     * the shape, not the built shape.
     */
    @Test
    fun reportsTheKeywordOfAShapeCompletedBeforeItsPlaceIsKnown() {
        val dsl = assertFailsWith<InvalidSchemaException> {
            schemaDocument {
                define("S", obj { property("p", string(minLength = 5, maxLength = 1)) })
                root(obj {})
            }
        }
        val java = assertFailsWith<InvalidSchemaException> {
            SchemaDocument
                .builder()
                .define("S", Schemas.`object`().property("p", Schemas.string().minLength(5).maxLength(1)))
                .root(Schemas.`object`())
                .build()
        }

        assertEquals("minLength", dsl.location(), "the keyword of the shape, without its path")
        assertEquals("definitions.S.properties.p.minLength", java.location(), "the path the Java API prefixes")
    }
}
