package re.neotamia.schema;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * A list shape: the expected value is a {@link java.util.List} whose items follow one shape.
 *
 * <p>
 * With {@code unique(true)} the shape describes a set: two items equal in the sense of JSON are refused.
 */
public final class ArraySchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final Schema items;
    private final boolean unique;
    private final OptionalInt minItems;
    private final OptionalInt maxItems;

    private ArraySchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
        this.items = builder.items;
        this.unique = builder.unique;
        this.minItems = builder.minItems;
        this.maxItems = builder.maxItems;
    }

    @Override
    public Metadata metadata() {
        return metadata;
    }

    @Override
    public boolean nullable() {
        return nullable;
    }

    @Override
    public Logic logic() {
        return logic;
    }

    /**
     * The shape of the items.
     *
     * @return the shape, never {@code null}
     */
    public Schema items() {
        return items;
    }

    /**
     * Tells whether the items must be unique, which makes the shape a set.
     *
     * @return {@code true} for a set
     */
    public boolean unique() {
        return unique;
    }

    /**
     * The minimum number of items.
     *
     * @return the minimum, or an empty {@link OptionalInt}
     */
    public OptionalInt minItems() {
        return minItems;
    }

    /**
     * The maximum number of items.
     *
     * @return the maximum, or an empty {@link OptionalInt}
     */
    public OptionalInt maxItems() {
        return maxItems;
    }

    /**
     * A builder holding the values of this shape.
     *
     * <p>
     * The builder holds the same shape instance as this array for the items: it is not copied. Two shapes derived from one base through {@code toBuilder()}
     * therefore share it, and the writer extracts it as a definition referenced by both, as described in {@link ObjectSchema#toBuilder()}.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder(items);
        builder.copyOf(this);
        builder.unique = unique;
        builder.minItems = minItems;
        builder.maxItems = maxItems;
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ArraySchema that)) return false;
        return nullable == that.nullable && unique == that.unique && metadata.equals(that.metadata) && logic.equals(that.logic) && items.equals(that.items)
                && minItems.equals(that.minItems) && maxItems.equals(that.maxItems);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, items, unique, minItems, maxItems);
    }

    @Override
    public String toString() {
        return "ArraySchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", items=" + items + ", unique=" + unique + ", minItems="
                + minItems + ", maxItems=" + maxItems + '}';
    }

    /**
     * The builder of a list shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, ArraySchema> {

        private Schema items;
        private boolean unique;
        private OptionalInt minItems = OptionalInt.empty();
        private OptionalInt maxItems = OptionalInt.empty();

        Builder(Schema items) {
            this.items = items;
        }

        /**
         * A builder of a list whose items come from a builder, the error of which is located under {@code items.}.
         *
         * <p>
         * The error is deferred to the {@code build()} of this builder, and not thrown here, so that the place the list itself holds in the model can prefix
         * it: an invalid item of {@code servers} is located {@code properties.servers.items.minLength}, not {@code items.minLength}.
         *
         * @param items the builder of the shape of the items
         * @param prefix the place of the items in the model
         * @return the builder
         */
        static Builder nested(SchemaBuilder<?, ?> items, String prefix) {
            final Builder builder = new Builder(null);
            try {
                builder.items = items.build();
            } catch (InvalidSchemaException e) {
                builder.defer("items", prefix + e.location(), e.reason());
            }
            return builder;
        }

        /**
         * Decides whether the items must be unique.
         *
         * @param unique {@code true} for a set
         * @return this builder
         */
        public Builder unique(boolean unique) {
            this.unique = unique;
            return this;
        }

        /**
         * Sets the minimum number of items.
         *
         * @param count the minimum, zero or more
         * @return this builder
         */
        public Builder minItems(int count) {
            this.minItems = OptionalInt.of(count);
            return this;
        }

        /**
         * Sets the maximum number of items.
         *
         * @param count the maximum, zero or more
         * @return this builder
         */
        public Builder maxItems(int count) {
            this.maxItems = OptionalInt.of(count);
            return this;
        }

        @Override
        public ArraySchema build() {
            throwIfDeferred();
            if (minItems.isPresent() && minItems.getAsInt() < 0) {
                throw new InvalidSchemaException("minItems", "the minimum size must be zero or more");
            }
            if (maxItems.isPresent() && maxItems.getAsInt() < 0) {
                throw new InvalidSchemaException("maxItems", "the maximum size must be zero or more");
            }
            if (minItems.isPresent() && maxItems.isPresent() && minItems.getAsInt() > maxItems.getAsInt()) {
                throw new InvalidSchemaException("minItems",
                        "the minimum size (" + minItems.getAsInt() + ") is greater than the maximum size (" + maxItems.getAsInt() + ")");
            }
            return new ArraySchema(this);
        }
    }
}
