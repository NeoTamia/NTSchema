package re.neotamia.schema.validate;

/**
 * One segment of a {@link Path}: the name of a key of an object, or the index of an item of a list.
 *
 * <p>
 * The two implementations are frozen single-component records: they cannot gain a component without breaking their canonical constructor, and that is exactly
 * what is wanted here.
 */
public sealed interface PathSegment {

    /**
     * A key of an object.
     *
     * @param name the name of the key, never {@code null}
     */
    record Key(String name) implements PathSegment {

        /**
         * Creates the segment.
         *
         * @param name the name of the key, never {@code null}
         */
        public Key {
            if (name == null) throw new NullPointerException("The name of a key must not be null.");
        }
    }

    /**
     * An index of a list.
     *
     * @param index the index, zero or more
     */
    record Index(int index) implements PathSegment {

        /**
         * Creates the segment.
         *
         * @param index the index, zero or more
         */
        public Index {
            if (index < 0) {
                throw new IllegalArgumentException("The index of a segment must be zero or more: " + index + ".");
            }
        }
    }
}
