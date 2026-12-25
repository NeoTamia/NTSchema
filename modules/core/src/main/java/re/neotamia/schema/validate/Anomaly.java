package re.neotamia.schema.validate;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import re.neotamia.schema.internal.JsonText;

/**
 * One anomaly of a validation: where, what, how serious, what was expected and what was found.
 *
 * <p>
 * An anomaly is immutable. {@link #withSeverity(Severity)} and {@link #prefixed(Path)} return a copy, which is what an integrator needs to adjust the report of
 * the validator without touching the model. The fields are the ones of the report-format contract: the text of {@link #message()} is <em>not</em> contractual,
 * only the category, the path, {@link #expected()} and {@link #found()} are.
 */
public final class Anomaly {

    /** The number of code points of a text after which {@link #render(Object)} truncates it. */
    private static final int RENDERED_TEXT_LIMIT = 64;

    private static final String ELLIPSIS = "…";

    /** The number of digits of an integer, or of the unscaled value of a decimal, beyond which {@link #render(Object)} gives its size instead. */
    private static final int RENDERED_DIGIT_LIMIT = 64;

    /** The smallest magnitude rendered by its size: {@code 10^64}, of 65 digits. */
    private static final BigInteger RENDERED_MAGNITUDE_LIMIT = BigInteger.TEN.pow(RENDERED_DIGIT_LIMIT);

    private final Path path;
    private final Category category;
    private final Severity severity;
    private final String expected;
    private final String found;
    private final String message;
    private final Cycle cycle;
    private final boolean generated;

    private Anomaly(Path path, Category category, Severity severity, String expected, String found, String message, Cycle cycle, boolean generated) {
        this.path = path;
        this.category = category;
        this.severity = severity;
        this.expected = expected;
        this.found = found;
        this.message = message;
        this.cycle = cycle;
        this.generated = generated;
    }

    /**
     * A builder of anomaly, for the validator and for the integrators.
     *
     * @param path the path of the value in question, never {@code null}
     * @param category the category, never {@code null}
     * @return a new builder
     */
    public static Builder builder(Path path, Category category) {
        return new Builder(Objects.requireNonNull(path, "The path of an anomaly must not be null."),
                Objects.requireNonNull(category, "The category of an anomaly must not be null."));
    }

    /**
     * Where the anomaly is, as a JSONPath expression over the validated data.
     *
     * @return the path, for example {@code $.servers[2].port}
     */
    public Path path() {
        return path;
    }

    /**
     * The stable code of what is wrong.
     *
     * @return the category
     */
    public Category category() {
        return category;
    }

    /**
     * How serious the anomaly is: the severity of the category, unless the options or the builder replaced it.
     *
     * @return the severity
     */
    public Severity severity() {
        return severity;
    }

    /**
     * What was expected, as readable text.
     *
     * @return the expectation, for example {@code integer}; never {@code null}, possibly empty
     */
    public String expected() {
        return expected;
    }

    /**
     * What was found, rendered as the report-format contract states it.
     *
     * @return the rendering of the found value, for example {@code "abc"}, {@code 25565.0} or {@code object (2 entries)}
     */
    public String found() {
        return found;
    }

    /**
     * Where the container of a {@code cyclic-value} anomaly first appears on the path, when the found value is a cycle.
     *
     * @return the path of the first occurrence, for example {@code $.a}; empty unless {@link Builder#foundCycle(String, Path)} gave the found value
     */
    public Optional<Path> cycleTarget() {
        return cycle == null ? Optional.empty() : Optional.of(cycle.target());
    }

    /**
     * The readable sentence of the anomaly. Not contractual: only its shape, one line, is.
     *
     * @return the message, never empty
     */
    public String message() {
        return message;
    }

    /**
     * A copy of this anomaly with another severity.
     *
     * @param severity the new severity, never {@code null}
     * @return the copy
     */
    public Anomaly withSeverity(Severity severity) {
        return new Anomaly(path, category, Objects.requireNonNull(severity, "The severity of an anomaly must not be null."), expected, found, message, cycle,
                generated);
    }

    /**
     * A copy of this anomaly whose path is moved under a base path. The target of a cycle moves with it, and so do the found value that renders it and the
     * generated message; a message given to the builder is kept as is.
     *
     * @param base the path to prepend, never {@code null}
     * @return the copy
     */
    public Anomaly prefixed(Path base) {
        Objects.requireNonNull(base, "The base path must not be null.");
        final Cycle moved = cycle == null ? null : new Cycle(cycle.kind(), base.resolve(cycle.target()));
        final String rendered = moved == null ? found : moved.render();
        final String text = generated ? oneLine(generateMessage(category, expected, rendered)) : message;
        return new Anomaly(base.resolve(path), category, severity, expected, rendered, text, moved, generated);
    }

    /**
     * Renders a value as the report-format contract states it, without ever throwing: a value outside the generic model is rendered by the name of its class,
     * and a {@code NaN} or an infinity is rendered as such instead of being converted to a {@code BigDecimal}.
     *
     *
     * <p>
     * A number whose digits (the unscaled value of a decimal) exceed 64 is rendered by its size, {@code <integer of N bits>} or
     * {@code <decimal of N bits, scale S>}, preceded by {@code negative} when it is: writing out the digits of a huge number would take longer than the whole
     * validation.
     *
     * @param value the found value, {@code null} included
     * @return the rendering, for example {@code null}, {@code "abc"}, {@code 1.0E+20}, {@code <integer of 8388609 bits>}, {@code object (2 entries)},
     *         {@code list (1 item)}, {@code list (3 items)} or {@code <java.time.LocalDate>}
     */
    public static String render(Object value) {
        if (value == null) return "null";
        if (value instanceof String text) return renderText(text);
        if (value instanceof Boolean flag) return flag.booleanValue() ? "true" : "false";
        if (value instanceof Double decimal) return renderDouble(decimal);
        if (value instanceof Float decimal) return renderFloat(decimal);
        if (value instanceof BigDecimal decimal) return renderDecimal(decimal);
        if (value instanceof Number number) return renderNumber(number);
        if (value instanceof Map<?, ?> map) return "object (" + map.size() + (map.size() == 1 ? " entry)" : " entries)");
        if (value instanceof List<?> list) return "list (" + list.size() + (list.size() == 1 ? " item)" : " items)");
        return "<" + value.getClass().getName() + ">";
    }

    private static String renderDouble(double value) {
        if (Double.isNaN(value)) return "NaN";
        if (Double.isInfinite(value)) return value > 0 ? "Infinity" : "-Infinity";
        return BigDecimal.valueOf(value).toString();
    }

    private static String renderFloat(float value) {
        if (Float.isNaN(value)) return "NaN";
        if (Float.isInfinite(value)) return value > 0 ? "Infinity" : "-Infinity";
        return new BigDecimal(Float.toString(value)).toString();
    }

    private static String renderNumber(Number value) {
        if (value instanceof BigInteger integer) {
            return isRenderedInFull(integer) ? integer.toString() : renderSize("integer", integer, "");
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer || value instanceof Long) {
            return value.toString();
        }
        return "<" + value.getClass().getName() + ">";
    }

    private static String renderDecimal(BigDecimal decimal) {
        final BigInteger unscaled = decimal.unscaledValue();
        return isRenderedInFull(unscaled) ? decimal.toString() : renderSize("decimal", unscaled, ", scale " + decimal.scale());
    }

    /**
     * Tells whether a whole value has at most {@value #RENDERED_DIGIT_LIMIT} digits. The bit length is read first, so a huge value is never compared, let alone
     * written out: its digits would take seconds and megabytes.
     */
    private static boolean isRenderedInFull(BigInteger value) {
        return value.bitLength() <= 4 * RENDERED_DIGIT_LIMIT && value.abs().compareTo(RENDERED_MAGNITUDE_LIMIT) < 0;
    }

    /** {@code <integer of N bits>}, {@code <negative decimal of N bits, scale S>}: the size of a value too long to render, which costs nothing to compute. */
    private static String renderSize(String kind, BigInteger value, String suffix) {
        final String sign = value.signum() < 0 ? "negative " : "";
        return "<" + sign + kind + " of " + value.abs().bitLength() + " bits" + suffix + ">";
    }

    private static String renderText(String text) {
        final int codePoints = text.codePointCount(0, text.length());
        if (codePoints <= RENDERED_TEXT_LIMIT) return JsonText.quote(text);
        final int end = text.offsetByCodePoints(0, RENDERED_TEXT_LIMIT);
        return JsonText.quote(text.substring(0, end) + ELLIPSIS);
    }

    /** Replaces the line breaks of a text by a space, so that a line of the report stays one line. */
    private static String oneLine(String text) {
        return text.replace("\r\n", " ").replace('\r', ' ').replace('\n', ' ');
    }

    private static String generateMessage(Category category, String expected, String found) {
        if (Category.UNKNOWN_KEY.equals(category)) return "Unknown key " + found + ".";
        if (expected.isEmpty()) return "Found " + found + ".";
        return "Expected " + expected + ", found " + found + ".";
    }

    /**
     * The found value of a {@code cyclic-value} anomaly: the kind of the container and the path of its first occurrence, rendered lazily so that a prefix moves
     * the path.
     *
     * @param kind the kind of the container, {@code list} or {@code object}
     * @param target the path of the first occurrence
     */
    private record Cycle(String kind, Path target) {

        String render() {
            return kind + " (cycle to " + target + ")";
        }
    }

    @Override
    public String toString() {
        return severity + " " + path + " [" + category.code() + "] " + message;
    }

    /**
     * The builder of an anomaly.
     */
    public static final class Builder {

        private final Path path;
        private final Category category;
        private Severity severity;
        private String expected = "";
        private String found;
        private String message;
        private Cycle cycle;

        private Builder(Path path, Category category) {
            this.path = path;
            this.category = category;
            this.severity = category.defaultSeverity();
        }

        /**
         * Replaces the severity of the category.
         *
         * @param severity the severity, never {@code null}; the default is the one of the category
         * @return this builder
         */
        public Builder severity(Severity severity) {
            this.severity = Objects.requireNonNull(severity, "The severity of an anomaly must not be null.");
            return this;
        }

        /**
         * Sets what was expected, as readable text.
         *
         * @param expected the expectation, never {@code null}, possibly empty
         * @return this builder
         */
        public Builder expected(String expected) {
            this.expected = Objects.requireNonNull(expected, "The expectation of an anomaly must not be null.");
            return this;
        }

        /**
         * Sets the rendering of what was found.
         *
         * @param found the rendering, never {@code null}
         * @return this builder
         */
        public Builder found(String found) {
            this.found = Objects.requireNonNull(found, "The found value of an anomaly must not be null.");
            this.cycle = null;
            return this;
        }

        /**
         * Sets what was found to a container met again on its own path, rendered {@code <kind> (cycle to <target>)}. The target is kept on the anomaly, so that
         * {@link Anomaly#prefixed(Path)} moves it with the path.
         *
         * @param kind the kind of the container, for example {@code list} or {@code object}, never {@code null}
         * @param target the path of the first occurrence of the container, never {@code null}
         * @return this builder
         */
        public Builder foundCycle(String kind, Path target) {
            this.cycle = new Cycle(Objects.requireNonNull(kind, "The kind of a cycle must not be null."),
                    Objects.requireNonNull(target, "The target of a cycle must not be null."));
            this.found = cycle.render();
            return this;
        }

        /**
         * Sets what was found from the value itself, through {@link Anomaly#render(Object)}.
         *
         * @param value the found value, {@code null} included
         * @return this builder
         */
        public Builder foundValue(Object value) {
            return found(render(value));
        }

        /**
         * Sets the message of the anomaly. The line breaks of the message, given here or generated from {@code expected} and {@code found}, are replaced by a
         * space, since a line of {@code format()} holds on one line.
         *
         * @param message the sentence, never {@code null} nor empty; generated when it is not given
         * @return this builder
         */
        public Builder message(String message) {
            this.message = Objects.requireNonNull(message, "The message of an anomaly must not be null.");
            return this;
        }

        /**
         * Builds the anomaly.
         *
         * @return the anomaly
         * @throws IllegalArgumentException if the message is empty
         * @throws IllegalStateException if neither {@link #found(String)} nor {@link #foundValue(Object)} was called: the found value is mandatory in the
         *             report format
         */
        public Anomaly build() {
            Objects.requireNonNull(severity, "The severity of an anomaly must not be null.");
            if (found == null) {
                throw new IllegalStateException("The found value of an anomaly must be set.");
            }
            if (message != null && message.isEmpty()) {
                throw new IllegalArgumentException("The message of an anomaly must not be empty.");
            }
            final String text = oneLine(message == null ? generateMessage(category, expected, found) : message);
            return new Anomaly(path, category, severity, expected, found, text, cycle, message == null);
        }
    }
}
