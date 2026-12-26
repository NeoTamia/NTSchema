package re.neotamia.schema.kotlin

import org.junit.jupiter.api.Test
import re.neotamia.schema.InvalidSchemaException
import re.neotamia.schema.Schemas
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The logic of the DSL: each member hands its shapes to one builder method of the core. */
class DslLogicTest {
    @Test
    fun keepsTheBranchesTheConditionLeavesOut() {
        val then = Schemas.string().build()
        val otherwise = Schemas.integer().build()
        var read: Pair<Any?, Any?>? = null
        val schema =
            any {
                this.then = then
                this.otherwise = otherwise
                condition(nul())
                read = this.then to this.otherwise
            }

        assertEquals(then to otherwise, read, "a condition without branches keeps those already set")
        assertSame(then, schema.logic().then().orElseThrow())
        assertSame(otherwise, schema.logic().otherwise().orElseThrow())
        val empty =
            any {
                assertNull(this.then)
                assertNull(this.otherwise)
            }
        assertEquals(false, empty.logic().condition().isPresent)
    }

    @Test
    fun appendsTheListsAndKeepsTheLastNot() {
        val first = Schemas.string().build()
        val second = Schemas.integer().build()
        val schema =
            obj {
                allOf(first)
                allOf(second)
                anyOf(first, second)
                oneOf(second)
                not(first)
                not(second)
            }

        assertEquals(listOf(first, second), schema.logic().allOf())
        assertEquals(listOf(first, second), schema.logic().anyOf())
        assertEquals(listOf(second), schema.logic().oneOf())
        assertSame(second, schema.logic().not().orElseThrow())
    }

    @Test
    fun refusesWithTheMessageOfTheCore() {
        val failure = assertFailsWith<InvalidSchemaException> { ref("A") { allOf(string()) } }

        assertEquals("allOf", failure.location(), "a reference carries no logic, as the core says")
    }

    private fun any(meta: MetaScope.() -> Unit) = schemaDocument { root(any(meta)) }.root()

    private fun obj(block: ObjectScope.() -> Unit) = schemaDocument { root(obj(block)) }.root()

    private fun ref(name: String, meta: MetaScope.() -> Unit) =
        schemaDocument {
            define(name, string())
            root(ref(name, meta))
        }.root()
}
