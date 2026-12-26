package re.neotamia.schema;

import re.neotamia.schema.internal.JsonValues;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * An enumeration shape: the expected value is one of the given scalar values.
 *
 * <p>
 * A scalar is a text, a boolean, an integer or a finite decimal. {@code null} is not a value of the enumeration: a shape that accepts {@code null} says so with
 * {@code nullable(true)}. Two values equal in the sense of JSON ({@code 1} and {@code 1.0}) are refused, since one of them would be unreachable.
 */
public final class EnumSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final List<Object> values;

    private EnumSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
        this.values = Collections.unmodifiableList(new ArrayList<>(builder.values));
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
     * The accepted values, in the order they were given.
     *
     * <p>
     * The list is a plain unmodifiable copy, not the strict copy of {@code List.copyOf}: a null query is answered, not refused, so {@code contains(null)} is
     * {@code false}. Matching a datum is the equality of JSON, where {@code 1} equals {@code 1.0}, and {@code contains} does not implement it.
     *
     * @return an unmodifiable list of scalar values
     */
    public List<Object> values() {
        return values;
    }

    /**
     * A builder holding the values of this shape.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        builder.values.addAll(values);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof EnumSchema that)) return false;
        // As written: `1` and `1L` are the same value of the enumeration, `1` and `1.5` are not.
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic) && JsonValues.equalsWritten(values, that.values);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, JsonValues.hashWritten(values));
    }

    @Override
    public String toString() {
        return "EnumSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", values=" + values + '}';
    }

    /**
     * The builder of an enumeration shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, EnumSchema> {

        private final List<Object> values = new ArrayList<>();

        Builder() {}

        Builder value(Object value) {
            values.add(value);
            return this;
        }

        @Override
        public EnumSchema build() {
            throwIfDeferred();
            if (values.isEmpty()) {
                throw new InvalidSchemaException("values", "an enumeration needs at least one value");
            }
            final List<Object> checked = new ArrayList<>(values.size());
            for (Object value : values) {
                if (value == null) {
                    throw new InvalidSchemaException("values", "an enumeration does not contain `null`: use `nullable(true)`");
                }
                if (!isScalar(value)) {
                    throw new InvalidSchemaException("values", "an enumeration only contains scalars, found " + value.getClass().getName());
                }
                if (value instanceof Number number) {
                    JsonValues.requireWritable(number, "values");
                }
                for (Object previous : checked) {
                    if (JsonValues.equalsJson(previous, value)) {
                        throw new InvalidSchemaException("values", "`" + value + "` is given twice, in the sense of JSON equality");
                    }
                }
                checked.add(value);
            }
            return new EnumSchema(this);
        }

        private static boolean isScalar(Object value) {
            return value instanceof String || value instanceof Boolean || JsonValues.isIntegerNumber(value) || JsonValues.isDecimalNumber(value);
        }
    }
}
