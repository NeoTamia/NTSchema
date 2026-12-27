package re.neotamia.schema;

import java.util.Objects;
import java.util.OptionalInt;

/**
 * A dictionary shape: the expected value is a map with text keys, whose values all follow one shape.
 */
public final class MapSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final Schema values;
    private final OptionalInt minEntries;
    private final OptionalInt maxEntries;

    private MapSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
        this.values = builder.values;
        this.minEntries = builder.minEntries;
        this.maxEntries = builder.maxEntries;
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
     * The shape of the values.
     *
     * @return the shape, never {@code null}
     */
    public Schema values() {
        return values;
    }

    /**
     * The minimum number of entries.
     *
     * @return the minimum, or an empty {@link OptionalInt}
     */
    public OptionalInt minEntries() {
        return minEntries;
    }

    /**
     * The maximum number of entries.
     *
     * @return the maximum, or an empty {@link OptionalInt}
     */
    public OptionalInt maxEntries() {
        return maxEntries;
    }

    /**
     * A builder holding the values of this shape.
     *
     * <p>
     * The builder holds the same shape instance as this map for the values: it is not copied. Two shapes derived from one base through {@code toBuilder()}
     * therefore share it, and the writer extracts it as a definition referenced by both, as described in {@link ObjectSchema#toBuilder()}.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder(values);
        builder.copyOf(this);
        builder.minEntries = minEntries;
        builder.maxEntries = maxEntries;
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof MapSchema that)) return false;
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic) && values.equals(that.values)
                && minEntries.equals(that.minEntries) && maxEntries.equals(that.maxEntries);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, values, minEntries, maxEntries);
    }

    @Override
    public String toString() {
        return "MapSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", values=" + values + ", minEntries=" + minEntries
                + ", maxEntries=" + maxEntries + '}';
    }

    /**
     * The builder of a dictionary shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, MapSchema> {

        private Schema values;
        private OptionalInt minEntries = OptionalInt.empty();
        private OptionalInt maxEntries = OptionalInt.empty();

        Builder(Schema values) {
            this.values = values;
        }

        /**
         * A builder of a dictionary whose values come from a builder, the error of which is located under {@code values.}.
         *
         * <p>
         * The error is deferred to the {@code build()} of this builder, for the reason given by {@link ArraySchema.Builder#nested(SchemaBuilder, String)}: the
         * place the dictionary holds in the model has to prefix it.
         *
         * @param values the builder of the shape of the values
         * @param prefix the place of the values in the model
         * @return the builder
         */
        static Builder nested(SchemaBuilder<?, ?> values, String prefix) {
            final Builder builder = new Builder(null);
            try {
                builder.values = values.build();
            } catch (InvalidSchemaException e) {
                builder.defer("values", prefix + e.location(), e.reason());
            }
            return builder;
        }

        /**
         * Sets the minimum number of entries.
         *
         * @param count the minimum, zero or more
         * @return this builder
         */
        public Builder minEntries(int count) {
            this.minEntries = OptionalInt.of(count);
            return this;
        }

        /**
         * Sets the maximum number of entries.
         *
         * @param count the maximum, zero or more
         * @return this builder
         */
        public Builder maxEntries(int count) {
            this.maxEntries = OptionalInt.of(count);
            return this;
        }

        @Override
        public MapSchema build() {
            throwIfDeferred();
            if (minEntries.isPresent() && minEntries.getAsInt() < 0) {
                throw new InvalidSchemaException("minEntries", "the minimum size must be zero or more");
            }
            if (maxEntries.isPresent() && maxEntries.getAsInt() < 0) {
                throw new InvalidSchemaException("maxEntries", "the maximum size must be zero or more");
            }
            if (minEntries.isPresent() && maxEntries.isPresent() && minEntries.getAsInt() > maxEntries.getAsInt()) {
                throw new InvalidSchemaException("minEntries",
                        "the minimum size (" + minEntries.getAsInt() + ") is greater than the maximum size (" + maxEntries.getAsInt() + ")");
            }
            return new MapSchema(this);
        }
    }
}
