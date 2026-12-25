package re.neotamia.schema.internal;

import re.neotamia.schema.InvalidSchemaException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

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

    /**
     * The classes of map that look a key up by its {@code equals} and {@code hashCode}: none of them can hold two keys of the same text. A
     * {@link Collections#unmodifiableMap(Map)} view and any other class are not known, so their keys are checked.
     */
    private static final Set<Class<?>> LOOKUP_BY_EQUALS = Set.copyOf(List.of(HashMap.class, LinkedHashMap.class, ConcurrentHashMap.class, Map.of().getClass(),
            Map.of("a", 1).getClass(), Map.of("a", 1, "b", 2).getClass()));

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
     * @return {@code false} for a value outside the model, a non-text key, one text under two keys or a cyclic structure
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
                if (!path.add(current) || repeatsText(map)) return false;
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
     * @throws InvalidSchemaException if the value is not a value of the model, if a key is not a text, if two keys of a map have the same text (an
     *             {@link IdentityHashMap} can hold them, and the copy would keep one of their values) or if the structure is cyclic; the location goes down to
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
                if (copy.containsKey(key)) {
                    throw refuse(location, "the keys of an object of the model must be distinct texts, found " + JsonText.quote(key) + " twice");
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
     * whatever the order, lists by order and values. The keys are compared by their text, whatever the lookup of the map. A map with a key that is not a text
     * is outside the model, and a map with two keys of the same text (an {@link IdentityHashMap} can hold them) is no JSON object: each is equal to no other
     * map. The comparison is iterative, so a deeply nested value never overflows the stack, and it terminates on a cyclic value: a value is equal to itself by
     * identity, and a pair of containers met again while it is being compared is taken as equal, since inequality aborts the whole comparison at once.
     *
     * @param left a value
     * @param right a value
     * @return {@code true} if the two values are equal in the sense of JSON
     */
    public static boolean equalsJson(Object left, Object right) {
        return equals(left, right, false);
    }

    /**
     * Compares two generic values the way they are written: the equality of {@code equals} and {@code hashCode} in the model.
     *
     * <p>
     * Two values are equal exactly when the writer gives them the same JSON text: numbers by mathematical value ({@code 1}, {@code 1L}, {@code 1.0} and
     * {@code BigDecimal("1.00")} are all written {@code 1}), texts and booleans exactly, lists by order and values, and objects by their entries <strong>in
     * iteration order</strong>, since the writer keeps that order. For values of the model, it differs from {@link #equalsJson(Object, Object)} on the order of
     * the keys only, and shares its walk: the comparison is iterative, a value is equal to itself by identity before anything else is read, and a pair of
     * containers met again while it is being compared is taken as equal, so the comparison terminates on a cyclic value, which a value of the model never is.
     *
     * @param left a value of the model
     * @param right a value of the model
     * @return {@code true} if the two values are written the same way
     * @see #hashWritten(Object)
     */
    public static boolean equalsWritten(Object left, Object right) {
        return equals(left, right, true);
    }

    // The walk both comparisons share: only the branch of the objects differs, between a lookup of
    // their keys whatever the order and a walk of their entries in iteration order.
    private static boolean equals(Object left, Object right, boolean orderedKeys) {
        if (left == right) return true;
        if (!isContainer(left) || !isContainer(right)) return scalarsEqual(left, right);
        final Deque<Object[]> pending = new ArrayDeque<>();
        final Map<Object, Set<Object>> compared = new IdentityHashMap<>();
        pending.push(new Object[]{left, right});
        while (!pending.isEmpty()) {
            final Object[] pair = pending.pop();
            final Object first = pair[0];
            final Object second = pair[1];
            if (first == second) continue;
            if (first instanceof Map<?, ?> firstMap && second instanceof Map<?, ?> secondMap) {
                if (!equalsMap(firstMap, secondMap, orderedKeys, compared, pending)) return false;
            } else if (first instanceof List<?> firstList && second instanceof List<?> secondList) {
                if (firstList.size() != secondList.size()) return false;
                if (!isFirstComparison(compared, first, second)) continue;
                final Iterator<?> others = secondList.iterator();
                for (Object item : firstList) {
                    pending.push(new Object[]{item, others.next()});
                }
            } else if (!scalarsEqual(first, second)) {
                return false;
            }
        }
        return true;
    }

    private static boolean equalsMap(Map<?, ?> first, Map<?, ?> second, boolean orderedKeys, Map<Object, Set<Object>> compared, Deque<Object[]> pending) {
        if (first.size() != second.size()) return false;
        // A pair met again has had its keys read already: a non-text key would have ended the whole comparison.
        if (!isFirstComparison(compared, first, second)) return true;
        if (!hasTextKeys(first) || !hasTextKeys(second)) return false;
        if (orderedKeys) {
            final Iterator<? extends Map.Entry<?, ?>> others = second.entrySet().iterator();
            for (Map.Entry<?, ?> entry : first.entrySet()) {
                final Map.Entry<?, ?> other = others.next();
                if (!entry.getKey().equals(other.getKey())) return false;
                pending.push(new Object[]{entry.getValue(), other.getValue()});
            }
            return true;
        }
        final Map<String, Object> mine = byText(first);
        final Map<String, Object> others = byText(second);
        if (mine == null || others == null) return false;
        for (Map.Entry<String, Object> entry : mine.entrySet()) {
            if (!others.containsKey(entry.getKey())) return false;
            pending.push(new Object[]{entry.getValue(), others.get(entry.getKey())});
        }
        return true;
    }

    /**
     * The entries of a map of text keys, looked up by their text. The lookup of the map itself belongs to the data: an {@link IdentityHashMap} looks a key up
     * by its identity, a sorted map by its comparator, so it could miss a key of the same text or find a key of another one. A map that holds one text under
     * two keys, which an {@link IdentityHashMap} can, is no object of JSON, and equal to no other map: the view is then {@code null}.
     */
    private static Map<String, Object> byText(Map<?, ?> map) {
        final Map<String, Object> view = new HashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            view.put((String) entry.getKey(), entry.getValue());
        }
        return view.size() == map.size() ? view : null;
    }

    /**
     * The hash code that goes with {@link #equalsWritten(Object, Object)}: a number hashes its value without trailing zeros, whatever its Java type, and an
     * object or a list hashes its elements in order. Iterative, like the comparison.
     *
     * <p>
     * Defined for the values of the model only, which {@link #copy(Object, String)} has checked: a value outside the model is hashed by its own
     * {@code hashCode}, and a cyclic value is walked without end, since nothing here remembers the containers already met.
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

    private static boolean isContainer(Object value) {
        return value instanceof Map<?, ?> || value instanceof List<?>;
    }

    /**
     * Two distinct instances of which one at least is not a container: texts and booleans by {@code equals}, numbers of the model by mathematical value, and
     * anything else is equal only to itself, so never here: the caller has already found the two instances distinct. A value outside the model belongs to the
     * data, so its own {@code equals} is never called: it could throw, or recurse deep enough to overflow the stack, and the validation never throws (FR-020).
     */
    private static boolean scalarsEqual(Object first, Object second) {
        if (first instanceof String || first instanceof Boolean) return first.equals(second);
        if (isModelNumber(first) && isModelNumber(second)) return numbersEqual((Number) first, (Number) second);
        return false;
    }

    private static boolean isModelNumber(Object value) {
        return isIntegerNumber(value) || isDecimalNumber(value);
    }

    /**
     * Tells whether every key of a map is a text. A map with another key is outside the model and equal to no other map; checking it first keeps
     * {@code containsKey} away from a key the map refuses: a {@code null} for an immutable map, another type for a sorted one.
     *
     * @param map the map
     * @return {@code true} if every key is a {@link String}
     */
    static boolean hasTextKeys(Map<?, ?> map) {
        for (Object key : map.keySet()) {
            if (!(key instanceof String)) return false;
        }
        return true;
    }

    /**
     * Tells whether a map of text keys holds one text under two keys, which makes it no object of JSON. Only a lookup finer than the equality of the texts can
     * hold them, such as the identity of an {@link IdentityHashMap} or the comparator of a sorted map: the keys of a {@link HashMap}, a {@link LinkedHashMap},
     * a {@link ConcurrentHashMap}, an immutable map of {@link Map#of()} or {@link Map#copyOf(Map)} and a {@link TreeMap} in natural order are never read.
     *
     * @param map a map whose keys are all texts
     * @return {@code true} if two keys of the map have the same text
     */
    static boolean repeatsText(Map<?, ?> map) {
        if (!mayRepeatText(map)) return false;
        final Set<Object> texts = new HashSet<>();
        for (Object key : map.keySet()) {
            if (!texts.add(key)) return true;
        }
        return false;
    }

    /**
     * Tells whether the lookup of a map may hold two keys of the same text, without reading a key: a map of fewer than two entries, or of a class known to look
     * its keys up by their equality ({@link String#equals} and {@link String#compareTo} agree), holds each text once.
     *
     * @param map a map, whose keys are not read
     * @return {@code false} if the map holds each text once, {@code true} if its keys have to be read to know it
     */
    static boolean mayRepeatText(Map<?, ?> map) {
        if (map.size() < 2) return false;
        final Class<?> type = map.getClass();
        if (type == TreeMap.class) return ((TreeMap<?, ?>) map).comparator() != null;
        return !LOOKUP_BY_EQUALS.contains(type);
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
