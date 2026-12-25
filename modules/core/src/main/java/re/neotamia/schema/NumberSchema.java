package re.neotamia.schema;

import re.neotamia.schema.internal.JsonValues;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;

/**
 * A decimal shape: the expected value is a number, with exact bounds beyond the precision of a {@code double}.
 */
public final class NumberSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final Optional<BigDecimal> minimum;
    private final Optional<BigDecimal> maximum;
    private final Optional<BigDecimal> exclusiveMinimum;
    private final Optional<BigDecimal> exclusiveMaximum;
    private final Optional<BigDecimal> multipleOf;

    private NumberSchema(Builder builder) {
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
    public Optional<BigDecimal> minimum() {
        return minimum;
    }

    /**
     * The inclusive upper bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigDecimal> maximum() {
        return maximum;
    }

    /**
     * The exclusive lower bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigDecimal> exclusiveMinimum() {
        return exclusiveMinimum;
    }

    /**
     * The exclusive upper bound.
     *
     * @return the bound, or an empty {@link Optional}
     */
    public Optional<BigDecimal> exclusiveMaximum() {
        return exclusiveMaximum;
    }

    /**
     * The positive value the number must be a multiple of.
     *
     * @return the multiple, or an empty {@link Optional}
     */
    public Optional<BigDecimal> multipleOf() {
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
        if (!(other instanceof NumberSchema that)) return false;
        // By value and not by `BigDecimal.equals`, which compares the scale: `1.0` and `1` are both written `1`.
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic) && same(minimum, that.minimum)
                && same(maximum, that.maximum) && same(exclusiveMinimum, that.exclusiveMinimum) && same(exclusiveMaximum, that.exclusiveMaximum)
                && same(multipleOf, that.multipleOf);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, hash(minimum), hash(maximum), hash(exclusiveMinimum), hash(exclusiveMaximum), hash(multipleOf));
    }

    private static boolean same(Optional<BigDecimal> left, Optional<BigDecimal> right) {
        return JsonValues.equalsWritten(left.orElse(null), right.orElse(null));
    }

    private static int hash(Optional<BigDecimal> value) {
        return JsonValues.hashWritten(value.orElse(null));
    }

    @Override
    public String toString() {
        return "NumberSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", minimum=" + minimum + ", maximum=" + maximum
                + ", exclusiveMinimum=" + exclusiveMinimum + ", exclusiveMaximum=" + exclusiveMaximum + ", multipleOf=" + multipleOf + '}';
    }

    /**
     * The builder of a decimal shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, NumberSchema> {

        private BigDecimal minimum;
        private BigDecimal maximum;
        private BigDecimal exclusiveMinimum;
        private BigDecimal exclusiveMaximum;
        private BigDecimal multipleOf;

        Builder() {}

        /**
         * Sets the inclusive lower bound.
         *
         * <p>
         * A {@code float} argument is widened to its {@code double} value, so {@code 0.3f} becomes {@code 0.30000001192092896}: pass a {@code double} literal
         * or a {@link BigDecimal} for an exact decimal.
         *
         * @param value the bound, finite
         * @return this builder
         */
        public Builder minimum(double value) {
            this.minimum = decimal(value, "minimum");
            return this;
        }

        /**
         * Sets the inclusive lower bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder minimum(BigDecimal value) {
            this.minimum = Objects.requireNonNull(value, "The bound must not be null.");
            clearDeferred("minimum");
            return this;
        }

        /**
         * Sets the inclusive upper bound.
         *
         * <p>
         * A {@code float} argument is widened to its {@code double} value, so {@code 0.3f} becomes {@code 0.30000001192092896}: pass a {@code double} literal
         * or a {@link BigDecimal} for an exact decimal.
         *
         * @param value the bound, finite
         * @return this builder
         */
        public Builder maximum(double value) {
            this.maximum = decimal(value, "maximum");
            return this;
        }

        /**
         * Sets the inclusive upper bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder maximum(BigDecimal value) {
            this.maximum = Objects.requireNonNull(value, "The bound must not be null.");
            clearDeferred("maximum");
            return this;
        }

        /**
         * Sets the exclusive lower bound.
         *
         * <p>
         * A {@code float} argument is widened to its {@code double} value, so {@code 0.3f} becomes {@code 0.30000001192092896}: pass a {@code double} literal
         * or a {@link BigDecimal} for an exact decimal.
         *
         * @param value the bound, finite
         * @return this builder
         */
        public Builder exclusiveMinimum(double value) {
            this.exclusiveMinimum = decimal(value, "exclusiveMinimum");
            return this;
        }

        /**
         * Sets the exclusive lower bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder exclusiveMinimum(BigDecimal value) {
            this.exclusiveMinimum = Objects.requireNonNull(value, "The bound must not be null.");
            clearDeferred("exclusiveMinimum");
            return this;
        }

        /**
         * Sets the exclusive upper bound.
         *
         * <p>
         * A {@code float} argument is widened to its {@code double} value, so {@code 0.3f} becomes {@code 0.30000001192092896}: pass a {@code double} literal
         * or a {@link BigDecimal} for an exact decimal.
         *
         * @param value the bound, finite
         * @return this builder
         */
        public Builder exclusiveMaximum(double value) {
            this.exclusiveMaximum = decimal(value, "exclusiveMaximum");
            return this;
        }

        /**
         * Sets the exclusive upper bound.
         *
         * @param value the bound, never {@code null}
         * @return this builder
         */
        public Builder exclusiveMaximum(BigDecimal value) {
            this.exclusiveMaximum = Objects.requireNonNull(value, "The bound must not be null.");
            clearDeferred("exclusiveMaximum");
            return this;
        }

        /**
         * Sets inclusive bounds.
         *
         * <p>
         * A {@code float} argument is widened to its {@code double} value, so {@code 0.3f} becomes {@code 0.30000001192092896}: pass a {@code double} literal
         * or a {@link BigDecimal} for an exact decimal.
         *
         * @param min the inclusive lower bound, finite
         * @param max the inclusive upper bound, finite
         * @return this builder
         */
        public Builder range(double min, double max) {
            return minimum(min).maximum(max);
        }

        /**
         * Sets the positive value the number must be a multiple of.
         *
         * <p>
         * A {@code float} argument is widened to its {@code double} value, so {@code 0.3f} becomes {@code 0.30000001192092896}: pass a {@code double} literal
         * or a {@link BigDecimal} for an exact decimal.
         *
         * @param value the multiple, finite
         * @return this builder
         */
        public Builder multipleOf(double value) {
            this.multipleOf = decimal(value, "multipleOf");
            return this;
        }

        /**
         * Sets the positive value the number must be a multiple of.
         *
         * @param value the multiple, never {@code null}
         * @return this builder
         */
        public Builder multipleOf(BigDecimal value) {
            this.multipleOf = Objects.requireNonNull(value, "The multiple must not be null.");
            clearDeferred("multipleOf");
            return this;
        }

        private static void requireWritable(BigDecimal value, String location) {
            if (value != null) JsonValues.requireWritable(value, location);
        }

        private BigDecimal decimal(double value, String location) {
            // Keyed by the setter: the last call of `minimum` wins, so a valid one withdraws the error of
            // an earlier `minimum(Double.NaN)`.
            if (!Double.isFinite(value)) {
                defer(location, location, "`" + value + "` is not a number of the generic model");
                return null;
            }
            clearDeferred(location);
            return JsonValues.toBigDecimal(value);
        }

        @Override
        public NumberSchema build() {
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
            BigDecimal low = null;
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
            BigDecimal high = null;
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
            }
            return new NumberSchema(this);
        }
    }
}
