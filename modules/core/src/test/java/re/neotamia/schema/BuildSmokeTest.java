package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Smoke test of the build: the module is compiled and tested with the JDK 21 toolchain.
 *
 * <p>Removed once the model has its own tests.
 */
class BuildSmokeTest {

    @Test
    void compilesWithTheJava21Toolchain() {
        assertEquals(21, Runtime.version().feature());
    }
}
