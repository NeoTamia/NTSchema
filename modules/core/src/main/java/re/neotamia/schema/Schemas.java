package re.neotamia.schema;

import java.util.Collection;
import java.util.Objects;

/**
 * The entry point of the model: one factory per shape.
 *
 * <p>
 * A shape is described with the builder a factory returns and frozen by its {@code build()}:
 *
 * <pre>{@code
 * SchemaDocument document = SchemaDocument.builder()
 *         .define("Server",
 *                 Schemas.object().property("host", Schemas.string().minLength(1).description("Host name")).property("port",
 *                         Schemas.integer().range(1, 65535).defaultValue(25565)))
 *         .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server")))).build();
 * }</pre>
 */
public final class Schemas {

    private Schemas() {}

    /**
     * Builds a nested shape and puts its location under the place it holds in the model.
     *
     * <p>
     * The builders build a shape as soon as it is handed to them, so an error inside a property, the items of a list or the values of a dictionary would
     * otherwise report the keyword alone ({@code minimum}) instead of the path of the shape ({@code definitions.Server.properties.port.minimum}).
     *
     * @param builder the builder of the nested shape, never {@code null}
     * @param prefix the place of the shape in the model, for example {@code properties.port.} or {@code items.}
     * @return the built shape
     * @throws InvalidSchemaException if the nested shape is inconsistent, located under the prefix
     */
    static Schema buildPrefixed(SchemaBuilder<?, ?> builder, String prefix) {
        try {
            return builder.build();
        } catch (InvalidSchemaException e) {
            throw new InvalidSchemaException(prefix + e.location(), e.reason());
        }
    }

    /**
     * A text shape.
     *
     * @return a new builder
     */
    public static StringSchema.Builder string() {
        return new StringSchema.Builder();
    }

    /**
     * An integer shape, with bounds exact beyond 64 bits.
     *
     * @return a new builder
     */
    public static IntegerSchema.Builder integer() {
        return new IntegerSchema.Builder();
    }

    /**
     * A decimal shape, with bounds exact beyond 64 bits.
     *
     * @return a new builder
     */
    public static NumberSchema.Builder number() {
        return new NumberSchema.Builder();
    }

    /**
     * A boolean shape.
     *
     * @return a new builder
     */
    public static BooleanSchema.Builder bool() {
        return new BooleanSchema.Builder();
    }

    /**
     * A null shape: the only accepted value is {@code null}.
     *
     * @return a new builder
     */
    public static NullSchema.Builder nul() {
        return new NullSchema.Builder();
    }

    /**
     * A constant: one JSON value, containers included, matched under the JSON equality ({@code 1} equals {@code 1.0}), written {@code const}.
     *
     * @param value the value, a value of the generic model other than {@code null}; deep-copied when the shape is built
     * @return a new builder
     */
    public static ConstSchema.Builder constant(Object value) {
        return new ConstSchema.Builder(value);
    }

    /**
     * An enumeration of scalar values.
     *
     * @param values the accepted values, at least one, no duplicate, no {@code null}
     * @return a new builder
     */
    public static EnumSchema.Builder enumOf(Object... values) {
        final EnumSchema.Builder builder = new EnumSchema.Builder();
        Objects.requireNonNull(values, "The values must not be null.");
        for (Object value : values) {
            builder.value(value);
        }
        return builder;
    }

    /**
     * An enumeration of scalar values.
     *
     * @param values the accepted values, at least one, no duplicate, no {@code null}
     * @return a new builder
     */
    public static EnumSchema.Builder enumOf(Collection<?> values) {
        Objects.requireNonNull(values, "The values must not be null.");
        return enumOf(values.toArray());
    }

    /**
     * An object shape, closed by default: an undeclared key is refused.
     *
     * @return a new builder
     */
    public static ObjectSchema.Builder object() {
        return new ObjectSchema.Builder();
    }

    /**
     * A list shape.
     *
     * @param items the shape of the items, never {@code null}
     * @return a new builder
     */
    public static ArraySchema.Builder list(Schema items) {
        return new ArraySchema.Builder(Objects.requireNonNull(items, "The shape of the items must not be null."));
    }

    /**
     * A list shape, the shape of the items being built now.
     *
     * @param items the builder of the shape of the items, never {@code null}
     * @return a new builder
     */
    public static ArraySchema.Builder list(SchemaBuilder<?, ?> items) {
        return ArraySchema.Builder.nested(Objects.requireNonNull(items, "The shape of the items must not be null."), "items.");
    }

    /**
     * A set shape: a list whose items are unique.
     *
     * @param items the shape of the items, never {@code null}
     * @return a new builder
     */
    public static ArraySchema.Builder set(Schema items) {
        return list(items).unique(true);
    }

    /**
     * A set shape, the shape of the items being built now.
     *
     * @param items the builder of the shape of the items, never {@code null}
     * @return a new builder
     */
    public static ArraySchema.Builder set(SchemaBuilder<?, ?> items) {
        return list(items).unique(true);
    }

    /**
     * A tuple shape: a list of exactly the given shapes, in that order.
     *
     * @param items the shapes of the items, at least one and none of them {@code null}
     * @return a new builder
     */
    public static TupleSchema.Builder tuple(Schema... items) {
        Objects.requireNonNull(items, "The shapes of the items must not be null.");
        final TupleSchema.Builder builder = new TupleSchema.Builder();
        for (Schema item : items) {
            builder.item(item);
        }
        return builder;
    }

    /**
     * A dictionary shape: an object whose keys are texts and whose values follow one shape.
     *
     * @param values the shape of the values, never {@code null}
     * @return a new builder
     */
    public static MapSchema.Builder map(Schema values) {
        return new MapSchema.Builder(Objects.requireNonNull(values, "The shape of the values must not be null."));
    }

    /**
     * A dictionary shape, the shape of the values being built now.
     *
     * @param values the builder of the shape of the values, never {@code null}
     * @return a new builder
     */
    public static MapSchema.Builder map(SchemaBuilder<?, ?> values) {
        return MapSchema.Builder.nested(Objects.requireNonNull(values, "The shape of the values must not be null."), "values.");
    }

    /**
     * A free shape: any generic value, {@code null} included.
     *
     * @return a new builder
     */
    public static AnySchema.Builder any() {
        return new AnySchema.Builder();
    }

    /**
     * A reference to a named definition of the document.
     *
     * @param definitionName the name of the definition, never {@code null}
     * @return a new builder
     */
    public static RefSchema.Builder ref(String definitionName) {
        return new RefSchema.Builder(Objects.requireNonNull(definitionName, "The name of the definition must not be null."));
    }
}
