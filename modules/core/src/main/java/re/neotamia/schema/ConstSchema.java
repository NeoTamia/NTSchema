package re.neotamia.schema;

import java.util.Objects;
import re.neotamia.schema.internal.JsonValues;

/**
 * A constant: the expected value is one JSON value, written {@code const} (research.md R3).
 *
 * <p>
 * The value is any value of the generic model but {@code null}, containers included, and a datum matches it under the JSON equality: {@code 1} equals
 * {@code 1.0}, two objects are equal whatever the order of their keys. Another value is a {@code not-in-enum} anomaly. A constant never accepts {@code null}:
 * {@link Schemas#nul()} is the shape of {@code null}, and {@code enumOf(value).nullable(true)} accepts both.
 */
public final class ConstSchema implements Schema {

    private final Metadata metadata;
    private final Logic logic;
    private final Object value;

    private ConstSchema(Builder builder, Object value) {
        this.metadata = builder.buildMetadata();
        this.logic = builder.buildLogic();
        this.value = value;
    }

    @Override
    public Metadata metadata() {
        return metadata;
    }

    /**
     * A constant never accepts {@code null}.
     *
     * @return {@code false}
     */
    @Override
    public boolean nullable() {
        return false;
    }

    @Override
    public Logic logic() {
        return logic;
    }

    /**
     * The value of the constant.
     *
     * @return a JSON value, never {@code null}, deeply unmodifiable
     */
    public Object value() {
        return value;
    }

    /**
     * A builder holding the values of this shape.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder(value);
        builder.copyOf(this);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof ConstSchema that)) return false;
        // As written: `1` and `1L` are the same constant, `1` and `1.5` are not.
        return metadata.equals(that.metadata) && logic.equals(that.logic) && JsonValues.equalsWritten(value, that.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, JsonValues.hashWritten(value));
    }

    @Override
    public String toString() {
        return "ConstSchema{metadata=" + metadata + ", logic=" + logic + ", value=" + value + '}';
    }

    /**
     * The builder of a constant.
     */
    public static final class Builder extends SchemaBuilder<Builder, ConstSchema> {

        private final Object value;

        Builder(Object value) {
            this.value = value;
        }

        @Override
        public ConstSchema build() {
            throwIfDeferred();
            if (value == null) {
                throw new InvalidSchemaException("const", "a constant is a JSON value other than null: nul() is the shape of null");
            }
            if (isNullable()) {
                throw new InvalidSchemaException("nullable", "a constant does not accept null: enumOf(value).nullable(true) accepts the value and null");
            }
            return new ConstSchema(this, JsonValues.copy(value, "const"));
        }
    }
}
