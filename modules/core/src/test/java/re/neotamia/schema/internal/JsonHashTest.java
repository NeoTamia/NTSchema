package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

/**
 * The keyed hash of the duplicates of a set: consistent with the JSON equality over the whole value, keyed by a secret, and linear on a shared or a cyclic
 * value (research.md R11).
 */
class JsonHashTest {

    @Test
    void hashesEqualNumbersAlikeWhateverTheirTypeAndScale() {
        final JsonHash.Items hashes = new JsonHash(new Random(1)).items();
        final List<Object> ones = List.of(1, 1L, (byte) 1, (short) 1, BigInteger.ONE, 1.0, 1.0f, new BigDecimal("1.00"), new BigDecimal("0.1E+1"));
        for (Object one : ones) {
            assertEquals(hashes.hash(1), hashes.hash(one), one + " is 1");
        }
        assertEquals(hashes.hash(-3), hashes.hash(new BigDecimal("-3.000")), "a negative value");
        assertEquals(hashes.hash(0.25), hashes.hash(new BigDecimal("25E-2")), "a non-whole value");
        assertEquals(hashes.hash(0), hashes.hash(new BigDecimal("0E+5")), "every zero");
        assertEquals(hashes.hash(new BigDecimal("10E+2147483648")), hashes.hash(new BigDecimal("100E+2147483647")), "an exponent beyond an int");
        assertEquals(hashes.hash(new BigInteger("123456789012345678901234567890")), hashes.hash(new BigDecimal("123456789012345678901234567890.000")),
                "a value of more than eighteen digits");
        assertNotEquals(hashes.hash(new BigInteger("123456789012345678901234567890")), hashes.hash(new BigInteger("123456789012345678901234567891")),
                "the whole value counts, not its first digits");
        assertNotEquals(hashes.hash(1), hashes.hash(2));
        assertNotEquals(hashes.hash(1), hashes.hash("1"), "a number is not a text");
        assertNotEquals(hashes.hash(true), hashes.hash(false));
        assertNotEquals(hashes.hash(null), hashes.hash(false));
    }

    @Test
    void hashesTheWholeOfAContainer() {
        final JsonHash.Items hashes = new JsonHash(new Random(2)).items();
        final Map<String, Object> first = new LinkedHashMap<>();
        first.put("a", 1);
        first.put("b", Arrays.asList("x", true, null));
        final Map<String, Object> second = new LinkedHashMap<>();
        second.put("b", Arrays.asList("x", true, null));
        second.put("a", 1.0);
        assertEquals(hashes.hash(first), hashes.hash(second), "the order of an object does not count");
        assertNotEquals(hashes.hash(Map.of("a", 1)), hashes.hash(Map.of("b", 1)), "its keys do");
        assertNotEquals(hashes.hash(List.of(1, 2)), hashes.hash(List.of(2, 1)), "the order of a list does");
        assertNotEquals(hashes.hash(List.of()), hashes.hash(Map.of()), "a list is not an object");
        assertNotEquals(hashes.hash(nested(10, 1)), hashes.hash(nested(10, 2)), "whatever the depth of the difference");

        final List<Object> wide = new ArrayList<>();
        final List<Object> other = new ArrayList<>();
        for (int index = 0; index < 300; index++) {
            wide.add(List.of(index));
            other.add(List.of(index == 299 ? 300 : index));
        }
        assertNotEquals(hashes.hash(wide), hashes.hash(other), "whatever the size before the difference");
        assertNotEquals(hashes.hash("abcdefgh"), hashes.hash("abcdefgi"), "a text in its last word");
        assertNotEquals(hashes.hash("abcd"), hashes.hash("abcd\0"), "a text by its length");
    }

    @Test
    void hashesAValueOutsideTheModelByItsIdentity() {
        final JsonHash.Items hashes = new JsonHash(new Random(3)).items();
        final AtomicLong shared = new AtomicLong(1);
        final Map<Object, Object> integerKey = new HashMap<>();
        integerKey.put(1, null);

        assertEquals(hashes.hash(List.of(shared)), hashes.hash(List.of(shared)), "the same object");
        assertEquals(hashes.hash(integerKey), hashes.hash(integerKey), "a map outside the model");
        assertEquals(hashes.hash(List.of(integerKey)), hashes.hash(List.of(integerKey)), "nested too");
        final Double nan = Double.NaN;
        assertEquals(hashes.hash(nan), hashes.hash(nan), "the same NaN box");
        assertNotEquals(hashes.hash(LocalDate.of(2026, 1, 1)), hashes.hash(LocalDate.of(2027, 1, 1)), "two objects");
        assertFalse(hashes.isCyclic(shared), "a scalar is never cyclic");
    }

    @Test
    void hashesACyclicValueByItsIdentity() {
        final JsonHash.Items hashes = new JsonHash(new Random(4)).items();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(1);
        cyclic.add(cyclic);
        final List<Object> holder = new ArrayList<>(List.of(cyclic));
        final List<Object> again = new ArrayList<>(List.of(holder));

        assertEquals(hashes.hash(cyclic), hashes.hash(cyclic), "the same instance");
        assertTrue(hashes.isCyclic(cyclic));
        assertEquals(hashes.hash(holder), hashes.hash(holder), "a list that holds a cycle");
        assertTrue(hashes.isCyclic(holder));
        hashes.hash(again);
        assertTrue(hashes.isCyclic(again), "a container that reaches a known cycle");
        assertFalse(hashes.isCyclic(List.of(1)), "a list never hashed");
        hashes.hash(List.of(List.of(1)));
        assertFalse(hashes.isCyclic(List.of(List.of(1))));
    }

    @Test
    void hashesASharedContainerOnce() {
        final JsonHash.Items hashes = new JsonHash(new Random(5)).items();
        Object shared = List.of(1);
        Object copy = List.of(1.0);
        for (int level = 0; level < 64; level++) {
            shared = List.of(shared, shared);
            copy = List.of(copy, copy);
        }

        assertEquals(hashes.hash(shared), hashes.hash(copy), "2^64 paths, one walk of each container");
    }

    @Test
    void drawsAnotherKeyForAnotherInstance() {
        final long first = new JsonHash().items().hash("Aa");
        final long second = new JsonHash().items().hash("Aa");

        assertNotEquals(first, second, "two validators hash a text apart");
    }

    private static Object nested(int depth, Object leaf) {
        Object value = leaf;
        for (int level = 0; level < depth; level++) {
            value = List.of(Map.of("k", value));
        }
        return value;
    }
}
