package re.neotamia.schema.validate;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.AbstractList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.UnaryOperator;
import re.neotamia.schema.internal.JsonText;
import re.neotamia.schema.internal.SharedAnomalies;

/**
 * One anomaly of a validation: where, what, how serious, what was expected and what was found.
 *
 * <p>
 * An anomaly is immutable. {@link #withSeverity(Severity)} and {@link #prefixed(Path)} return a copy, which is what an integrator needs to adjust the report of
 * the validator without touching the model. The fields are the ones of the report-format contract: the text of {@link #message()} is <em>not</em> contractual,
 * only the category, the path, {@link #expected()} and {@link #found()} are.
 *
 * <p>
 * An anomaly may <strong>hold</strong> the anomalies of the alternatives of a composition ({@link #alternatives()}) and the selection of FR-057
 * ({@link #selection()}), each with full paths (FR-054, spec 002). Every other anomaly holds none. A held anomaly is never counted by
 * {@link ValidationReport#isSuccess()}: the anomaly that holds it is.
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
    private final List<Alternative> alternatives;
    private final Selection selection;
    private final String keyword;

    private Anomaly(Path path, Category category, Severity severity, String expected, String found, String message, Cycle cycle, boolean generated,
            List<Alternative> alternatives, Selection selection, String keyword) {
        this.path = path;
        this.category = category;
        this.severity = severity;
        this.expected = expected;
        this.found = found;
        this.message = message;
        this.cycle = cycle;
        this.generated = generated;
        this.alternatives = alternatives;
        this.selection = selection;
        this.keyword = keyword;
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
     * The alternatives of a composition this anomaly holds, each with its index and the anomalies a validation of the value against that alternative alone
     * gives, with full paths.
     *
     * @return an unmodifiable list, in index order; empty for an anomaly that holds no alternative
     */
    public List<Alternative> alternatives() {
        return alternatives;
    }

    /**
     * The key that selected the alternative of a composition, or that selected none, when the alternatives are selected by a key (FR-057).
     *
     * @return the selection, or an empty {@link Optional}
     */
    public Optional<Selection> selection() {
        return Optional.ofNullable(selection);
    }

    /**
     * The keyword of the composition whose alternatives this anomaly holds, {@code anyOf} or {@code oneOf} for the validator, so that an {@code anyOf} and a
     * {@code oneOf} that fail at one path are told apart in {@link ValidationReport#format()}.
     *
     * @return the keyword, or an empty {@link Optional} when the builder gave none
     */
    public Optional<String> keyword() {
        return Optional.ofNullable(keyword);
    }

    /**
     * A copy of this anomaly with another severity. The anomalies it holds keep theirs.
     *
     * @param severity the new severity, never {@code null}
     * @return the copy
     */
    public Anomaly withSeverity(Severity severity) {
        return new Anomaly(path, category, Objects.requireNonNull(severity, "The severity of an anomaly must not be null."), expected, found, message, cycle,
                generated, alternatives, selection, keyword);
    }

    /**
     * A copy of this anomaly whose path is moved under a base path. The target of a cycle moves with it, and so do the found value that renders it and the
     * generated message; a message given to the builder is kept as is. The anomalies it holds move too, at every depth.
     *
     * @param base the path to prepend, never {@code null}
     * @return the copy
     */
    public Anomaly prefixed(Path base) {
        Objects.requireNonNull(base, "The base path must not be null.");
        return prefixed(List.of(this), base).getFirst();
    }

    /**
     * Anomalies moved under a base path together, so that an anomaly they share is moved once and the paths they share are moved once.
     *
     * @param anomalies the anomalies
     * @param base the path to prepend
     * @return the moved anomalies, in the same order
     */
    static List<Anomaly> prefixed(List<Anomaly> anomalies, Path base) {
        final Map<Path, Path> paths = new IdentityHashMap<>();
        return rebuild(anomalies, anomaly -> anomaly.prefixedAlone(base, paths));
    }

    private Anomaly prefixedAlone(Path base, Map<Path, Path> paths) {
        final Cycle moved = cycle == null ? null : new Cycle(cycle.kind(), cycle.target().movedUnder(base, paths));
        final String rendered = moved == null ? found : moved.render();
        final String text = generated ? oneLine(generateMessage(category, expected, rendered)) : message;
        return new Anomaly(path.movedUnder(base, paths), category, severity, expected, rendered, text, moved, generated, alternatives, selection, keyword);
    }

    /**
     * Anomalies where those of one category, themselves and those they hold at every depth, take another severity.
     *
     * @param anomalies the anomalies
     * @param category the category
     * @param replaced the new severity
     * @return the anomalies, each one itself when nothing changes in it
     */
    static List<Anomaly> withSeverity(List<Anomaly> anomalies, Category category, Severity replaced) {
        return rebuild(anomalies, anomaly -> anomaly.category.equals(category) ? anomaly.withSeverity(replaced) : anomaly);
    }

    /**
     * Rebuilds anomalies and every anomaly they hold, the held ones first, with an explicit stack: a report nested a hundred thousand levels deep is moved
     * without a recursion per level. An anomaly held at several places is rebuilt once, and so is a segment of anomalies the validator shares
     * ({@link SharedAnomalies}): a rebuilt list of held anomalies is a view of the list it replaces, through the rebuilt anomalies, not a copy.
     *
     * @param roots the anomalies
     * @param alone what becomes of one anomaly, its held anomalies aside
     * @return the rebuilt anomalies, in the same order
     */
    private static List<Anomaly> rebuild(List<Anomaly> roots, UnaryOperator<Anomaly> alone) {
        final Map<Anomaly, Anomaly> rebuilt = new IdentityHashMap<>();
        final Map<List<?>, Rebuilt> views = new IdentityHashMap<>();
        final Set<List<?>> done = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<Anomaly> out = new ArrayList<>(roots.size());
        final Deque<Object> pending = new ArrayDeque<>();
        for (Anomaly root : roots) {
            pending.push(root);
            while (!pending.isEmpty()) {
                final Object current = pending.peek();
                if (current instanceof List<?> segment) {
                    if (done.contains(segment) || ready(parts(segment), rebuilt, done, pending)) {
                        done.add(segment);
                        pending.pop();
                    }
                    continue;
                }
                final Anomaly anomaly = (Anomaly) current;
                if (rebuilt.containsKey(anomaly)) {
                    pending.pop();
                    continue;
                }
                boolean ready = true;
                for (Alternative alternative : anomaly.alternatives) {
                    ready &= ready(parts(alternative.anomalies()), rebuilt, done, pending);
                }
                if (anomaly.selection != null) ready &= ready(parts(anomaly.selection.anomalies()), rebuilt, done, pending);
                if (!ready) continue;
                pending.pop();
                rebuilt.put(anomaly, rebuilt(anomaly, alone.apply(anomaly), rebuilt, views));
            }
            out.add(rebuilt.get(root));
        }
        return out;
    }

    /**
     * The parts of a list of held anomalies: its anomalies, or the anomalies and shared segments of a list that shares segments (one the validator holds, or
     * one rebuilt from it).
     */
    private static List<?> parts(List<?> anomalies) {
        if (anomalies instanceof SharedAnomalies shared) return shared.parts();
        return anomalies instanceof Rebuilt view ? view.parts() : anomalies;
    }

    /** Tells whether every part is rebuilt, and pushes those that are not. */
    private static boolean ready(List<?> parts, Map<Anomaly, Anomaly> rebuilt, Set<List<?>> done, Deque<Object> pending) {
        boolean ready = true;
        for (Object part : parts) {
            final boolean known = part instanceof List<?> segment ? done.contains(segment) : rebuilt.containsKey(part);
            if (!known) {
                pending.push(part);
                ready = false;
            }
        }
        return ready;
    }

    /** An anomaly rebuilt alone, given the rebuilt versions of the anomalies it holds. */
    private static Anomaly rebuilt(Anomaly current, Anomaly self, Map<Anomaly, Anomaly> rebuilt, Map<List<?>, Rebuilt> views) {
        if (current.alternatives.isEmpty() && current.selection == null) return self;
        final List<Alternative> alternatives = new ArrayList<>(current.alternatives.size());
        for (Alternative alternative : current.alternatives) {
            alternatives.add(new Alternative(alternative.index(), new Rebuilt(alternative.anomalies(), rebuilt, views)));
        }
        final Selection selection = current.selection == null
                ? null
                : new Selection(current.selection.key(), current.selection.alternative, new Rebuilt(current.selection.anomalies(), rebuilt, views));
        return new Anomaly(self.path, self.category, self.severity, self.expected, self.found, self.message, self.cycle, self.generated,
                Collections.unmodifiableList(alternatives), selection, self.keyword);
    }

    /**
     * A list of held anomalies seen through their rebuilt versions: immutable, linear to iterate, and sharing the list it replaces. Its parts are those of that
     * list, rebuilt, its shared segments seen the same way, one view per segment, so that the next rebuild still visits each segment once.
     */
    private static final class Rebuilt extends AbstractList<Anomaly> {

        private final List<Anomaly> original;
        private final Map<Anomaly, Anomaly> rebuilt;
        private final Map<List<?>, Rebuilt> views;

        Rebuilt(List<Anomaly> original, Map<Anomaly, Anomaly> rebuilt, Map<List<?>, Rebuilt> views) {
            this.original = original;
            this.rebuilt = rebuilt;
            this.views = views;
        }

        /** The parts of the list: the rebuilt anomalies, and a view of each shared segment of the list it replaces. */
        List<Object> parts() {
            final List<?> parts = Anomaly.parts(original);
            final List<Object> rebuiltParts = new ArrayList<>(parts.size());
            for (Object part : parts) {
                rebuiltParts.add(part instanceof List<?> segment ? viewOf(segment) : rebuilt.get(part));
            }
            return rebuiltParts;
        }

        /** The one view of a shared segment, even when two threads rebuild a report rebuilt before: the views of one rebuild share the map. */
        @SuppressWarnings("unchecked")
        private Rebuilt viewOf(List<?> segment) {
            synchronized (views) {
                return views.computeIfAbsent(segment, key -> new Rebuilt((List<Anomaly>) key, rebuilt, views));
            }
        }

        @Override
        public Anomaly get(int index) {
            return rebuilt.get(original.get(index));
        }

        @Override
        public Iterator<Anomaly> iterator() {
            final Iterator<Anomaly> each = original.iterator();
            return new Iterator<>() {

                @Override
                public boolean hasNext() {
                    return each.hasNext();
                }

                @Override
                public Anomaly next() {
                    return rebuilt.get(each.next());
                }
            };
        }

        @Override
        public int size() {
            return original.size();
        }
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
     * One alternative of a composition held by an anomaly: its index in {@code anyOf} or {@code oneOf}, and the anomalies of the value against it.
     */
    public static final class Alternative {

        private final int index;
        private final List<Anomaly> anomalies;

        private Alternative(int index, List<Anomaly> anomalies) {
            this.index = index;
            this.anomalies = anomalies;
        }

        /**
         * An alternative and its anomalies.
         *
         * @param index the place of the alternative in {@code anyOf} or {@code oneOf}, zero or more
         * @param anomalies the anomalies of the value against that alternative alone, with full paths, possibly none; the list is copied
         * @return the alternative
         * @throws IllegalArgumentException if the index is negative
         */
        public static Alternative of(int index, List<Anomaly> anomalies) {
            if (index < 0) throw new IllegalArgumentException("The index of an alternative is zero or more, found " + index + ".");
            Objects.requireNonNull(anomalies, "The anomalies of an alternative must not be null.");
            // The anomalies the validator holds share the segments of their frame: immutable, they are kept as they are, not copied.
            return new Alternative(index, anomalies instanceof SharedAnomalies ? anomalies : List.copyOf(anomalies));
        }

        /**
         * The place of the alternative in its composition.
         *
         * @return the index, 0-based
         */
        public int index() {
            return index;
        }

        /**
         * The anomalies of the value against the alternative alone.
         *
         * @return an unmodifiable list, with full paths; empty for a matching alternative without warning
         */
        public List<Anomaly> anomalies() {
            return anomalies;
        }

        @Override
        public String toString() {
            return "Alternative{index=" + index + ", anomalies=" + anomalies.size() + '}';
        }
    }

    /**
     * The key that selects the alternative of a composition (FR-057): the alternative it selected, or the anomaly of the key when it selected none.
     */
    public static final class Selection {

        private final String key;
        private final OptionalInt alternative;
        private final List<Anomaly> anomalies;

        private Selection(String key, OptionalInt alternative, List<Anomaly> anomalies) {
            this.key = key;
            this.alternative = alternative;
            this.anomalies = anomalies;
        }

        /**
         * A key that selected an alternative.
         *
         * @param key the selecting key, never {@code null}
         * @param alternative the index of the alternative it selected, zero or more
         * @return the selection
         * @throws IllegalArgumentException if the index is negative
         */
        public static Selection selected(String key, int alternative) {
            Objects.requireNonNull(key, "The key of a selection must not be null.");
            if (alternative < 0) throw new IllegalArgumentException("The index of an alternative is zero or more, found " + alternative + ".");
            return new Selection(key, OptionalInt.of(alternative), List.of());
        }

        /**
         * A key that selected no alternative: absent, or holding a value no alternative fixes.
         *
         * @param key the selecting key, never {@code null}
         * @param keyAnomalies the anomaly of the key ({@code missing-key} at the object, {@code not-in-enum} at the key), at least one; the list is copied
         * @return the selection
         * @throws IllegalArgumentException if no anomaly is given
         */
        public static Selection unselected(String key, List<Anomaly> keyAnomalies) {
            Objects.requireNonNull(key, "The key of a selection must not be null.");
            final List<Anomaly> anomalies = List.copyOf(Objects.requireNonNull(keyAnomalies, "The anomalies of a key must not be null."));
            if (anomalies.isEmpty()) throw new IllegalArgumentException("A key that selects no alternative holds its anomaly.");
            return new Selection(key, OptionalInt.empty(), anomalies);
        }

        /**
         * The selecting key.
         *
         * @return the key
         */
        public String key() {
            return key;
        }

        /**
         * The alternative the key selected.
         *
         * @return the index, or an empty {@link OptionalInt} when it selected none
         */
        public OptionalInt alternative() {
            return alternative;
        }

        /**
         * The anomaly of the key when it selected no alternative.
         *
         * @return an unmodifiable list; empty when an alternative is selected
         */
        public List<Anomaly> anomalies() {
            return anomalies;
        }

        @Override
        public String toString() {
            return "Selection{key=" + key + (alternative.isPresent() ? ", alternative=" + alternative.getAsInt() : ", anomalies=" + anomalies.size()) + '}';
        }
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
        private final List<Alternative> alternatives = new ArrayList<>();
        private Selection selection;
        private String keyword;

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
         * Appends an alternative this anomaly holds, with the anomalies of the value against it.
         *
         * @param index the place of the alternative in its composition, greater than the index of the previous call
         * @param anomalies the anomalies, with full paths, possibly none; copied
         * @return this builder
         * @throws IllegalArgumentException if the index is negative or does not increase
         */
        public Builder alternative(int index, List<Anomaly> anomalies) {
            final Alternative alternative = Alternative.of(index, anomalies);
            if (!alternatives.isEmpty() && alternatives.getLast().index() >= index) {
                throw new IllegalArgumentException(
                        "The indexes of the alternatives strictly increase: " + alternatives.getLast().index() + " then " + index + ".");
            }
            alternatives.add(alternative);
            return this;
        }

        /**
         * Sets the key that selected the alternatives of the composition (FR-057).
         *
         * @param selection the selection, never {@code null}
         * @return this builder
         */
        public Builder selection(Selection selection) {
            this.selection = Objects.requireNonNull(selection, "The selection must not be null.");
            return this;
        }

        /**
         * Sets the keyword of the composition whose alternatives the anomaly holds, written before each alternative and each key in
         * {@link ValidationReport#format()}: {@code anyOf alternative 0:}. Its line breaks are replaced by a space.
         *
         * @param keyword the keyword, for example {@code oneOf}, never {@code null} nor empty
         * @return this builder
         * @throws NullPointerException if the keyword is {@code null}
         * @throws IllegalArgumentException if the keyword is empty or blank
         */
        public Builder keyword(String keyword) {
            Objects.requireNonNull(keyword, "The keyword of an anomaly must not be null.");
            final String line = oneLine(keyword);
            if (line.isBlank()) throw new IllegalArgumentException("The keyword of an anomaly must not be blank.");
            this.keyword = line;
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
            return new Anomaly(path, category, severity, expected, found, text, cycle, message == null, List.copyOf(alternatives), selection, keyword);
        }
    }
}
