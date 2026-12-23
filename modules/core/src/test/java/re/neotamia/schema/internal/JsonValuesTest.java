package re.neotamia.schema.internal;

import org.junit.jupiter.api.Test;
import re.neotamia.schema.InvalidSchemaException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The generic JSON value: the classification of a number, the exact conversion to a decimal, the defensive copy of the model and the JSON equality
 * (data-model.md "Generic JSON value"; research.md R6).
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
    void tellsWhetherAValueIsAScalar() {
        assertTrue(JsonValues.isScalar("a"), "a text is a scalar");
        assertTrue(JsonValues.isScalar(true), "a boolean is a scalar");
        assertTrue(JsonValues.isScalar(1), "an integer is a scalar");
        assertTrue(JsonValues.isScalar(1.5f), "a finite decimal is a scalar");

        assertFalse(JsonValues.isScalar(null), "null is not a scalar: the shapes decide");
        assertFalse(JsonValues.isScalar(Double.NaN), "a NaN is outside the model");
        assertFalse(JsonValues.isScalar(List.of()), "a list is not a scalar");
        assertFalse(JsonValues.isScalar(Map.of()), "an object is not a scalar");
        assertFalse(JsonValues.isScalar(new AtomicInteger(1)), "a Number outside the model");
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
        assertTrue(JsonValues.isInModel(1.5d), "a decimal is a generic value");
        assertTrue(JsonValues.isInModel(Map.of("a", List.of(1))), "an object of generic values");

        final Map<Object, Object> nonTextKey = new LinkedHashMap<>();
        nonTextKey.put(1, "a");
        assertFalse(JsonValues.isInModel(nonTextKey), "a key that is not a text");

        final Map<Object, Object> cyclicMap = new LinkedHashMap<>();
        cyclicMap.put("self", cyclicMap);
        assertFalse(JsonValues.isInModel(cyclicMap), "an object that contains itself");

        final List<Object> cyclicList = new ArrayList<>();
        cyclicList.add(cyclicList);
        assertFalse(JsonValues.isInModel(cyclicList), "a list that contains itself");
    }

    @Test
    void convertsToAnExactDecimal() {
        assertEquals(new BigDecimal("0.3"), JsonValues.toBigDecimal(0.3f), "0.3f is 0.3, not 0.30000001192092896");
        assertEquals(0, JsonValues.toBigDecimal(0.3f).remainder(new BigDecimal("0.1")).signum(), "0.3f is a multiple of 0.1");
        assertEquals(new BigDecimal("0.1"), JsonValues.toBigDecimal(0.1d), "the shortest representation of a Double");
        assertEquals(new BigDecimal("1.50"), JsonValues.toBigDecimal(new BigDecimal("1.50")), "a BigDecimal is kept exactly, its scale included");
        assertEquals(new BigDecimal("3"), JsonValues.toBigDecimal(3), "an integer");
        assertEquals(new BigDecimal("3"), JsonValues.toBigDecimal(3L), "a Long");
        assertEquals(new BigDecimal("3"), JsonValues.toBigDecimal((short) 3), "a Short");
        assertEquals(new BigDecimal("3"), JsonValues.toBigDecimal((byte) 3), "a Byte");
        assertEquals(new BigDecimal("3"), JsonValues.toBigDecimal(BigInteger.valueOf(3)), "a BigInteger");
    }

    @Test
    void neverConvertsANonFinite() {
        assertThrows(IllegalArgumentException.class, () -> JsonValues.toBigDecimal(Double.NaN), "NaN");
        assertThrows(IllegalArgumentException.class, () -> JsonValues.toBigDecimal(Double.POSITIVE_INFINITY), "an infinity");
        assertThrows(IllegalArgumentException.class, () -> JsonValues.toBigDecimal(new AtomicInteger(1)), "a Number outside the model");
    }

    @Test
    void copiesTheValueOfTheModelDeeplyAndImmutably() {
        final Map<String, Object> source = new LinkedHashMap<>();
        final List<Object> items = new ArrayList<>(List.of(1, "two"));
        source.put("b", items);
        source.put("a", new LinkedHashMap<>(Map.of("k", 2.5d)));

        @SuppressWarnings("unchecked") final Map<String, Object> copy = (Map<String, Object>) JsonValues.copy(source, "default");

        assertEquals(List.of("b", "a"), new ArrayList<>(copy.keySet()), "the iteration order is preserved");
        assertThrows(UnsupportedOperationException.class, () -> copy.put("c", 1), "the Map is unmodifiable");
        assertThrows(UnsupportedOperationException.class, () -> ((List<?>) copy.get("b")).clear(), "the List is unmodifiable");
        assertThrows(UnsupportedOperationException.class, () -> ((Map<?, ?>) copy.get("a")).clear(), "the nested Map is unmodifiable");
        assertEquals(List.of(1, "two"), copy.get("b"), "the copy holds the same values");

        assertEquals(Boolean.TRUE, JsonValues.copy(true, "default"), "a Boolean is copied as it is");
        assertEquals("text", JsonValues.copy("text", "default"), "and so is a text");
    }

    @Test
    void refusesWhatCannotBeAValueOfTheModel() {
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(new Object(), "default"), "an object");
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(new LinkedHashMap<>(Map.of(1, "a")), "default"), "a non-text key");
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(Double.NaN, "default"), "NaN");
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(new AtomicInteger(1), "default"), "another Number");

        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        assertThrows(IllegalArgumentException.class, () -> JsonValues.copy(cyclic, "default"), "a cycle");
    }

    @Test
    void refusesANullKeyWithTheModelExceptionNotANullPointerException() {
        final Map<Object, Object> value = new LinkedHashMap<>();
        value.put(null, "a");
        value.put("b", 1);

        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> JsonValues.copy(value, "default"));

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

        assertFalse(JsonValues.equalsJson(first, Map.of("a", 1)), "an object of another size");
        assertFalse(JsonValues.equalsJson(first, Map.of("a", 1, "c", 2)), "an object with another key");
        assertFalse(JsonValues.equalsJson(List.of(1, 2), List.of(1, 2, 3)), "a list of another size");
        assertFalse(JsonValues.equalsJson(first, List.of(1)), "an object is not a list");
        assertFalse(JsonValues.equalsJson(List.of(1), 1), "a list is not a number");
        assertFalse(JsonValues.equalsJson("a", first), "a text is not an object");
    }

    @Test
    void comparesAMapWithAKeyThatIsNotATextWithoutAskingTheOtherMap() {
        final Map<Object, Object> nullKey = new HashMap<>();
        nullKey.put(null, 1);
        final Map<Object, Object> integerKey = new HashMap<>();
        integerKey.put(1, 1);
        final Map<String, Object> sorted = new TreeMap<>(Map.of("a", 1));
        final Map<Integer, Object> sortedIntegers = new TreeMap<>(Map.of(1, 1));

        assertFalse(JsonValues.equalsJson(nullKey, Map.of("a", 1)), "an immutable map refuses a null key with a NullPointerException");
        assertFalse(JsonValues.equalsJson(integerKey, sorted), "a sorted map of texts refuses another key with a ClassCastException");
        assertFalse(JsonValues.equalsJson(Map.of("a", 1), sortedIntegers), "a sorted map of integers refuses a text");
        assertFalse(JsonValues.equalsJson(integerKey, new HashMap<>(integerKey)), "a map outside the model is equal to no other map");
        assertTrue(JsonValues.equalsJson(sorted, Map.of("a", 1)), "a sorted map of texts is an object like the others");
    }

    @Test
    void hashesEqualValuesAlike() {
        final List<Object> ones = List.of(1, 1L, (byte) 1, (short) 1, BigInteger.ONE, 1.0, 1.0f, new BigDecimal("1.00"), new BigDecimal("0.1E+1"));
        for (Object one : ones) {
            assertEquals(JsonValues.hashJson(1), JsonValues.hashJson(one), one + " is 1");
        }
        assertEquals(JsonValues.hashJson(0), JsonValues.hashJson(new BigDecimal("0E+5")), "every zero");
        assertEquals(JsonValues.hashJson(new BigDecimal("10E+2147483648")), JsonValues.hashJson(new BigDecimal("100E+2147483647")),
                "a value whose normal scale is beyond an int");
        assertEquals(JsonValues.hashJson(new BigInteger("123456789012345678901234567890")),
                JsonValues.hashJson(new BigDecimal("123456789012345678901234567890.000")), "a value of more than eighteen digits");

        final Map<String, Object> first = new LinkedHashMap<>();
        first.put("a", 1);
        first.put("b", List.of("x", true));
        final Map<String, Object> second = new LinkedHashMap<>();
        second.put("b", List.of("x", true));
        second.put("a", 1.0);
        assertEquals(JsonValues.hashJson(first), JsonValues.hashJson(second), "the order of an object does not count");

        final List<Object> left = new ArrayList<>();
        left.add(left);
        final List<Object> right = new ArrayList<>();
        right.add(right);
        assertEquals(JsonValues.hashJson(left), JsonValues.hashJson(right), "two cycles of the same shape, hashed over a bounded depth");

        final List<Object> wide = new ArrayList<>();
        final List<Object> wideCopy = new ArrayList<>();
        for (int index = 0; index < 300; index++) {
            wide.add(List.of(index));
            wideCopy.add(List.of(BigDecimal.valueOf(index)));
        }
        assertEquals(JsonValues.hashJson(wide), JsonValues.hashJson(wideCopy), "past the budget, both fall back on the first level");

        final Map<Object, Object> integerKey = new HashMap<>();
        integerKey.put(1, null);
        assertEquals(JsonValues.hashJson(integerKey), JsonValues.hashJson(integerKey), "a map outside the model hashes without failing");
        assertEquals(JsonValues.hashJson(Double.NaN), JsonValues.hashJson(LocalDate.of(2026, 1, 1)), "every value outside the model shares one hash");
        assertEquals(JsonValues.hashJson(Double.NaN), JsonValues.hashJson(new AtomicLong(1)));
        assertEquals(0, JsonValues.hashJson(null));
    }

    @Test
    void hashesDistinctValuesApart() {
        assertFalse(JsonValues.hashJson(1) == JsonValues.hashJson(2));
        assertFalse(JsonValues.hashJson("a") == JsonValues.hashJson("b"));
        assertFalse(JsonValues.hashJson(Map.of("id", 1)) == JsonValues.hashJson(Map.of("id", 2)), "an object hashes by its values");
        assertFalse(JsonValues.hashJson(List.of(1, 2)) == JsonValues.hashJson(List.of(2, 1)), "a list hashes by the order of its items");
        assertFalse(JsonValues.hashJson(List.of(List.of(1))) == JsonValues.hashJson(List.of(List.of(2))), "down to the depth of the hash");
    }

    @Test
    void comparesDeeplyNestedValuesWithoutStackOverflow() {
        final Object first = nestedList(100_000);
        final Object second = nestedList(100_000);

        assertTrue(JsonValues.equalsJson(first, second), "100,000 levels of lists compare iteratively");
        assertFalse(JsonValues.equalsJson(first, nestedList(99_999)), "a different depth is a difference");
    }

    @Test
    void comparesNumbersOutsideTheModelByTheirIdentity() {
        final AtomicLong shared = new AtomicLong(1);

        assertTrue(JsonValues.equalsJson(shared, shared), "a Number the model refuses falls back on identity");
        assertFalse(JsonValues.equalsJson(new AtomicLong(1), new AtomicLong(1)), "two equal values of another Number subclass are distinct objects");
    }

    @Test
    void neverCallsTheEqualsOfAValueOutsideTheModel() {
        final Object first = new ThrowingEquals();
        final Object second = new ThrowingEquals();

        assertFalse(JsonValues.equalsJson(List.of(first), List.of(second)), "two distinct objects, without their equals");
        assertFalse(JsonValues.equalsJson(Map.of("a", first), Map.of("a", second)), "inside an object too");
        assertTrue(JsonValues.equalsJson(List.of(first), List.of(first)), "the same object is equal to itself");
        assertFalse(JsonValues.equalsJson(List.of(1), List.of(first)), "a number is not an object outside the model");
        assertFalse(JsonValues.equalsJson(List.of("a"), List.of(first)), "nor is a text");
        assertFalse(JsonValues.equalsJson(List.of(Double.NaN), List.of(Double.NaN)), "two NaN boxes are two values outside the model");
    }

    @Test
    void comparesDeepOptionalChainsWithoutStackOverflow() {
        final Object first = optionalChain(200_000);
        final Object second = optionalChain(200_000);

        assertFalse(JsonValues.equalsJson(List.of(first), List.of(second)), "Optional.equals would recurse 200,000 times");
    }

    private static Object optionalChain(int depth) {
        Object value = "leaf";
        for (int level = 0; level < depth; level++) {
            value = Optional.of(value);
        }
        return value;
    }

    /** A value outside the model whose {@code equals} throws. */
    private static final class ThrowingEquals {

        @Override
        public boolean equals(Object other) {
            throw new IllegalStateException("equals must not be called");
        }

        @Override
        public int hashCode() {
            throw new IllegalStateException("hashCode must not be called");
        }
    }

    @Test
    void normalisesTheNumbersOfTheGenericTree() {
        assertEquals(1L, JsonValues.toTreeValue(1), "an int becomes a Long, never an Integer");
        assertEquals(1L, JsonValues.toTreeValue((short) 1), "and so does a Short");
        assertEquals(1L, JsonValues.toTreeValue((byte) 1), "and a Byte");
        assertEquals(1L, JsonValues.toTreeValue(1L), "a Long stays one");
        assertEquals(1L, JsonValues.toTreeValue(1.0d), "a whole decimal becomes a Long");
        assertEquals(BigInteger.TWO.pow(70), JsonValues.toTreeValue(BigInteger.TWO.pow(70)), "a whole number beyond 64 bits stays a BigInteger");
        assertEquals(new BigDecimal("1E+20").toBigIntegerExact(), JsonValues.toTreeValue(new BigDecimal("1E+20")),
                "and so does a whole decimal beyond 64 bits");
        assertEquals(new BigDecimal("1.50"), JsonValues.toTreeValue(new BigDecimal("1.50")), "a non-whole decimal keeps its scale");
        assertEquals(Boolean.TRUE, JsonValues.toTreeValue(true), "a Boolean is kept");
        assertEquals(null, JsonValues.toTreeValue(null), "a null is kept");

        @SuppressWarnings("unchecked") final Map<String, Object> copied = (Map<String, Object>) JsonValues.toTreeValue(Map.of("a", 1));
        assertEquals(1L, copied.get("a"), "the values of an object are normalised");
        assertEquals(List.of(1L, "a"), JsonValues.toTreeValue(List.of(1, "a")), "and those of a list");

        assertThrows(IllegalArgumentException.class, () -> JsonValues.toTreeValue(new Object()), "a value outside the generic model");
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

    @Test
    void comparesTheWayTheValuesAreWritten() {
        final Map<String, Object> ab = new LinkedHashMap<>();
        ab.put("a", 1);
        ab.put("b", List.of(1.0, "x"));
        final Map<String, Object> abAgain = new LinkedHashMap<>();
        abAgain.put("a", new BigDecimal("1.00"));
        abAgain.put("b", List.of(BigInteger.ONE, "x"));
        final Map<String, Object> ba = new LinkedHashMap<>();
        ba.put("b", List.of(1.0, "x"));
        ba.put("a", 1);

        assertTrue(JsonValues.equalsWritten(ab, abAgain), "numbers by value, objects in order");
        assertEquals(JsonValues.hashWritten(ab), JsonValues.hashWritten(abAgain), "with the same hash code");
        assertFalse(JsonValues.equalsWritten(ab, ba), "another order is another text");
        assertTrue(JsonValues.equalsJson(ab, ba), "where the JSON equality ignores the order");
        assertFalse(JsonValues.equalsWritten(Map.of(), List.of()), "an object is not a list");
        assertFalse(JsonValues.equalsWritten(List.of(), "[]"), "nor is a list a text");
        assertFalse(JsonValues.equalsWritten(1, null), "nor a number null");
        assertTrue(JsonValues.equalsWritten(null, null), "null is null");
        assertEquals(JsonValues.hashWritten(true), JsonValues.hashWritten(Boolean.TRUE), "a boolean hashes as itself");
    }
}
