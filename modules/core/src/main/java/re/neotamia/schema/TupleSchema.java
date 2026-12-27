package re.neotamia.schema;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A tuple shape: the expected value is a list of exactly the given shapes, in that order.
 */
public final class TupleSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final Logic logic;
    private final List<Schema> items;

    private TupleSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.logic = builder.buildLogic();
        // `item` refuses `null` and nothing queries the shapes with one, so the strict copy applies:
        // the values of an enumeration are queried with data, which may be a null.
        this.items = List.copyOf(builder.items);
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
     * The shapes of the items, in order.
     *
     * @return an unmodifiable list of shapes
     */
    public List<Schema> items() {
        return items;
    }

    /**
     * A builder holding the values of this shape.
     *
     * <p>
     * The builder holds the same shape instances as this tuple for the items: they are not copied. Two shapes derived from one base through {@code toBuilder()}
     * therefore share them, and the writer extracts a shared one as a definition referenced by both, as described in {@link ObjectSchema#toBuilder()}.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        builder.items.addAll(items);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TupleSchema that)) return false;
        return nullable == that.nullable && metadata.equals(that.metadata) && logic.equals(that.logic) && items.equals(that.items);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, logic, nullable, items);
    }

    @Override
    public String toString() {
        return "TupleSchema{metadata=" + metadata + ", nullable=" + nullable + ", logic=" + logic + ", items=" + items + '}';
    }

    /**
     * The builder of a tuple shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, TupleSchema> {

        private final List<Schema> items = new ArrayList<>();

        Builder() {}

        Builder item(Schema schema) {
            Objects.requireNonNull(schema, "The shape of an item must not be null.");
            items.add(schema);
            return this;
        }

        @Override
        public TupleSchema build() {
            throwIfDeferred();
            if (items.isEmpty()) {
                throw new InvalidSchemaException("items", "a tuple needs at least one shape");
            }
            return new TupleSchema(this);
        }
    }
}
