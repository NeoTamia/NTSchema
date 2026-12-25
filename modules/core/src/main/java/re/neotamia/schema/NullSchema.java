package re.neotamia.schema;

import java.util.Objects;

/**
 * A null shape: the only accepted value is {@code null}, and it always accepts it.
 */
public final class NullSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;

    private NullSchema(Builder builder) {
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
        if (!(other instanceof NullSchema that)) return false;
        return metadata.equals(that.metadata) && logic.equals(that.logic);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic);
    }

    @Override
    public String toString() {
        return "NullSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + '}';
    }

    /**
     * The builder of a null shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, NullSchema> {

        Builder() {}

        @Override
        public NullSchema build() {
            throwIfDeferred();
            return new NullSchema(this);
        }
    }
}
