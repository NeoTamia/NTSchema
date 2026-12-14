package re.neotamia.schema;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import re.neotamia.schema.internal.Patterns;

/**
 * A text shape: the expected value is a {@link String}, with an optional length, pattern and format.
 */
public final class StringSchema implements Schema {

    private final Metadata metadata;
    private final boolean nullable;
    private final OptionalInt minLength;
    private final OptionalInt maxLength;
    private final Optional<String> pattern;
    private final Optional<StringFormat> format;

    private StringSchema(Builder builder) {
        this.metadata = builder.buildMetadata();
        this.nullable = builder.isNullable();
        this.minLength = builder.minLength;
        this.maxLength = builder.maxLength;
        this.pattern = Optional.ofNullable(builder.pattern);
        this.format = Optional.ofNullable(builder.format);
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
     * The minimum length of the text, in code points.
     *
     * @return the minimum length, or an empty {@link OptionalInt}
     */
    public OptionalInt minLength() {
        return minLength;
    }

    /**
     * The maximum length of the text, in code points.
     *
     * @return the maximum length, or an empty {@link OptionalInt}
     */
    public OptionalInt maxLength() {
        return maxLength;
    }

    /**
     * The pattern the text must match, in the syntax of ECMA-262 with the {@code u} flag.
     *
     * @return the pattern as it was declared, or an empty {@link Optional}
     */
    public Optional<String> pattern() {
        return pattern;
    }

    /**
     * The format the text must follow.
     *
     * @return the format, or an empty {@link Optional}
     */
    public Optional<StringFormat> format() {
        return format;
    }

    /**
     * A builder holding the values of this shape.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.copyOf(this);
        builder.minLength = minLength;
        builder.maxLength = maxLength;
        builder.pattern = pattern.orElse(null);
        builder.format = format.orElse(null);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof StringSchema that)) return false;
        return nullable == that.nullable
                && metadata.equals(that.metadata)
                && minLength.equals(that.minLength)
                && maxLength.equals(that.maxLength)
                && pattern.equals(that.pattern)
                && format.equals(that.format);
    }

    @Override
    public int hashCode() {
        return Objects.hash(metadata, nullable, minLength, maxLength, pattern, format);
    }

    @Override
    public String toString() {
        return "StringSchema{metadata=" + metadata
                + ", nullable=" + nullable
                + ", minLength=" + minLength
                + ", maxLength=" + maxLength
                + ", pattern=" + pattern
                + ", format=" + format
                + '}';
    }

    /**
     * The builder of a text shape.
     */
    public static final class Builder extends SchemaBuilder<Builder, StringSchema> {

        private OptionalInt minLength = OptionalInt.empty();
        private OptionalInt maxLength = OptionalInt.empty();
        private String pattern;
        private StringFormat format;

        Builder() {}

        /**
         * Sets the minimum length of the text, in code points.
         *
         * @param length the minimum length, zero or more
         * @return this builder
         */
        public Builder minLength(int length) {
            this.minLength = OptionalInt.of(length);
            return this;
        }

        /**
         * Sets the maximum length of the text, in code points.
         *
         * @param length the maximum length, zero or more
         * @return this builder
         */
        public Builder maxLength(int length) {
            this.maxLength = OptionalInt.of(length);
            return this;
        }

        /**
         * Sets the pattern the text must match.
         *
         * <p>The pattern is read as an ECMA-262 regular expression with the {@code u} flag, which is what an
         * editor evaluates: only the constructs whose meaning is the same in ECMA-262 and in
         * {@code java.util.regex} are accepted, and a construct outside that whitelist is refused when the
         * shape is built, with the name of the construct (research.md R8). The constructs whose meaning
         * differs are translated for the internal check only; the written schema keeps the pattern as it was
         * declared. A text shape may not combine a local format with a pattern.
         *
         * @param regex the pattern, never {@code null}
         * @return this builder
         */
        public Builder pattern(String regex) {
            this.pattern = Objects.requireNonNull(regex, "The pattern must not be null.");
            return this;
        }

        /**
         * Sets the format the text must follow.
         *
         * @param format the format, never {@code null}
         * @return this builder
         */
        public Builder format(StringFormat format) {
            this.format = Objects.requireNonNull(format, "The format must not be null.");
            return this;
        }

        @Override
        public StringSchema build() {
            throwIfDeferred();
            if (minLength.isPresent() && minLength.getAsInt() < 0) {
                throw new InvalidSchemaException("minLength", "the minimum length must be zero or more");
            }
            if (maxLength.isPresent() && maxLength.getAsInt() < 0) {
                throw new InvalidSchemaException("maxLength", "the maximum length must be zero or more");
            }
            if (minLength.isPresent() && maxLength.isPresent() && minLength.getAsInt() > maxLength.getAsInt()) {
                throw new InvalidSchemaException(
                        "minLength",
                        "the minimum length (" + minLength.getAsInt() + ") is greater than the maximum length ("
                                + maxLength.getAsInt() + ")");
            }
            if (pattern != null) {
                Patterns.compile(pattern, "pattern");
            }
            if (format != null && isLocal(format) && pattern != null) {
                throw new InvalidSchemaException(
                        "pattern",
                        "the local format " + format
                                + " is written as a pattern: a shape cannot carry both a local format and an"
                                + " explicit pattern");
            }
            return new StringSchema(this);
        }

        private static boolean isLocal(StringFormat format) {
            return format == StringFormat.LOCAL_DATE_TIME || format == StringFormat.LOCAL_TIME;
        }
    }
}
