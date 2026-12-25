package re.neotamia.schema;

import re.neotamia.schema.internal.JsonValues;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;

/**
 * The common base of the builders: the metadata, the {@code nullable} flag, the logic and the self-typed return.
 *
 * <p>
 * A builder is mutable and not thread-safe; the shape it builds is immutable. The values given to a builder are deep-copied when the shape is built, so that
 * modifying a list or a map afterwards does not change the shape. An inconsistent model is refused by {@code build()} with an {@link InvalidSchemaException}
 * that says where the inconsistency is.
 *
 * @param <B> the type of the builder itself, for a fluent API that keeps the concrete type
 * @param <S> the shape this builder builds
 */
public abstract sealed class SchemaBuilder<B extends SchemaBuilder<B, S>, S extends Schema>
        permits StringSchema.Builder, IntegerSchema.Builder, NumberSchema.Builder, BooleanSchema.Builder, NullSchema.Builder, EnumSchema.Builder,
        ObjectSchema.Builder, ArraySchema.Builder, TupleSchema.Builder, MapSchema.Builder, AnySchema.Builder, RefSchema.Builder, ConstSchema.Builder {

    /**
     * The default message of {@link #deprecated()}.
     */
    static final String DEFAULT_DEPRECATION_MESSAGE = "Deprecated.";

    /**
     * The keywords an extension may not use: every keyword of the two dialects, plus the two that NTSchema writes itself.
     *
     * <p>
     * The list is the union of the {@code properties} of the bundled meta-schemas ({@code metaschemas/draft-07/schema.json} and
     * {@code metaschemas/2020-12/**}), so a reserved word of either dialect is refused even where the writer of this version does not emit it yet: an extension
     * that took {@code required} or {@code const} would make the written schema say something else than the model. See {@code contracts/json-schema-output.md}
     * ("Reserved keywords").
     */
    static final Set<String> RESERVED_KEYWORDS = Set.of("$anchor", "$comment", "$defs", "$dynamicAnchor", "$dynamicRef", "$id", "$recursiveAnchor",
            "$recursiveRef", "$ref", "$schema", "$vocabulary", "additionalItems", "additionalProperties", "allOf", "anyOf", "const", "contains",
            "contentEncoding", "contentMediaType", "contentSchema", "default", "definitions", "dependencies", "dependentRequired", "dependentSchemas",
            "deprecated", "deprecationMessage", "description", "else", "enum", "examples", "exclusiveMaximum", "exclusiveMinimum", "format", "if", "items",
            "markdownDescription", "maxContains", "maxItems", "maxLength", "maxProperties", "maximum", "minContains", "minItems", "minLength", "minProperties",
            "minimum", "multipleOf", "not", "oneOf", "pattern", "patternProperties", "prefixItems", "properties", "propertyNames", "readOnly", "required",
            "then", "title", "type", "unevaluatedItems", "unevaluatedProperties", "uniqueItems", "writeOnly");

    private String title;
    private String description;
    private String markdownDescription;
    private boolean hasDefault;
    private Object defaultValue;
    private final List<Object> examples = new ArrayList<>();
    private boolean deprecated;
    private String deprecationMessage;
    private final SequencedMap<String, Object> extensions = new LinkedHashMap<>();
    private boolean nullable;
    private final SequencedMap<String, Inconsistency> deferred = new LinkedHashMap<>();
    private final List<Schema> allOf = new ArrayList<>();
    private final List<Schema> anyOf = new ArrayList<>();
    private final List<Schema> oneOf = new ArrayList<>();
    /** The number of shapes given to each list, valid or not: the index of the next one, which locates its error. */
    private int allOfGiven;
    private int anyOfGiven;
    private int oneOfGiven;
    private Schema not;
    private Schema condition;
    private Schema then;
    private Schema otherwise;

    /**
     * Creates a builder without any value: the factories of {@link Schemas} are the entry point.
     */
    SchemaBuilder() {}

    /**
     * Sets the title of the shape.
     *
     * @param title the title, never {@code null}
     * @return this builder
     */
    public final B title(String title) {
        this.title = Objects.requireNonNull(title, "The title must not be null.");
        return self();
    }

    /**
     * Sets the text description of the shape.
     *
     * @param description the description, never {@code null}
     * @return this builder
     */
    public final B description(String description) {
        this.description = Objects.requireNonNull(description, "The description must not be null.");
        return self();
    }

    /**
     * Sets the formatted description of the shape, for the hover of an editor.
     *
     * @param markdown the formatted description, never {@code null}
     * @return this builder
     */
    public final B markdownDescription(String markdown) {
        this.markdownDescription = Objects.requireNonNull(markdown, "The formatted description must not be null.");
        return self();
    }

    /**
     * Sets the default value of the shape.
     *
     * <p>
     * A {@code null} value is a default value, as long as the shape accepts {@code null}: it is not the same as giving no default at all.
     *
     * @param value a generic JSON value, possibly {@code null}
     * @return this builder
     */
    public final B defaultValue(Object value) {
        this.hasDefault = true;
        this.defaultValue = value;
        return self();
    }

    /**
     * Adds examples to the shape.
     *
     * @param values generic JSON values, {@code null} included; the array itself is never {@code null}, so a lone null example is
     *            {@code examples((Object) null)}
     * @return this builder
     */
    public final B examples(Object... values) {
        Objects.requireNonNull(values, "The examples must not be null.");
        Collections.addAll(examples, values);
        return self();
    }

    /**
     * Marks the shape as deprecated, with the default message {@code "Deprecated."}.
     *
     * @return this builder
     */
    public final B deprecated() {
        return deprecated(DEFAULT_DEPRECATION_MESSAGE);
    }

    /**
     * Marks the shape as deprecated, with a message.
     *
     * @param message the message shown by an editor, never {@code null}
     * @return this builder
     */
    public final B deprecated(String message) {
        // Checked first, so that a refused call leaves the builder as it was.
        Objects.requireNonNull(message, "The deprecation message must not be null.");
        this.deprecated = true;
        this.deprecationMessage = message;
        return self();
    }

    /**
     * Decides whether {@code null} is an accepted value of the shape.
     *
     * @param nullable {@code true} to accept {@code null}
     * @return this builder
     */
    public final B nullable(boolean nullable) {
        this.nullable = nullable;
        return self();
    }

    /**
     * Adds an extension keyword to the shape, copied as it is when writing.
     *
     * <p>
     * The name may not start with {@code $} and may not be a keyword that NTSchema writes itself; the value is a generic JSON value.
     *
     * @param keyword the keyword, never {@code null}
     * @param value the value, possibly {@code null}
     * @return this builder
     */
    public final B extension(String keyword, Object value) {
        extensions.put(Objects.requireNonNull(keyword, "The keyword must not be null."), value);
        return self();
    }

    /**
     * Adds shapes the value must all match, written {@code allOf}: each one is evaluated on the value, alone, and its anomalies are reported at their paths, as
     * if they were the anomalies of one shape (FR-053). Each call appends.
     *
     * @param shapes the shapes, none of them {@code null}
     * @return this builder
     */
    public final B allOf(Schema... shapes) {
        allOfGiven = append(allOf, shapes, allOfGiven);
        return self();
    }

    /**
     * Adds shapes the value must all match, built now; an error of one is located under {@code allOf[<index>].}.
     *
     * @param shapes the builders of the shapes, none of them {@code null}
     * @return this builder
     */
    public final B allOf(SchemaBuilder<?, ?>... shapes) {
        allOfGiven = append(allOf, shapes, allOfGiven, "allOf");
        return self();
    }

    /**
     * Adds alternatives of which the value must match at least one, written {@code anyOf}. Each call appends.
     *
     * @param shapes the shapes, none of them {@code null}
     * @return this builder
     */
    public final B anyOf(Schema... shapes) {
        anyOfGiven = append(anyOf, shapes, anyOfGiven);
        return self();
    }

    /**
     * Adds alternatives of which the value must match at least one, built now; an error of one is located under {@code anyOf[<index>].}.
     *
     * @param shapes the builders of the shapes, none of them {@code null}
     * @return this builder
     */
    public final B anyOf(SchemaBuilder<?, ?>... shapes) {
        anyOfGiven = append(anyOf, shapes, anyOfGiven, "anyOf");
        return self();
    }

    /**
     * Adds alternatives of which the value must match exactly one, written {@code oneOf}. Each call appends.
     *
     * @param shapes the shapes, none of them {@code null}
     * @return this builder
     */
    public final B oneOf(Schema... shapes) {
        oneOfGiven = append(oneOf, shapes, oneOfGiven);
        return self();
    }

    /**
     * Adds alternatives of which the value must match exactly one, built now; an error of one is located under {@code oneOf[<index>].}.
     *
     * @param shapes the builders of the shapes, none of them {@code null}
     * @return this builder
     */
    public final B oneOf(SchemaBuilder<?, ?>... shapes) {
        oneOfGiven = append(oneOf, shapes, oneOfGiven, "oneOf");
        return self();
    }

    /**
     * Sets the shape the value must not match, written {@code not}: a value that matches it is a {@code forbidden-shape} anomaly. The last call wins.
     *
     * @param shape the shape, never {@code null}
     * @return this builder
     */
    public final B not(Schema shape) {
        this.not = Objects.requireNonNull(shape, "The shape of not must not be null.");
        clearDeferred("not");
        return self();
    }

    /**
     * Sets the shape the value must not match, built now; an error is located under {@code not.}.
     *
     * @param shape the builder of the shape, never {@code null}
     * @return this builder
     */
    public final B not(SchemaBuilder<?, ?> shape) {
        final Schema built = nested(shape, "not");
        if (built != null) not(built);
        return self();
    }

    /**
     * Sets the condition, written {@code if}: when the value matches it, the shape of {@link #then(Schema)} applies, otherwise the one of
     * {@link #otherwise(Schema)}. The condition itself is never reported. Alone, it has no effect on the verdict. The last call wins.
     *
     * @param condition the shape of the condition, never {@code null}
     * @return this builder
     */
    public final B when(Schema condition) {
        this.condition = Objects.requireNonNull(condition, "The condition must not be null.");
        clearDeferred("if");
        return self();
    }

    /**
     * Sets the condition, built now; an error is located under {@code if.}.
     *
     * @param condition the builder of the shape of the condition, never {@code null}
     * @return this builder
     */
    public final B when(SchemaBuilder<?, ?> condition) {
        final Schema built = nested(condition, "if");
        if (built != null) when(built);
        return self();
    }

    /**
     * Sets the shape that applies when the value matches the condition, written {@code then}; its anomalies are reported at their paths. Without a condition it
     * is kept and written, and has no effect on the verdict. The last call wins.
     *
     * @param shape the shape, never {@code null}
     * @return this builder
     */
    public final B then(Schema shape) {
        this.then = Objects.requireNonNull(shape, "The shape of then must not be null.");
        clearDeferred("then");
        return self();
    }

    /**
     * Sets the shape that applies when the value matches the condition, built now; an error is located under {@code then.}.
     *
     * @param shape the builder of the shape, never {@code null}
     * @return this builder
     */
    public final B then(SchemaBuilder<?, ?> shape) {
        final Schema built = nested(shape, "then");
        if (built != null) then(built);
        return self();
    }

    /**
     * Sets the shape that applies when the value does not match the condition, written {@code else}; its anomalies are reported at their paths. Without a
     * condition it is kept and written, and has no effect on the verdict. The last call wins.
     *
     * @param shape the shape, never {@code null}
     * @return this builder
     */
    public final B otherwise(Schema shape) {
        this.otherwise = Objects.requireNonNull(shape, "The shape of otherwise must not be null.");
        clearDeferred("else");
        return self();
    }

    /**
     * Sets the shape that applies when the value does not match the condition, built now; an error is located under {@code else.}.
     *
     * @param shape the builder of the shape, never {@code null}
     * @return this builder
     */
    public final B otherwise(SchemaBuilder<?, ?> shape) {
        final Schema built = nested(shape, "else");
        if (built != null) otherwise(built);
        return self();
    }

    /** Appends shapes to a list of the logic, and returns the number of shapes given to it. */
    private static int append(List<Schema> list, Schema[] shapes, int given) {
        Objects.requireNonNull(shapes, "The shapes must not be null.");
        for (Schema shape : shapes) {
            Objects.requireNonNull(shape, "A shape of the logic must not be null.");
        }
        Collections.addAll(list, shapes);
        return given + shapes.length;
    }

    /** Builds shapes and appends them to a list of the logic; the error of one is deferred under its keyword and index. */
    private int append(List<Schema> list, SchemaBuilder<?, ?>[] shapes, int given, String keyword) {
        Objects.requireNonNull(shapes, "The shapes must not be null.");
        int index = given;
        for (SchemaBuilder<?, ?> shape : shapes) {
            final Schema built = nested(shape, keyword + "[" + index + "]");
            if (built != null) list.add(built);
            index++;
        }
        return index;
    }

    /**
     * Builds a shape of the logic, or defers its error under its keyword, so that the place this shape holds in the model prefixes the location too.
     *
     * @return the shape, or {@code null} when its error was deferred
     */
    private Schema nested(SchemaBuilder<?, ?> shape, String keyword) {
        Objects.requireNonNull(shape, "A shape of the logic must not be null.");
        try {
            return shape.build();
        } catch (InvalidSchemaException e) {
            defer(keyword, keyword + "." + e.location(), e.reason());
            return null;
        }
    }

    /**
     * Builds the logic of the shape.
     *
     * @return the immutable logic, {@link Logic#empty()} when the builder was given none
     */
    final Logic buildLogic() {
        return Logic.of(allOf, anyOf, oneOf, not, condition, then, otherwise);
    }

    /**
     * Builds the shape.
     *
     * @return a new instance, never shared with a previous call
     * @throws InvalidSchemaException if the model is inconsistent
     */
    public abstract S build();

    @SuppressWarnings("unchecked")
    private B self() {
        return (B) this;
    }

    /**
     * The flag of the builder.
     *
     * @return {@code true} if {@code null} is accepted
     */
    final boolean isNullable() {
        return nullable;
    }

    /**
     * Refuses the build later, at {@code build()}, with an {@link InvalidSchemaException}.
     *
     * <p>
     * It is how a setter keeps the error at the construction of the shape even when it detects the problem itself, for example {@code minimum(Double.NaN)}. The
     * error is recorded under the key of what set it, so that a later valid call of the same setter withdraws it with {@link #clearDeferred(String)}: the last
     * call of a setter wins, as it does for a valid value. A second error under the same key replaces the first one and keeps its place. Only the location and
     * the reason are kept: each {@code build()} throws an exception of its own, whose stack trace points at that {@code build()}, not at the setter.
     *
     * @param key what recorded the error, for example {@code minimum}
     * @param location the location of the inconsistency
     * @param reason why the model is inconsistent
     */
    final void defer(String key, String location, String reason) {
        deferred.put(key, new Inconsistency(location, reason));
    }

    /**
     * Withdraws the error a setter recorded, because the same setter was called again with a valid value.
     *
     * @param key what recorded the error
     */
    final void clearDeferred(String key) {
        deferred.remove(key);
    }

    /**
     * Throws the first inconsistency still recorded by a setter, if any.
     *
     * @throws InvalidSchemaException if a setter recorded an inconsistency
     */
    final void throwIfDeferred() {
        if (!deferred.isEmpty()) {
            final Inconsistency first = deferred.firstEntry().getValue();
            throw new InvalidSchemaException(first.location(), first.reason());
        }
    }

    /**
     * An inconsistency a setter recorded, thrown as a fresh {@link InvalidSchemaException} by each {@code build()}.
     *
     * @param location the location of the inconsistency
     * @param reason why the model is inconsistent
     */
    private record Inconsistency(String location, String reason) {
    }

    /**
     * Builds the metadata of the shape, with the values of the model deep-copied.
     *
     * @return the immutable metadata
     * @throws InvalidSchemaException if a value is outside the generic model, or an extension name is refused
     */
    final Metadata buildMetadata() {
        throwIfDeferred();
        for (String keyword : extensions.keySet()) {
            if (keyword.startsWith("$")) {
                throw new InvalidSchemaException("extension." + keyword, "an extension keyword must not start with `$`");
            }
            if (RESERVED_KEYWORDS.contains(keyword)) {
                throw new InvalidSchemaException("extension." + keyword, "`" + keyword + "` is a keyword that NTSchema writes itself");
            }
        }
        final Object copiedDefault = hasDefault ? copy(defaultValue, "defaultValue") : null;
        final List<Object> copiedExamples = new ArrayList<>(examples.size());
        for (Object example : examples) {
            copiedExamples.add(copy(example, "examples"));
        }
        final SequencedMap<String, Object> copiedExtensions = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : extensions.entrySet()) {
            copiedExtensions.put(entry.getKey(), copy(entry.getValue(), "extension." + entry.getKey()));
        }
        return new Metadata(title, description, markdownDescription, hasDefault, copiedDefault, copiedExamples, deprecated, deprecationMessage,
                copiedExtensions);
    }

    private static Object copy(Object value, String location) {
        return JsonValues.copy(value, location);
    }

    /**
     * Copies the metadata and the {@code nullable} flag of an existing shape into this builder, for {@code toBuilder()}.
     *
     * @param schema the shape to copy from
     */
    final void copyOf(Schema schema) {
        final Metadata source = schema.metadata();
        // A builder keeps a plain field per value, where `null` means "not set", while the schema it
        // copies exposes `Optional` and its setters refuse `null`: hence `orElse(null)` here, and the
        // shapes that copy their own fields writing them directly instead of calling those setters.
        this.title = source.title().orElse(null);
        this.description = source.description().orElse(null);
        this.markdownDescription = source.markdownDescription().orElse(null);
        this.hasDefault = source.hasDefault();
        this.defaultValue = source.defaultValue();
        this.examples.addAll(source.examples());
        this.deprecated = source.deprecated();
        this.deprecationMessage = source.deprecationMessage().orElse(null);
        this.extensions.putAll(source.extensions());
        this.nullable = schema.nullable();
        final Logic logic = schema.logic();
        this.allOf.addAll(logic.allOf());
        this.anyOf.addAll(logic.anyOf());
        this.oneOf.addAll(logic.oneOf());
        this.allOfGiven = allOf.size();
        this.anyOfGiven = anyOf.size();
        this.oneOfGiven = oneOf.size();
        this.not = logic.not().orElse(null);
        this.condition = logic.condition().orElse(null);
        this.then = logic.then().orElse(null);
        this.otherwise = logic.otherwise().orElse(null);
    }
}
