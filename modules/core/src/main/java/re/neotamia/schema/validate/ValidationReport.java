package re.neotamia.schema.validate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import re.neotamia.schema.internal.JsonText;

/**
 * The report of a validation: the anomalies found, in the traversal order of the value, and the verdict.
 *
 * <p>
 * The report is a <strong>success</strong> if and only if it contains no {@link Severity#ERROR} anomaly (FR-026): a report made only of warnings is a success.
 * An integrator builds its own anomalies with {@link Anomaly#builder(Path, Category)}, merges them into the report of the validator with {@link #merge} and
 * rebases them under a path with {@link #prefixed(Path)} (FR-027); {@link #format()} renders the whole report, one line per anomaly.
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
     * @param anomalies the anomalies, never {@code null} and without {@code null} element; the list is copied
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
            merged.addAll(Objects.requireNonNull(report, "A report to merge must not be null.").anomalies());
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
        return new ValidationReport(Anomaly.prefixed(anomalies, base));
    }

    /**
     * A copy of the report where the anomalies of one category take another severity, at every depth: the anomalies held by an anomaly included.
     *
     * @param category the category to re-sever, never {@code null}
     * @param severity the new severity, never {@code null}
     * @return the copy
     */
    public ValidationReport withSeverity(Category category, Severity severity) {
        Objects.requireNonNull(category, "The category must not be null.");
        Objects.requireNonNull(severity, "The severity must not be null.");
        if (anomalies.isEmpty()) return EMPTY;
        return new ValidationReport(Anomaly.withSeverity(anomalies, category, severity));
    }

    /**
     * Renders the report as one line per anomaly, ended by a line break: {@code <SEVERITY> <path> [<code>] <message>}.
     *
     * <p>
     * An anomaly that holds others is followed by them: one header line per alternative, two spaces deeper ({@code anyOf alternative 2:}, or
     * {@code oneOf alternative 2 (selected by "type"):} for the alternative a key selected), then {@code oneOf key "type":} for the anomaly of a key that
     * selected none, and under each header its anomalies, four spaces deeper than the anomaly that holds them, at every depth. Each header starts with the
     * {@link Anomaly#keyword() keyword} of the composition, when the anomaly has one, so that an {@code anyOf} and a {@code oneOf} that fail at one path are
     * told apart. A report without such an anomaly formats as in spec 001.
     *
     * <p>
     * A held anomaly is often shared: the validator holds one instance at every place it applies. Each instance is written once, where it comes first; a later
     * occurrence among held anomalies is one line, {@code (same as anyOf alternative 1 at $.children[0])}, naming where it was written
     * ({@code oneOf key "type" at $}, or {@code $.x above} for an anomaly of the top level), and a top-level anomaly already written keeps its line, its held
     * lines replaced by that reference. The text is then linear in the number of distinct anomalies, where writing the shared anomalies again would be
     * exponential in the nesting. Each line still writes the full path of its anomaly and four spaces per level of nesting, so a report whose anomalies nest
     * {@code D} levels deep, {@code D} of them, writes on the order of {@code D²} characters, and up to {@code D³} when every level restates the recursion,
     * since each reference to an anomaly already written takes a line: read {@link #anomalies()} and the held lists, which share their anomalies, for such a
     * report.
     *
     * @return the text, empty for an empty report
     */
    public String format() {
        final StringBuilder out = new StringBuilder(anomalies.size() * 64);
        // The lines still to write, the next on top: an anomaly at its indentation, with the place it is held at (null at
        // the top level), or a header line.
        final Deque<Object[]> pending = new ArrayDeque<>();
        for (int index = anomalies.size() - 1; index >= 0; index--) {
            pending.push(new Object[]{anomalies.get(index), 0, null});
        }
        // Where each anomaly instance was written first: a later occurrence refers to it instead of writing it again.
        final Map<Anomaly, String> written = new IdentityHashMap<>();
        while (!pending.isEmpty()) {
            final Object[] line = pending.pop();
            final int indent = (Integer) line[1];
            out.repeat(' ', indent);
            if (line[0] instanceof String header) {
                out.append(header).append('\n');
                continue;
            }
            final Anomaly anomaly = (Anomaly) line[0];
            final String place = (String) line[2];
            final String first = written.get(anomaly);
            if (first != null && place != null) {
                out.append("(same as ").append(first).append(")\n");
                continue;
            }
            out.append(anomaly.severity()).append(' ').append(anomaly.path()).append(" [").append(anomaly.category().code()).append("] ")
                    .append(anomaly.message()).append('\n');
            if (first != null) {
                if (!anomaly.alternatives().isEmpty() || anomaly.selection().isPresent())
                    out.repeat(' ', indent + 2).append("(same as ").append(first).append(")\n");
                continue;
            }
            written.put(anomaly, place != null ? place : anomaly.path() + " above");
            pushHeld(anomaly, indent, pending);
        }
        return out.toString();
    }

    /** Pushes the held lines of an anomaly, in reverse, so that they pop in order, each anomaly with the place it is held at. */
    private static void pushHeld(Anomaly anomaly, int indent, Deque<Object[]> pending) {
        final List<Object[]> lines = new ArrayList<>();
        final Optional<Anomaly.Selection> selection = anomaly.selection();
        final String keyword = anomaly.keyword().map(text -> text + ' ').orElse("");
        for (Anomaly.Alternative alternative : anomaly.alternatives()) {
            final boolean selected = selection.isPresent() && selection.get().alternative().equals(OptionalInt.of(alternative.index()));
            lines.add(new Object[]{
                    keyword + "alternative " + alternative.index() + (selected ? " (selected by " + JsonText.quote(selection.get().key()) + ")" : "") + ":",
                    indent + 2});
            final String place = keyword + "alternative " + alternative.index() + " at " + anomaly.path();
            alternative.anomalies().forEach(held -> lines.add(new Object[]{held, indent + 4, place}));
        }
        if (selection.isPresent() && !selection.get().anomalies().isEmpty()) {
            final String key = keyword + "key " + JsonText.quote(selection.get().key());
            lines.add(new Object[]{key + ":", indent + 2});
            selection.get().anomalies().forEach(held -> lines.add(new Object[]{held, indent + 4, key + " at " + anomaly.path()}));
        }
        for (int index = lines.size() - 1; index >= 0; index--) {
            pending.push(lines.get(index));
        }
    }

    @Override
    public String toString() {
        return "ValidationReport{" + (anomalies.isEmpty() ? "success" : format().strip()) + '}';
    }
}
