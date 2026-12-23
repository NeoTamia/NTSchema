package re.neotamia.schema.internal;

import re.neotamia.schema.InvalidSchemaException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The generic JSON value: its classification, its exact decimal conversion, its defensive copy and its equality.
 *
 * <p>
 * Not an API. The table is the one of {@code data-model.md} "Generic JSON value": an object is a {@link Map} with text keys, a list is a {@link List}, a text
 * is a {@link String}, an integer is a {@link Byte}, {@link Short}, {@link Integer}, {@link Long} or {@link BigInteger}, a decimal is a finite {@link Float},
 * {@link Double} or {@link BigDecimal}, and a boolean is a {@link Boolean}. Everything else, including {@code NaN} and the infinities, is outside the model.
 *
 * <p>
 * {@code NaN} and an infinity are classified outside the model **before** any conversion: they are never handed to {@link BigDecimal}, which would throw
 * {@link NumberFormatException}.
 */
public final class JsonValues {

    /**
     * The most digits a number of the model is written with: the digits of a whole value, trailing zeros included, or the significant digits of any other
     * value.
     *
     * <p>
     * A whole value is written in digits whatever its exponent, so {@code BigDecimal("1E+1000000000")} would be a text of a billion digits, built in memory
     * before the first one is written. The model refuses such a number at {@code build()} instead (contracts/json-schema-output.md, "JSON text").
     */
    public static final int MAX_WRITTEN_DIGITS = 10_000;

    /**
     * Beyond this many bits, an integer has more than {@link #MAX_WRITTEN_DIGITS} digits: each bit gives at least {@code log10(2) > 0.3} of a digit.
     */
    private static final long MAX_WRITTEN_BITS = 4L * MAX_WRITTEN_DIGITS;

    /** The number of levels of a container {@link #hashJson(Object)} hashes. */
    private static final int HASH_DEPTH = 3;

    /** The number of values {@link #hashJson(Object)} hashes over its levels before it falls back on the first one. */
    private static final int HASH_BUDGET = 256;

    private static final int MAP_HASH = 0x6d61_7000;
    private static final int LIST_HASH = 0x6c69_7300;

    /** The hash of every value outside the model: its own {@code hashCode} may be costly, or recurse on a collection that contains itself. */
    private static final int OUTSIDE_HASH = 0x6f75_7400;

    /** The significant digits a number hashes by: enough to tell the values apart, few enough to never expand a huge number. */
    private static final MathContext HASH_DIGITS = new MathContext(18, RoundingMode.DOWN);

    private JsonValues() {}

    /**
     * Refuses a number that would be written with more than {@link #MAX_WRITTEN_DIGITS} digits.
     *
     * <p>
     * The count never materialises the digits: it reads the precision and the scale of the value, so an exponent of a billion costs nothing.
     *
     * @param value a number of the model
     * @param location the location of the number in the model, for the message
     * @throws InvalidSchemaException if the number is too long to write
     */
    public static void requireWritable(Number value, String location) {
        if (!isWritable(value)) {
            throw refuse(location, "a number of the model is written with at most " + MAX_WRITTEN_DIGITS
                    + " digits (a whole value counts its trailing zeros, any other value its significant digits), and this one would take more");
        }
    }

    private static boolean isWritable(Number value) {
        if (value instanceof BigInteger integer) {
            return integer.bitLength() <= MAX_WRITTEN_BITS && new BigDecimal(integer).precision() <= MAX_WRITTEN_DIGITS;
        }
        final BigDecimal stripped = toBigDecimal(value).stripTrailingZeros();
        final long digits = stripped.scale() <= 0 ? (long) stripped.precision() - stripped.scale() : stripped.precision();
        return digits <= MAX_WRITTEN_DIGITS;
    }

    /**
     * Tells whether a value belongs to the generic model, deeply.
     *
     * @param value the value, {@code null} included
     * @return {@code false} for a value outside the model, a non-text key or a cyclic structure
     */
    public static boolean isInModel(Object value) {
        final Set<Object> path = Collections.newSetFromMap(new IdentityHashMap<>());
        final Deque<Object[]> pending = new ArrayDeque<>();
        pending.push(new Object[]{value, Boolean.FALSE});
        while (!pending.isEmpty()) {
            final Object[] frame = pending.pop();
            final Object current = frame[0];
            if (Boolean.TRUE.equals(frame[1])) {
                path.remove(current);
                continue;
            }
            if (current == null || current instanceof String || current instanceof Boolean) continue;
            if (isIntegerNumber(current) || isDecimalNumber(current)) continue;
            if (current instanceof Map<?, ?> map) {
                if (!path.add(current)) return false;
                pending.push(new Object[]{current, Boolean.TRUE});
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    if (!(entry.getKey() instanceof String)) return false;
                    pending.push(new Object[]{entry.getValue(), Boolean.FALSE});
                }
                continue;
            }
            if (current instanceof List<?> list) {
                if (!path.add(current)) return false;
                pending.push(new Object[]{current, Boolean.TRUE});
                for (Object element : list) {
                    pending.push(new Object[]{element, Boolean.FALSE});
                }
                continue;
            }
            return false;
        }
        return true;
    }

    /**
     * Tells whether a value is a scalar of the model: a text, a boolean, an integer or a finite decimal.
     *
     * <p>
     * {@code null} is not a scalar here: the shapes decide of its acceptance, and a {@code NaN} or an infinity is outside the model.
     *
     * @param value the value, {@code null} included
     * @return {@code true} for a text, a boolean, an integer or a finite decimal
     */
    public static boolean isScalar(Object value) {
        return value instanceof String || value instanceof Boolean || isIntegerNumber(value) || isDecimalNumber(value);
    }

    /**
     * Tells whether a value is an integer of the model.
     *
     * @param value the value
     * @return {@code true} for a {@link Byte}, {@link Short}, {@link Integer}, {@link Long} or {@link BigInteger}
     */
    public static boolean isIntegerNumber(Object value) {
        return value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long || value instanceof BigInteger;
    }

    /**
     * Tells whether a value is a finite decimal of the model.
     *
     * @param value the value
     * @return {@code true} for a finite {@link Float}, {@link Double} or a {@link BigDecimal}
     */
    public static boolean isDecimalNumber(Object value) {
        if (value instanceof BigDecimal) return true;
        if (value instanceof Float decimal) return Float.isFinite(decimal);
        if (value instanceof Double decimal) return Double.isFinite(decimal);
        return false;
    }

    /**
     * Copies a value of the model deeply into unmodifiable collections.
     *
     * @param value the value: {@link Map} with text keys, {@link List}, {@link String}, {@link Number}, {@link Boolean} or {@code null}
     * @param location the location of the value in the model, for the message
     * @return the copy, unmodifiable at every level
     * @throws InvalidSchemaException if the value is not a value of the model, if a key is not a text or if the structure is cyclic; the location goes down to
     *             the faulty value
     */
    public static Object copy(Object value, String location) {
        return copy(value, location, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static Object copy(Object value, String location, Set<Object> path) {
        if (value == null) return null;
        if (value instanceof String || value instanceof Boolean) return value;
        if (isIntegerNumber(value) || isDecimalNumber(value)) {
            requireWritable((Number) value, location);
            return value;
        }
        if (value instanceof Map<?, ?> map) {
            refuseCycle(map, path, location);
            final Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) {
                    throw refuse(location, "the keys of an object of the model must be texts, found " + describe(entry.getKey()));
                }
                copy.put(key, copy(entry.getValue(), location + "." + key, path));
            }
            path.remove(map);
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list) {
            refuseCycle(list, path, location);
            final List<Object> copy = new ArrayList<>(list.size());
            for (Object element : list) {
                copy.add(copy(element, location + "[]", path));
            }
            path.remove(list);
            return Collections.unmodifiableList(copy);
        }
        throw refuse(location, "not a value of the generic model: " + value.getClass().getName());
    }

    private static String describe(Object key) {
        return key == null ? "null" : key.getClass().getName();
    }

    private static void refuseCycle(Object container, Set<Object> path, String location) {
        if (!path.add(container)) {
            throw refuse(location, "the value contains itself: a cyclic structure is not a value of the model");
        }
    }

    private static InvalidSchemaException refuse(String location, String reason) {
        return new InvalidSchemaException(location, reason);
    }

    /**
     * Renders a value of the model as a value of the generic tree: whole numbers as {@link Long} (or {@link BigInteger} beyond 64 bits), non-whole numbers as
     * {@link BigDecimal}.
     *
     * <p>
     * The rule is the one of the contract "Generic tree (<code>toTree</code>)": the tree never carries an {@link Integer} where a {@link Long} is expected, so
     * that a consumer does not have to guess.
     *
     * @param value a value of the model
     * @return the value, with its numbers normalised
     */
    public static Object toTreeValue(Object value) {
        if (value == null || value instanceof String || value instanceof Boolean) return value;
        if (value instanceof Number number) return toTreeNumber(number);
        if (value instanceof Map<?, ?> map) {
            final Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, element) -> copy.put((String) key, toTreeValue(element)));
            return copy;
        }
        if (value instanceof List<?> list) {
            final List<Object> copy = new ArrayList<>(list.size());
            list.forEach(element -> copy.add(toTreeValue(element)));
            return copy;
        }
        throw new IllegalArgumentException("Not a value of the generic model: " + value.getClass().getName() + ".");
    }

    private static Object toTreeNumber(Number value) {
        if (isIntegerNumber(value)) {
            final BigInteger whole = value instanceof BigInteger big ? big : BigInteger.valueOf(value.longValue());
            return whole.bitLength() < 64 ? (Object) whole.longValue() : whole;
        }
        final BigDecimal decimal = toBigDecimal(value);
        if (decimal.stripTrailingZeros().scale() <= 0) {
            final BigInteger whole = decimal.toBigIntegerExact();
            return whole.bitLength() < 64 ? (Object) whole.longValue() : whole;
        }
        return decimal;
    }

    /**
     * Compares two generic values with the JSON equality of the model.
     *
     * <p>
     * Numbers are compared by mathematical value ({@code 1} equals {@code 1.0} and {@code 1.00}), texts exactly, objects by their set of keys and values
     * whatever the order, lists by order and values. A map with a key that is not a text is outside the model, and equal to no other map. The comparison is
     * iterative, so a deeply nested value never overflows the stack, and it terminates on a cyclic value: a value is equal to itself by identity, and a pair of
     * containers met again while it is being compared is taken as equal, since inequality aborts the whole comparison at once.
     *
     * @param left a value
     * @param right a value
     * @return {@code true} if the two values are equal in the sense of JSON
     */
    public static boolean equalsJson(Object left, Object right) {
        if (left == right) return true;
        if (!isContainer(left) || !isContainer(right)) return scalarsEqual(left, right);
        final Deque<Object[]> pending = new ArrayDeque<>();
        final Map<Object, Set<Object>> compared = new IdentityHashMap<>();
        pending.push(new Object[]{left, right});
        while (!pending.isEmpty()) {
            final Object[] frame = pending.pop();
            final Object first = frame[0];
            final Object second = frame[1];
            if (first == second) continue;
            if (first instanceof Map<?, ?> firstMap && second instanceof Map<?, ?> secondMap) {
                if (firstMap.size() != secondMap.size() || !hasTextKeys(firstMap) || !hasTextKeys(secondMap)) return false;
                if (!isFirstComparison(compared, first, second)) continue;
                for (Map.Entry<?, ?> entry : firstMap.entrySet()) {
                    if (!secondMap.containsKey(entry.getKey())) return false;
                    pending.push(new Object[]{entry.getValue(), secondMap.get(entry.getKey())});
                }
                continue;
            }
            if (first instanceof List<?> firstList && second instanceof List<?> secondList) {
                if (firstList.size() != secondList.size()) return false;
                if (!isFirstComparison(compared, first, second)) continue;
                for (int index = 0; index < firstList.size(); index++) {
                    pending.push(new Object[]{firstList.get(index), secondList.get(index)});
                }
                continue;
            }
            if (!scalarsEqual(first, second)) return false;
        }
        return true;
    }

    /**
     * Compares two generic values the way they are written: the equality of {@code equals} and {@code hashCode} in the model.
     *
     * <p>
     * Two values are equal exactly when the writer gives them the same JSON text: numbers by mathematical value ({@code 1}, {@code 1L}, {@code 1.0} and
     * {@code BigDecimal("1.00")} are all written {@code 1}), texts and booleans exactly, lists by order and values, and objects by their entries <strong>in
     * iteration order</strong>, since the writer keeps that order. It differs from {@link #equalsJson(Object, Object)} on the order of the keys only. The
     * comparison is iterative.
     *
     * @param left a value of the model
     * @param right a value of the model
     * @return {@code true} if the two values are written the same way
     * @see #hashWritten(Object)
     */
    public static boolean equalsWritten(Object left, Object right) {
        final Deque<Object[]> pending = new ArrayDeque<>();
        pending.push(new Object[]{left, right});
        while (!pending.isEmpty()) {
            final Object[] pair = pending.pop();
            final Object first = pair[0];
            final Object second = pair[1];
            if (first instanceof Number number && second instanceof Number number1) {
                if (!numbersEqual(number, number1)) return false;
                continue;
            }
            if (first instanceof Map<?, ?> firstMap && second instanceof Map<?, ?> secondMap) {
                if (firstMap.size() != secondMap.size()) return false;
                final Iterator<? extends Map.Entry<?, ?>> others = secondMap.entrySet().iterator();
                for (Map.Entry<?, ?> entry : firstMap.entrySet()) {
                    final Map.Entry<?, ?> other = others.next();
                    if (!Objects.equals(entry.getKey(), other.getKey())) return false;
                    pending.push(new Object[]{entry.getValue(), other.getValue()});
                }
                continue;
            }
            if (first instanceof List<?> firstList && second instanceof List<?> secondList) {
                if (firstList.size() != secondList.size()) return false;
                for (int index = 0; index < firstList.size(); index++) {
                    pending.push(new Object[]{firstList.get(index), secondList.get(index)});
                }
                continue;
            }
            if (!Objects.equals(first, second)) return false;
        }
        return true;
    }

    /**
     * The hash code that goes with {@link #equalsWritten(Object, Object)}: a number hashes its value without trailing zeros, whatever its Java type, and an
     * object or a list hashes its elements in order. Iterative, like the comparison.
     *
     * @param value a value of the model
     * @return the hash code, equal for two values written the same way
     */
    public static int hashWritten(Object value) {
        int hash = 1;
        final Deque<Object> pending = new ArrayDeque<>();
        pending.push(new Object[]{value});
        while (!pending.isEmpty()) {
            final Object current = ((Object[]) pending.pop())[0];
            switch (current) {
                case Number number -> hash = 31 * hash + toBigDecimal(number).stripTrailingZeros().hashCode();
                case Map<?, ?> map -> {
                    hash = 31 * hash + map.size();
                    final List<Object[]> entries = new ArrayList<>(map.size() * 2);
                    map.forEach((key, element) -> {
                        entries.add(new Object[]{key});
                        entries.add(new Object[]{element});
                    });
                    pushInOrder(pending, entries);
                }
                case List<?> list -> {
                    hash = 31 * hash + list.size() + 7;
                    final List<Object[]> elements = new ArrayList<>(list.size());
                    list.forEach(element -> elements.add(new Object[]{element}));
                    pushInOrder(pending, elements);
                }
                case null -> hash *= 31;
                default -> hash = 31 * hash + current.hashCode();
            }
        }
        return hash;
    }

    private static void pushInOrder(Deque<Object> pending, List<Object[]> items) {
        for (int index = items.size() - 1; index >= 0; index--) {
            pending.push(items.get(index));
        }
    }

    /**
     * A hash of a generic value consistent with {@link #equalsJson(Object, Object)}: two values it finds equal have the same hash, so that the duplicates of a
     * set are only looked for among the items of the same hash.
     *
     * <p>
     * A number hashes by its mathematical value: its first eighteen significant digits, truncated, without the trailing zeros, and the scale of that
     * truncation; a scale beyond the range of an {@code int} gives the sign alone. A text and a boolean hash as themselves, and every value outside the model
     * shares one hash. An object sums the hashes of its entries, whatever their order, and a list combines the hashes of its items in their order. The
     * containers are hashed down to {@value #HASH_DEPTH} levels and over {@value #HASH_BUDGET} values at most, so a cyclic or a huge value costs a bounded
     * amount; past that budget only the first level counts. Two equal values have the same number of values over those levels, so both stay within the budget
     * or both exceed it.
     *
     * @param value a value, {@code null} included
     * @return the hash
     */
    public static int hashJson(Object value) {
        final int[] budget = {HASH_BUDGET};
        final int deep = hash(value, HASH_DEPTH, budget);
        return budget[0] >= 0 ? deep : hash(value, 1, new int[]{Integer.MAX_VALUE});
    }

    private static int hash(Object value, int depth, int[] budget) {
        if (--budget[0] < 0) return 0;
        if (value instanceof Number number) return numberHash(number);
        if (value instanceof Map<?, ?> map) {
            int hash = MAP_HASH + map.size();
            if (depth == 0) return hash;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                final int key = entry.getKey() instanceof String name ? name.hashCode() : 0;
                hash += key ^ hash(entry.getValue(), depth - 1, budget);
            }
            return hash;
        }
        if (value instanceof List<?> list) {
            int hash = LIST_HASH + list.size();
            if (depth == 0) return hash;
            for (Object element : list) {
                hash = 31 * hash + hash(element, depth - 1, budget);
            }
            return hash;
        }
        if (value == null) return 0;
        return value instanceof String || value instanceof Boolean ? value.hashCode() : OUTSIDE_HASH;
    }

    private static int numberHash(Number number) {
        if (!isIntegerNumber(number) && !isDecimalNumber(number)) return OUTSIDE_HASH;
        final BigDecimal decimal = toBigDecimal(number);
        try {
            final BigDecimal normal = decimal.round(HASH_DIGITS).stripTrailingZeros();
            return 31 * normal.unscaledValue().hashCode() + normal.scale();
        } catch (ArithmeticException e) {
            return decimal.signum();
        }
    }

    private static boolean isContainer(Object value) {
        return value instanceof Map<?, ?> || value instanceof List<?>;
    }

    /**
     * Two values of which one at least is not a container: texts and booleans by {@code equals}, numbers of the model by mathematical value, anything else by
     * identity. A value outside the model belongs to the data, so its own {@code equals} is never called: it could throw, or recurse deep enough to overflow
     * the stack, and the validation never throws (FR-020).
     */
    private static boolean scalarsEqual(Object first, Object second) {
        if (first instanceof String || first instanceof Boolean) return first.equals(second);
        if (isModelNumber(first) && isModelNumber(second)) return numbersEqual((Number) first, (Number) second);
        return first == second;
    }

    private static boolean isModelNumber(Object value) {
        return isIntegerNumber(value) || isDecimalNumber(value);
    }

    /**
     * Tells whether every key of a map is a text. A map with another key is outside the model and equal to no other map; checking it first keeps
     * {@code containsKey} away from a key the map refuses: a {@code null} for an immutable map, another type for a sorted one.
     */
    private static boolean hasTextKeys(Map<?, ?> map) {
        for (Object key : map.keySet()) {
            if (!(key instanceof String)) return false;
        }
        return true;
    }

    /**
     * Tells whether a pair of containers is met for the first time, and remembers it: the containers are held by identity, so two distinct but equal containers
     * are two different pairs, a shared container is compared once per pair, and a cycle closes instead of looping.
     */
    private static boolean isFirstComparison(Map<Object, Set<Object>> compared, Object left, Object right) {
        return compared.computeIfAbsent(left, key -> Collections.newSetFromMap(new IdentityHashMap<>())).add(right);
    }

    /** Two numbers of the model, by mathematical value. */
    private static boolean numbersEqual(Number first, Number second) {
        return toBigDecimal(first).compareTo(toBigDecimal(second)) == 0;
    }

    /**
     * Converts a number of the model to its exact decimal value.
     *
     * <p>
     * A {@link Double} goes through {@link BigDecimal#valueOf}, which keeps the shortest decimal representation a JSON parser read, and a {@link Float} through
     * {@link Float#toString}: widening {@code 0.3f} to a {@code double} would give {@code 0.30000001192092896}.
     *
     * @param value the number, never {@code NaN} nor infinite
     * @return the exact decimal value
     * @throws IllegalArgumentException if the value is not a number of the model
     */
    public static BigDecimal toBigDecimal(Number value) {
        if (value instanceof BigDecimal decimal) return decimal;
        if (value instanceof BigInteger integer) return new BigDecimal(integer);
        if (value instanceof Double decimal) {
            refuseNonFinite(Double.isFinite(decimal), value);
            return BigDecimal.valueOf(decimal);
        }
        if (value instanceof Float decimal) {
            refuseNonFinite(Float.isFinite(decimal), value);
            return new BigDecimal(Float.toString(decimal));
        }
        if (value instanceof Long || value instanceof Integer || value instanceof Short || value instanceof Byte) {
            return BigDecimal.valueOf(value.longValue());
        }
        throw new IllegalArgumentException("Not a number of the generic model: " + value.getClass().getName() + ".");
    }

    private static void refuseNonFinite(boolean finite, Number value) {
        if (!finite) {
            throw new IllegalArgumentException("Not a number of the generic model: " + value + ".");
        }
    }
}
