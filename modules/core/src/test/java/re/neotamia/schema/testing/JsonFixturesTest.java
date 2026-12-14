package re.neotamia.schema.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The reader of the JSON fixtures produces the generic value of the data model: integers, decimals, and the
 * order of the file.
 */
class JsonFixturesTest {

    @Test
    void readsTheGenericValueOfTheDataModel() {
        final Map<String, Object> value = JsonFixtures.read("fixtures/generic-values.json");

        assertInstanceOf(Integer.class, value.get("a"), "a whole number that fits an int");
        assertInstanceOf(Double.class, value.get("b"), "a decimal, like the reader of night-config");
        final List<?> list = assertInstanceOf(List.class, value.get("c"));
        assertEquals(Boolean.TRUE, list.get(0));
        assertNull(list.get(1));
        assertInstanceOf(BigInteger.class, value.get("d"), "a whole number beyond 64 bits");
        assertEquals(
                List.of("a", "b", "c", "d"),
                new ArrayList<>(value.keySet()),
                "the iteration order of the file is preserved");
    }

    @Test
    void readsTheTextOfAResourceAsIs() {
        final String text = JsonFixtures.readText("fixtures/generic-values.json");

        assertTrue(text.startsWith("{"), "the text of the file, not a tree");
        assertTrue(text.contains("9223372036854775808"), "the digits are not rounded");
    }
}
