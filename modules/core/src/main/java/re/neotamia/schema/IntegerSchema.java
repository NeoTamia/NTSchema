package re.neotamia.schema;

import re.neotamia.schema.internal.JsonValues;

import java.math.BigInteger;
import java.util.Objects;
import java.util.Optional;

/**
 * An integer shape: the expected value is a whole number, with exact bounds beyond 64 bits.
 */
public final class IntegerSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final Optional<BigInteger> minimum;
    private final Optional<BigInteger> maximum;
    private final Optional<BigInteger> exclusiveMinimum;
    private final Optional<BigInteger> exclusiveMaximum;
    private final Optional<BigInteger> multipleOf;

    private IntegerSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
        this.minimum = Optional.ofNullable(builder.minimum);
        this.maximum = Optional.ofNullable(builder.maximum);
        this.exclusiveMinimum = Optional.ofNullable(builder.exclusiveMinimum);
        this.exclusiveMaximum = Optional.ofNullable(builder.exclusiveMaximum);
        this.multipleOf = Optional.ofNullable(builder.multipleOf);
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
     * The inclusive lower bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigInteger> minimum() {
        return minimum;
    }

    /**
     * The inclusive upper bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigInteger> maximum() {
        return maximum;
    }

    /**
     * The exclusive lower bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigInteger> exclusiveMinimum() {
        return exclusiveMinimum;
    }

    /**
     * The exclusive upper bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigInteger> exclusiveMaximum() {
        return exclusiveMaximum;
    }

    /**
     * The positive value the number must be a multiple of.
     *
     * @return the multiple, or an empty {@link Optional}
     */
    public Optional<BigInteger> multipleOf() {
        return multipleOf;
    }

    /**
     * A builder holding the values of this shape.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        builder.minimum = minimum.orElse(null);
        builder.maximum = maximum.orElse(null);
        builder.exclusiveMinimum = exclusiveMinimum.orElse(null);
        builder.exclusiveMaximum = exclusiveMaximum.orElse(null);
        builder.multipleOf = multipleOf.orElse(null);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof IntegerSchema that)) return false;
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic) && minimum.equals(that.minimum)
                && maximum.equals(that.maximum) && exclusiveMinimum.equals(that.exclusiveMinimum) && exclusiveMaximum.equals(that.exclusiveMaximum)
                && multipleOf.equals(that.multipleOf);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, minimum, maximum, exclusiveMinimum, exclusiveMaximum, multipleOf);
    }

    @Override
    public String toString() {
        return "IntegerSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", minimum=" + minimum + ", maximum=" + maximum
                + ", exclusiveMinimum=" + exclusiveMinimum + ", exclusiveMaximum=" + exclusiveMaximum + ", multipleOf=" + multipleOf + '}';
    }

    /**
     * The builder of an integer shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, IntegerSchema> {

        private BigInteger minimum;
        private BigInteger maximum;
        private BigInteger exclusiveMinimum;
        private BigInteger exclusiveMaximum;
        private BigInteger multipleOf;

        Builder() {}

        /**
         * Sets the inclusive lower bound.
         *
         * @param value the bound
         * @return this builder
         */
        public Builder minimum(long value) {
            this.minimum = BigInteger.valueOf(value);
            return this;
        }

        /**
         * Sets the inclusive lower bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder minimum(BigInteger value) {
            this.minimum = Objects.requireNonNull(value, "The bound must not be null.");
            return this;
        }

        /**
         * Sets the inclusive upper bound.
         *
         * @param value the bound
         * @return this builder
         */
        public Builder maximum(long value) {
            this.maximum = BigInteger.valueOf(value);
            return this;
        }

        /**
         * Sets the inclusive upper bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder maximum(BigInteger value) {
            this.maximum = Objects.requireNonNull(value, "The bound must not be null.");
            return this;
        }

        /**
         * Sets the exclusive lower bound.
         *
         * @param value the bound
         * @return this builder
         */
        public Builder exclusiveMinimum(long value) {
            this.exclusiveMinimum = BigInteger.valueOf(value);
            return this;
        }

        /**
         * Sets the exclusive lower bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder exclusiveMinimum(BigInteger value) {
            this.exclusiveMinimum = Objects.requireNonNull(value, "The bound must not be null.");
            return this;
        }

        /**
         * Sets the exclusive upper bound.
         *
         * @param value the bound
         * @return this builder
         */
        public Builder exclusiveMaximum(long value) {
            this.exclusiveMaximum = BigInteger.valueOf(value);
            return this;
        }

        /**
         * Sets the exclusive upper bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder exclusiveMaximum(BigInteger value) {
            this.exclusiveMaximum = Objects.requireNonNull(value, "The bound must not be null.");
            return this;
        }

        /**
         * Sets inclusive bounds.
         *
         * @param min the inclusive lower bound
         * @param max the inclusive upper bound
         * @return this builder
         */
        public Builder range(long min, long max) {
            return minimum(min).maximum(max);
        }

        /**
         * Sets the positive value the number must be a multiple of.
         *
         * @param value the multiple
         * @return this builder
         */
        public Builder multipleOf(long value) {
            this.multipleOf = BigInteger.valueOf(value);
            return this;
        }

        /**
         * Sets the positive value the number must be a multiple of.
         *
         * @param value the multiple, never {@code null}
         * @return this builder
         */
        public Builder multipleOf(BigInteger value) {
            this.multipleOf = Objects.requireNonNull(value, "The multiple must not be null.");
            return this;
        }

        private static void requireWritable(BigInteger value, String location) {
            if (value != null) JsonValues.requireWritable(value, location);
        }

        @Override
        public IntegerSchema build() {
            throwIfDeferred();
            // First, so that no message below renders a number too long to write.
            requireWritable(minimum, "minimum");
            requireWritable(maximum, "maximum");
            requireWritable(exclusiveMinimum, "exclusiveMinimum");
            requireWritable(exclusiveMaximum, "exclusiveMaximum");
            requireWritable(multipleOf, "multipleOf");
            if (multipleOf != null && multipleOf.signum() <= 0) {
                throw new InvalidSchemaException("multipleOf", "the multiple must be greater than zero: " + multipleOf);
            }
            BigInteger low = null;
            boolean lowInclusive = true;
            if (minimum != null) {
                low = minimum;
                lowInclusive = true;
            }
            if (exclusiveMinimum != null) {
                final int order = low == null ? 1 : exclusiveMinimum.compareTo(low);
                if (order > 0) {
                    low = exclusiveMinimum;
                    lowInclusive = false;
                } else if (order == 0) {
                    lowInclusive = false;
                }
            }
            BigInteger high = null;
            boolean highInclusive = true;
            if (maximum != null) {
                high = maximum;
                highInclusive = true;
            }
            if (exclusiveMaximum != null) {
                final int order = high == null ? -1 : exclusiveMaximum.compareTo(high);
                if (order < 0) {
                    high = exclusiveMaximum;
                    highInclusive = false;
                } else if (order == 0) {
                    highInclusive = false;
                }
            }
            if (low != null && high != null) {
                final int order = low.compareTo(high);
                if (order > 0) {
                    throw new InvalidSchemaException("minimum", "the interval is empty: " + low + " is greater than " + high);
                }
                if (order == 0 && !(lowInclusive && highInclusive)) {
                    throw new InvalidSchemaException("minimum", "the interval is empty: " + low + " is the only candidate and it is excluded");
                }
                if (!lowInclusive && !highInclusive && high.subtract(low).compareTo(BigInteger.TWO) < 0) {
                    throw new InvalidSchemaException("exclusiveMinimum", "the interval is empty: there is no integer between " + low + " and " + high);
                }
            }
            return new IntegerSchema(this);
        }
    }
}
