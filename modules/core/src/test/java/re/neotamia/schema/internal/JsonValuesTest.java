package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.InvalidSchemaException;

/**
 * The generic JSON value: the classification of a number, the exact conversion to a decimal, the defensive
 * copy of the model and the JSON equality (data-model.md "Generic JSON value"; research.md R6).
 */
class JsonValuesTest {

    @Test
    void classifiesWhatTheModelAccepts() {
        assertTrue(JsonValues.isIntegerNumber((byte) 1), "a Byte is an integer");
        assertTrue(JsonValues.isIntegerNumber((short) 1), "a Short is an integer");
        assertTrue(JsonValues.isIntegerNumber(1), "an Integer is an integer");
        assertTrue(JsonValues.isIntegerNumber(1L), "a Long is an integer");
        assertTrue(JsonValues.isIntegerNumber(BigInteger.ONE), "a BigInteger is an integer");

        assertTrue(JsonValues.isDecimalNumber(1.5f), "a Float is a decimal");
        assertTrue(JsonValues.isDecimalNumber(1.5d), "a Double is a decimal");
        assertTrue(JsonValues.isDecimalNumber(new BigDecimal("1.5")), "a BigDecimal is a decimal");
    }

    @Test
    void refusesWhatTheModelDoesNotContain() {
        assertFalse(JsonValues.isInModel(new AtomicInteger(1)), "a Number outside the model");
        assertFalse(JsonValues.isInModel(Double.NaN), "NaN is classified before any conversion");
        assertFalse(JsonValues.isInModel(Double.POSITIVE_INFINITY), "an infinity too");
        assertFalse(JsonValues.isInModel(Float.NEGATIVE_INFINITY), "a Float too");
        assertFalse(JsonValues.isInModel(new Object()), "an arbitrary object");
        assertTrue(JsonValues.isInModel(null), "null is a generic value");
        assertTrue(JsonValues.isInModel(List.of(1, "a", true)), "a list of generic values");
    }

    @Test
    void convertsToAnExactDecimal() {
        assertEquals(new BigDecimal("0.3"), JsonValues.toBigDecimal(0.3f), "0.3f is 0.3, not 0.30000001192092896");
        assertEquals(
                0,
                JsonValues.toBigDecimal(0.3f).remainder(new BigDecimal("0.1")).signum(),
                "0.3f is a multiple of 0.1");
        assertEquals(new BigDecimal("0.1"), JsonValues.toBigDecimal(0.1d), "the shortest representation of a Double");
        assertEquals(
                new BigDecimal("1.50"),
                JsonValues.toBigDecimal(new BigDecimal("1.50")),
                "a BigDecimal is kept exactly, its scale included");
        assertEquals(new BigDecimal("3"), JsonValues.toBigDecimal(3), "an integer");
    }

    @Test
    void neverConvertsANonFinite() {
        assertThrows(IllegalArgumentException.class, () -> JsonValues.toBigDecimal(Double.NaN), "NaN");
        assertThrows(
                IllegalArgumentException.class, () -> JsonValues.toBigDecimal(Double.POSITIVE_INFINITY), "an infinity");
    }

    @Test
    void copiesTheValueOfTheModelDeeplyAndImmutably() {
        final Map<String, Object> source = new LinkedHashMap<>();
        final List<Object> items = new ArrayList<>(List.of(1, "two"));
        source.put("b", items);
        source.put("a", new LinkedHashMap<>(Map.of("k", 2.5d)));

        @SuppressWarnings("unchecked")
        final Map<String, Object> copy = (Map<String, Object>) JsonValues.copy(source, "default");

        assertEquals(List.of("b", "a"), new ArrayList<>(copy.keySet()), "the iteration order is preserved");
        assertThrows(UnsupportedOperationException.class, () -> copy.put("c", 1), "the Map is unmodifiable");
        assertThrows(
                UnsupportedOperationException.class,
                () -> ((List<?>) copy.get("b")).clear(),
                "the List is unmodifiable");
        assertThrows(
                UnsupportedOperationException.class,
                () -> ((Map<?, ?>) copy.get("a")).clear(),
                "the nested Map is unmodifiable");
        assertEquals(List.of(1, "two"), copy.get("b"), "the copy holds the same values");
    }

    @Test
    void refusesWhatCannotBeAValueOfTheModel() {
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(new Object(), "default"), "an object");
        assertThrows(
                IllegalArgumentException.class,
                () -> JsonValues.copy(new LinkedHashMap<>(Map.of(1, "a")), "default"),
                "a non-text key");
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(Double.NaN, "default"), "NaN");
        assertThrows(
                IllegalArgumentException.class,
                () -> JsonValues.copy(new AtomicInteger(1), "default"),
                "another Number");

        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(cyclic, "default"), "a cycle");
    }

    @Test
    void refusesANullKeyWithTheModelExceptionNotANullPointerException() {
        final Map<Object, Object> value = new LinkedHashMap<>();
        value.put(null, "a");
        value.put("b", 1);

        final InvalidSchemaException failure =
                assertThrows(InvalidSchemaException.class, () -> JsonValues.copy(value, "default"));

        assertEquals("default", failure.location(), "the location is kept, the key has none to give");
        assertTrue(failure.getMessage().contains("found null"), "the message names the key: " + failure.getMessage());
    }

    @Test
    void comparesNumbersByMathematicalValue() {
        assertTrue(JsonValues.equalsJson(1, 1.0d), "1 and 1.0");
        assertTrue(JsonValues.equalsJson(1, new BigDecimal("1.00")), "1 and 1.00");
        assertTrue(JsonValues.equalsJson(0.3f, new BigDecimal("0.3")), "0.3f and 0.3");
    }

    @Test
    void comparesTextsExactlyAndCollectionsByTheirContent() {
        assertFalse(JsonValues.equalsJson("a", "A"), "the case is significant");

        final Map<String, Object> first = new LinkedHashMap<>();
        first.put("a", 1);
        first.put("b", 2);
        final Map<String, Object> second = new LinkedHashMap<>();
        second.put("b", 2);
        second.put("a", 1);
        assertTrue(JsonValues.equalsJson(first, second), "an object is compared by keys and values");

        assertTrue(JsonValues.equalsJson(List.of(1, 2), List.of(1, 2)), "a list by order and values");
        assertFalse(JsonValues.equalsJson(List.of(1, 2), List.of(2, 1)), "the order of a list is significant");
    }

    @Test
    void comparesDeeplyNestedValuesWithoutStackOverflow() {
        final Object first = nestedList(100_000);
        final Object second = nestedList(100_000);

        assertTrue(JsonValues.equalsJson(first, second), "100,000 levels of lists compare iteratively");
        assertFalse(JsonValues.equalsJson(first, nestedList(99_999)), "a different depth is a difference");
    }

    private static Object nestedList(int depth) {
        Object value = "leaf";
        for (int level = 0; level < depth; level++) {
            final List<Object> list = new ArrayList<>();
            list.add(value);
            value = list;
        }
        return value;
    }
}
