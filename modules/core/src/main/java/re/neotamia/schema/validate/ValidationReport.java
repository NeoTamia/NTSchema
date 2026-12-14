package re.neotamia.schema.validate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The report of a validation: the anomalies found, in the traversal order of the value, and the verdict.
 *
 * <p>The report is a <strong>success</strong> if and only if it contains no {@link Severity#ERROR} anomaly
 * (FR-026): a report made only of warnings is a success. An integrator builds its own anomalies with
 * {@link Anomaly#builder(Path, Category)}, merges them into the report of the validator with {@link #merge}
 * and rebases them under a path with {@link #prefixed(Path)} (FR-027); {@link #format()} renders the whole
 * report, one line per anomaly.
 */
public final class ValidationReport {

    private static final ValidationReport EMPTY = new ValidationReport(List.of());

    private final List<Anomaly> anomalies;

    private ValidationReport(List<Anomaly> anomalies) {
        this.anomalies = Collections.unmodifiableList(new ArrayList<>(anomalies));
    }

    /**
     * The report of a value with no anomaly: a success.
     *
     * @return the empty report
     */
    public static ValidationReport empty() {
        return EMPTY;
    }

    /**
     * A report of the given anomalies, in the given order.
     *
     * @param anomalies the anomalies, never {@code null} and without {@code null} element; the list is
     *     copied
     * @return the report
     */
    public static ValidationReport of(List<Anomaly> anomalies) {
        Objects.requireNonNull(anomalies, "The anomalies of a report must not be null.");
        for (Anomaly anomaly : anomalies) {
            Objects.requireNonNull(anomaly, "An anomaly of a report must not be null.");
        }
        return anomalies.isEmpty() ? EMPTY : new ValidationReport(anomalies);
    }

    /**
     * Concatenates several reports, in the order of the arguments.
     *
     * @param reports the reports to merge, never {@code null}
     * @return the merged report
     */
    public static ValidationReport merge(ValidationReport... reports) {
        Objects.requireNonNull(reports, "The reports to merge must not be null.");
        final List<Anomaly> merged = new ArrayList<>();
        for (ValidationReport report : reports) {
            merged.addAll(Objects.requireNonNull(report, "A report to merge must not be null.")
                    .anomalies());
        }
        return merged.isEmpty() ? EMPTY : new ValidationReport(merged);
    }

    /**
     * Every anomaly of the report, in the order of the traversal of the value.
     *
     * @return an unmodifiable list
     */
    public List<Anomaly> anomalies() {
        return anomalies;
    }

    /**
     * The anomalies of severity {@link Severity#ERROR}, in the order of the report.
     *
     * @return an unmodifiable list
     */
    public List<Anomaly> errors() {
        return filter(Severity.ERROR);
    }

    /**
     * The anomalies of severity {@link Severity#WARNING}, in the order of the report.
     *
     * @return an unmodifiable list
     */
    public List<Anomaly> warnings() {
        return filter(Severity.WARNING);
    }

    private List<Anomaly> filter(Severity severity) {
        final List<Anomaly> selected = new ArrayList<>();
        for (Anomaly anomaly : anomalies) {
            if (anomaly.severity() == severity) selected.add(anomaly);
        }
        return Collections.unmodifiableList(selected);
    }

    /**
     * Tells whether the value is valid: the report contains no anomaly of severity {@link Severity#ERROR}.
     *
     * @return {@code true} if the report is a success
     */
    public boolean isSuccess() {
        for (Anomaly anomaly : anomalies) {
            if (anomaly.severity() == Severity.ERROR) return false;
        }
        return true;
    }

    /**
     * A copy of the report whose every anomaly is moved under a base path.
     *
     * @param base the path to prepend, never {@code null}
     * @return the copy
     */
    public ValidationReport prefixed(Path base) {
        Objects.requireNonNull(base, "The base path must not be null.");
        if (anomalies.isEmpty()) return EMPTY;
        final List<Anomaly> moved = new ArrayList<>(anomalies.size());
        for (Anomaly anomaly : anomalies) {
            moved.add(anomaly.prefixed(base));
        }
        return new ValidationReport(moved);
    }

    /**
     * A copy of the report where the anomalies of one category take another severity.
     *
     * @param category the category to re-sever, never {@code null}
     * @param severity the new severity, never {@code null}
     * @return the copy
     */
    public ValidationReport withSeverity(Category category, Severity severity) {
        Objects.requireNonNull(category, "The category must not be null.");
        Objects.requireNonNull(severity, "The severity must not be null.");
        if (anomalies.isEmpty()) return EMPTY;
        final List<Anomaly> resevered = new ArrayList<>(anomalies.size());
        for (Anomaly anomaly : anomalies) {
            resevered.add(anomaly.category().equals(category) ? anomaly.withSeverity(severity) : anomaly);
        }
        return new ValidationReport(resevered);
    }

    /**
     * Renders the report as one line per anomaly, ended by a line break:
     * {@code <SEVERITY> <path> [<code>] <message>}.
     *
     * @return the text, empty for an empty report
     */
    public String format() {
        final StringBuilder out = new StringBuilder(anomalies.size() * 64);
        for (Anomaly anomaly : anomalies) {
            out.append(anomaly.severity())
                    .append(' ')
                    .append(anomaly.path())
                    .append(" [")
                    .append(anomaly.category().code())
                    .append("] ")
                    .append(anomaly.message())
                    .append('\n');
        }
        return out.toString();
    }

    @Override
    public String toString() {
        return "ValidationReport{" + (anomalies.isEmpty() ? "success" : format().strip()) + '}';
    }
}
