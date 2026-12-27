package re.neotamia.schema;

import java.util.Objects;

/**
 * A reference to a named definition of the document.
 *
 * <p>
 * The name follows the syntax {@code [A-Za-z0-9._-]+}: it needs neither a JSON Pointer escape nor a URI encoding, which keeps the written reference readable by
 * every editor. The existence of the definition is checked by the document, not by the shape.
 */
public final class RefSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final String name;

    private RefSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.name = builder.name;
    }

    @Override
    public Metadata metadata() {
        return metadata;
    }

    @Override
    public boolean nullable() {
        return nullable;
    }

    /**
     * A reference carries no logic: a reference with an assertion beside it is {@code allOf(ref, shape)} on another shape (research.md R2).
     *
     * @return {@link Logic#empty()}
     */
    @Override
    public Logic logic() {
        return Logic.empty();
    }

    /**
     * The name of the definition this shape refers to.
     *
     * @return the name
     */
    public String name() {
        return name;
    }

    /**
     * A builder holding the values of this shape.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder(name);
        builder.copyOf(this);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof RefSchema that)) return false;
        return nullable == that.nullable && metadata.equals(that.metadata) && name.equals(that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, nullable, name);
    }

    @Override
    public String toString() {
        return "RefSchema{metadata=" + metadata + ", nullable=" + nullable + ", name=" + name + '}';
    }

    /**
     * The builder of a reference.
     */
    public static final class Builder extends SchemaBuilder<Builder, RefSchema> {

        private final String name;

        Builder(String name) {
            this.name = name;
        }

        @Override
        public RefSchema build() {
            throwIfDeferred();
            final String logic = buildLogic().firstKeyword();
            if (logic != null) {
                throw new InvalidSchemaException(logic, "a reference carries no logic: write allOf(ref, shape) on another shape");
            }
            if (!SchemaDocument.isValidDefinitionName(name)) {
                throw new InvalidSchemaException("name", "the name of a definition is `[A-Za-z0-9._-]+`, found `" + name + "`");
            }
            return new RefSchema(this);
        }
    }
}
