package re.neotamia.schema;

import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedCollection;
import java.util.SequencedMap;

/**
 * The equality in declaration order of the sequenced collections of the model.
 *
 * <p>
 * The equality of a {@link java.util.LinkedHashMap} or a {@link java.util.LinkedHashSet} ignores the order, but the writer keeps it: two objects with the same
 * properties in another order write another JSON text. The shapes and the document compare their properties, extra names and definitions through here, so that
 * two models are equal exactly when they are written the same way.
 */
final class Ordered {

    private Ordered() {}

    /**
     * Compares two maps entry by entry, in their iteration order.
     *
     * @param left a map
     * @param right a map
     * @return {@code true} if the two maps hold equal entries in the same order
     */
    static boolean equals(SequencedMap<?, ?> left, SequencedMap<?, ?> right) {
        return equals(left.sequencedEntrySet(), right.sequencedEntrySet());
    }

    /**
     * Compares two collections element by element, in their iteration order.
     *
     * @param left a collection
     * @param right a collection
     * @return {@code true} if the two collections hold equal elements in the same order
     */
    static boolean equals(SequencedCollection<?> left, SequencedCollection<?> right) {
        if (left.size() != right.size()) return false;
        final Iterator<?> others = right.iterator();
        for (Object element : left) {
            if (!Objects.equals(element, others.next())) return false;
        }
        return true;
    }

    /**
     * The hash code that goes with {@link #equals(SequencedMap, SequencedMap)}.
     *
     * @param map a map
     * @return a hash code that depends on the order of the entries
     */
    static int hash(SequencedMap<?, ?> map) {
        return hash(map.sequencedEntrySet());
    }

    /**
     * The hash code that goes with {@link #equals(SequencedCollection, SequencedCollection)}.
     *
     * @param collection a collection
     * @return a hash code that depends on the order of the elements
     */
    static int hash(SequencedCollection<?> collection) {
        int hash = 1;
        for (Object element : collection) {
            hash = 31 * hash + (element instanceof Map.Entry<?, ?> entry
                    ? 31 * Objects.hashCode(entry.getKey()) + Objects.hashCode(entry.getValue())
                    : Objects.hashCode(element));
        }
        return hash;
    }

    /**
     * Compares two maps of sequenced collections entry by entry, the collections element by element, all in their iteration order.
     *
     * @param left a map
     * @param right a map
     * @return {@code true} if the two maps hold the same keys in the same order, each with equal elements in the same order
     */
    static boolean equalsNested(SequencedMap<?, ? extends SequencedCollection<?>> left, SequencedMap<?, ? extends SequencedCollection<?>> right) {
        if (!equals(left.sequencedKeySet(), right.sequencedKeySet())) return false;
        final Iterator<? extends SequencedCollection<?>> others = right.sequencedValues().iterator();
        for (SequencedCollection<?> values : left.sequencedValues()) {
            if (!equals(values, others.next())) return false;
        }
        return true;
    }

    /**
     * The hash code that goes with {@link #equalsNested(SequencedMap, SequencedMap)}.
     *
     * @param map a map of sequenced collections
     * @return a hash code that depends on the order of the entries and of their elements
     */
    static int hashNested(SequencedMap<?, ? extends SequencedCollection<?>> map) {
        int hash = 1;
        for (Map.Entry<?, ? extends SequencedCollection<?>> entry : map.entrySet()) {
            hash = 31 * hash + 31 * Objects.hashCode(entry.getKey()) + hash(entry.getValue());
        }
        return hash;
    }
}
