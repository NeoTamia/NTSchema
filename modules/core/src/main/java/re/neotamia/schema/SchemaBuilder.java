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
 * The common base of the builders: the metadata, the {@code nullable} flag and the self-typed return.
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
        ObjectSchema.Builder, ArraySchema.Builder, TupleSchema.Builder, MapSchema.Builder, AnySchema.Builder, RefSchema.Builder {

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
    }
}
