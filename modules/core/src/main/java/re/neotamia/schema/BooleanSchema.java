package re.neotamia.schema;

import java.util.Objects;

/**
 * A boolean shape: the expected value is a {@link Boolean}.
 */
public final class BooleanSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;

    private BooleanSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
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
     * A builder holding the values of this shape.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof BooleanSchema that)) return false;
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable);
    }

    @Override
    public String toString() {
        return "BooleanSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + '}';
    }

    /**
     * The builder of a boolean shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, BooleanSchema> {

        Builder() {}

        @Override
        public BooleanSchema build() {
            throwIfDeferred();
            return new BooleanSchema(this);
        }
    }
}
