package re.neotamia.schema.validate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * The options of a validation: the severity of each category, defaulted or replaced.
 *
 * <p>By default no category is replaced, which is the basis of the comparison of the verdicts with a
 * third-party validator (SC-002): every anomaly keeps the severity of its category. Replacing the severity
 * of a category — core or integrator — is the whole of the strict mode of an integrator (FR-029), for
 * example {@code unknown-key} as a {@link Severity#WARNING} or {@code decimal-for-integer} as a
 * {@link Severity#ERROR}.
 *
 * <p>Immutable and thread-safe; the builder copies its entries when it builds.
 */
public final class ValidationOptions {

    private static final ValidationOptions DEFAULTS = new ValidationOptions(Map.of());

    private final Map<Category, Severity> severityOverrides;

    private ValidationOptions(Map<Category, Severity> severityOverrides) {
        this.severityOverrides = Collections.unmodifiableMap(new LinkedHashMap<>(severityOverrides));
    }

    /**
     * The options that replace nothing: every anomaly keeps the default severity of its category.
     *
     * @return the default options
     */
    public static ValidationOptions defaults() {
        return DEFAULTS;
    }

    /**
     * A builder of options.
     *
     * @return a new builder, which replaces nothing
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The severity of a category: the replacement of these options, or the default one of the category.
     *
     * @param category the category, never {@code null}
     * @return the severity to give to the anomalies of that category
     */
    public Severity severityOf(Category category) {
        Objects.requireNonNull(category, "The category must not be null.");
        final Severity replacement = severityOverrides.get(category);
        return replacement == null ? category.defaultSeverity() : replacement;
    }

    /**
     * The builder of options.
     */
    public static final class Builder {

        private final Map<Category, Severity> severityOverrides = new LinkedHashMap<>();

        private Builder() {}

        /**
         * Replaces the severity of a category.
         *
         * @param category the category, core or integrator, never {@code null}
         * @param severity the severity to give to its anomalies, never {@code null}
         * @return this builder
         */
        public Builder severity(Category category, Severity severity) {
            severityOverrides.put(
                    Objects.requireNonNull(category, "The category must not be null."),
                    Objects.requireNonNull(severity, "The severity must not be null."));
            return this;
        }

        /**
         * Builds the options, with a copy of the entries this builder holds.
         *
         * @return the options
         */
        public ValidationOptions build() {
            return severityOverrides.isEmpty() ? DEFAULTS : new ValidationOptions(severityOverrides);
        }
    }
}
