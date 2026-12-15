package re.neotamia.schema.kotlin

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Smoke test of the module: the Kotlin sources are compiled and the DSL marker is a real annotation.
 *
 * Removed once the DSL has its own tests.
 */
class ModuleSmokeTest {
    @Test
    fun dslMarkerIsAnAnnotation() {
        assertTrue(SchemaDsl::class.java.isAnnotation)
    }
}
