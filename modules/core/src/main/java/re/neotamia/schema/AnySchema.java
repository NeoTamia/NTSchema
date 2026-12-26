package re.neotamia.schema;

import java.util.Objects;

/**
 * A free shape: any generic value is accepted, {@code null} included.
 */
public final class AnySchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;

    private AnySchema(Builder builder) {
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
        return true;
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
        if (!(other instanceof AnySchema that)) return false;
        return metadata.equals(that.metadata) && logic.equals(that.logic);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic);
    }

    @Override
    public String toString() {
        return "AnySchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + '}';
    }

    /**
     * The builder of a free shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, AnySchema> {

        Builder() {}

        @Override
        public AnySchema build() {
            throwIfDeferred();
            return new AnySchema(this);
        }
    }
}
