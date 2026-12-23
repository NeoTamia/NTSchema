package re.neotamia.schema;

import re.neotamia.schema.internal.JsonValues;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;

/**
 * The metadata of a shape: what the shape is documented as, and the values attached to it.
 *
 * <p>
 * Immutable: the collections returned are unmodifiable copies of the values given to the builder, and a default value is deep-copied when the shape is built.
 *
 * <p>
 * The equality follows the written JSON: the default value, the examples and the extensions are compared with their numbers by value ({@code 1} equals
 * {@code 1L} and {@code 1.0}) and their objects in iteration order, so two metadata are equal exactly when their values are written the same way.
 */
public final class Metadata {

    private final String title;
    private final String description;
    private final String markdownDescription;
    private final boolean hasDefault;
    private final Object defaultValue;
    private final List<Object> examples;
    private final boolean deprecated;
    private final String deprecationMessage;
    private final SequencedMap<String, Object> extensions;

    Metadata(String title, String description, String markdownDescription, boolean hasDefault, Object defaultValue, List<Object> examples, boolean deprecated,
            String deprecationMessage, SequencedMap<String, Object> extensions) {
        this.title = title;
        this.description = description;
        this.markdownDescription = markdownDescription;
        this.hasDefault = hasDefault;
        this.defaultValue = defaultValue;
        this.examples = Collections.unmodifiableList(new ArrayList<>(examples));
        this.deprecated = deprecated;
        this.deprecationMessage = deprecationMessage;
        this.extensions = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(extensions));
    }

    /**
     * The title of the shape.
     *
     * @return the title, or an empty {@link Optional}
     */
    public Optional<String> title() {
        return Optional.ofNullable(title);
    }

    /**
     * The text description of the shape.
     *
     * @return the description, or an empty {@link Optional}
     */
    public Optional<String> description() {
        return Optional.ofNullable(description);
    }

    /**
     * The formatted description of the shape, written for the hover of an editor.
     *
     * @return the formatted description, or an empty {@link Optional}
     */
    public Optional<String> markdownDescription() {
        return Optional.ofNullable(markdownDescription);
    }

    /**
     * Tells whether a default value was given.
     *
     * <p>
     * {@code false} means "no default", which is not the same as a default value of {@code null}: a property without a default is simply not written.
     *
     * @return {@code true} when {@link #defaultValue()} is meaningful
     */
    public boolean hasDefault() {
        return hasDefault;
    }

    /**
     * The default value of the shape, a generic JSON value.
     *
     * @return the default value, possibly {@code null}; meaningful only if {@link #hasDefault()}
     */
    public Object defaultValue() {
        return defaultValue;
    }

    /**
     * The examples of the shape.
     *
     * @return an unmodifiable list of generic JSON values, empty when there is none
     */
    public List<Object> examples() {
        return examples;
    }

    /**
     * Tells whether the shape is deprecated.
     *
     * @return {@code true} when the shape carries a deprecation message
     */
    public boolean deprecated() {
        return deprecated;
    }

    /**
     * The deprecation message, {@code "Deprecated."} when none was given.
     *
     * @return the message, or an empty {@link Optional} when the shape is not deprecated
     */
    public Optional<String> deprecationMessage() {
        return Optional.ofNullable(deprecationMessage);
    }

    /**
     * The extension keywords of the shape, copied as they are when writing.
     *
     * @return an unmodifiable map, in the order of the calls to {@link SchemaBuilder#extension(String, Object)}
     */
    public SequencedMap<String, Object> extensions() {
        return extensions;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Metadata that)) return false;
        return hasDefault == that.hasDefault && deprecated == that.deprecated && Objects.equals(title, that.title)
                && Objects.equals(description, that.description) && Objects.equals(markdownDescription, that.markdownDescription)
                && JsonValues.equalsWritten(defaultValue, that.defaultValue) && JsonValues.equalsWritten(examples, that.examples)
                && Objects.equals(deprecationMessage, that.deprecationMessage) && JsonValues.equalsWritten(extensions, that.extensions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(title, description, markdownDescription, hasDefault, JsonValues.hashWritten(defaultValue), JsonValues.hashWritten(examples),
                deprecated, deprecationMessage, JsonValues.hashWritten(extensions));
    }

    @Override
    public String toString() {
        return "Metadata{title=" + title + ", description=" + description + ", markdownDescription=" + markdownDescription + ", hasDefault=" + hasDefault
                + ", defaultValue=" + defaultValue + ", examples=" + examples + ", deprecated=" + deprecated + ", deprecationMessage=" + deprecationMessage
                + ", extensions=" + extensions + '}';
    }
}
