package re.neotamia.schema.internal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.Path;
import re.neotamia.schema.validate.Severity;

/**
 * The evaluation of one part of a model against one value: its anomalies and its verdict (research.md R9).
 *
 * <p>
 * Not an API. A shape without parts reports straight into the frame of its caller, so a model of spec 001 only ever fills the root frame of a validation. A
 * shape with parts evaluates its own keywords and each part in a frame of its own, under a {@code Join} task of the traversal that {@linkplain #merge(List)
 * merges} them when they are all complete.
 *
 * <p>
 * The <strong>verdict</strong> is decided with the default severities (FR-052): a frame fails as soon as it receives an anomaly whose category has
 * {@code ERROR} as its default severity, whatever the options made of the severity reported. The flag is kept as the anomalies arrive, so no second pass is
 * needed. The list of the anomalies is allocated with the first one.
 *
 * <p>
 * A frame under a {@code Join} <strong>records</strong> the {@link Position} of each anomaly, the place of its emission in the data, which the merge sorts by.
 * Outside any {@code Join} no position is recorded at all, so a model of spec 001 pays nothing for it (SC-006).
 */
final class Frame {

    private final boolean records;
    private List<Anomaly> anomalies;
    private List<Position> positions;
    private boolean failed;

    /**
     * A frame without anomaly.
     *
     * @param records {@code true} to record the position of each anomaly, under a {@code Join}
     */
    Frame(boolean records) {
        this.records = records;
    }

    /**
     * Receives one anomaly.
     *
     * @param anomaly the anomaly
     * @param position the place of its emission, ignored unless the frame records positions
     */
    void add(Anomaly anomaly, Position position) {
        if (anomalies == null) {
            anomalies = new ArrayList<>();
            if (records) positions = new ArrayList<>();
        }
        anomalies.add(anomaly);
        if (records) positions.add(Objects.requireNonNull(position, "A recording frame needs the position of each anomaly."));
        if (anomaly.category().defaultSeverity() == Severity.ERROR) failed = true;
    }

    /**
     * Receives the anomalies of the frames of several parts evaluated on one value, as if they were one shape (FR-053): sorted stably by their position, so
     * that the anomalies of a value come before those of its children, the children in data order and, at one position, the parts in the order of the list; an
     * anomaly identical to one already merged at the same position is kept once, at its first occurrence.
     *
     * @param parts the frames of the parts, each one recording positions, in the order of the parts
     */
    void merge(List<Frame> parts) {
        final List<Entry> entries = new ArrayList<>();
        for (Frame part : parts) {
            for (int index = 0; index < part.size(); index++) {
                entries.add(new Entry(part.anomalies.get(index), part.positions.get(index)));
            }
        }
        entries.sort(Comparator.comparing(Entry::position));
        final Set<Identity> seen = new HashSet<>();
        for (Entry entry : entries) {
            if (seen.add(Identity.of(entry))) add(entry.anomaly(), entry.position());
        }
    }

    /**
     * Receives again the anomalies a finished check left in another frame, the range {@code [from, to)} of that frame: the replay of the check at the same
     * place in the data. The positions are reused as they are when the base is the one they were recorded under, the usual case of one path inside one
     * {@code Join}, and moved under the new base otherwise.
     *
     * @param source the frame that received the anomalies of the check, recording positions
     * @param from the first anomaly of the check in that frame
     * @param to the end of the range
     * @param recorded the position of the value of the check when it was recorded
     * @param base the position of the value of the check now
     */
    void replay(Frame source, int from, int to, Position recorded, Position base) {
        final boolean same = recorded.equals(base);
        for (int index = from; index < to; index++) {
            final Position position = source.positions.get(index);
            add(source.anomalies.get(index), same ? position : position.rebase(recorded, base));
        }
    }

    /**
     * The verdict of the frame, decided with the default severities.
     *
     * @return {@link Verdict#FAIL} once an anomaly of a category that is an error by default has arrived
     */
    Verdict verdict() {
        return failed ? Verdict.FAIL : Verdict.PASS;
    }

    /**
     * The anomalies received, in their order of arrival.
     *
     * @return an unmodifiable view
     */
    List<Anomaly> anomalies() {
        return anomalies == null ? List.of() : Collections.unmodifiableList(anomalies);
    }

    /**
     * The number of anomalies received.
     *
     * @return the number
     */
    int size() {
        return anomalies == null ? 0 : anomalies.size();
    }

    /**
     * Tells whether the frame records the position of each anomaly.
     *
     * @return {@code true} under a {@code Join}
     */
    boolean records() {
        return records;
    }

    /**
     * The positions of the anomalies, one per anomaly in the same order, for the tests and for the {@code Join} above this frame.
     *
     * @return an unmodifiable view; empty when the frame does not record positions
     */
    List<Position> positions() {
        return positions == null ? List.of() : Collections.unmodifiableList(positions);
    }

    /**
     * The verdict of a frame. An enum, with room for the "undecided" verdict of spec 003 (FR-034, a pattern that times out).
     */
    enum Verdict {

        /** No anomaly of a category that is an error by default. */
        PASS,

        /** At least one anomaly of a category that is an error by default. */
        FAIL
    }

    /**
     * The place of an emission in the data: the list of the iteration indexes that lead from the value a {@code Join} combines to the value the anomaly was
     * emitted at, or at whose entry it was emitted (spec 001 reports a non-text key at the path of its map, in the place of its entry).
     *
     * <p>
     * A persistent list: a child shares the position of its parent. Positions compare as the data is traversed: a value before its children, the children in
     * the order of their indexes.
     */
    static final class Position implements Comparable<Position> {

        /** The position of the value a {@code Join} combines. */
        static final Position ROOT = new Position(null, -1, 0, 1);

        private final Position parent;
        private final int index;
        private final int depth;
        private final int hash;

        private Position(Position parent, int index, int depth, int hash) {
            this.parent = parent;
            this.index = index;
            this.depth = depth;
            this.hash = hash;
        }

        /**
         * The position of a child of this value.
         *
         * @param index the iteration index of the child: its index in a list, the place of its entry in a map
         * @return the position
         */
        Position child(int index) {
            return new Position(this, index, depth + 1, 31 * hash + index);
        }

        /**
         * This position moved from one base to another: the indexes below {@code from}, appended under {@code to}. Iterative, and only as long as the part
         * below the base.
         *
         * @param from an ancestor of this position, or this position
         * @param to the new base
         * @return the moved position
         */
        Position rebase(Position from, Position to) {
            final int[] indexes = new int[depth - from.depth];
            Position current = this;
            for (int level = indexes.length - 1; level >= 0; level--) {
                indexes[level] = current.index;
                current = current.parent;
            }
            Position moved = to;
            for (int child : indexes) {
                moved = moved.child(child);
            }
            return moved;
        }

        @Override
        public int compareTo(Position other) {
            Position left = this;
            Position right = other;
            // A prefix comes first: when the positions agree down to the shorter one, the shorter is the value, the
            // longer one of its descendants.
            final int ifEqual = Integer.compare(depth, other.depth);
            while (left.depth > right.depth) left = left.parent;
            while (right.depth > left.depth) right = right.parent;
            int result = 0;
            // Upwards, the last difference met is the one closest to the value, which decides.
            while (left != right) {
                if (left.index != right.index) result = Integer.compare(left.index, right.index);
                left = left.parent;
                right = right.parent;
            }
            return result != 0 ? result : ifEqual;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Position that && hash == that.hash && compareTo(that) == 0;
        }

        @Override
        public int hashCode() {
            return hash;
        }

        @Override
        public String toString() {
            final StringBuilder text = new StringBuilder("]");
            for (Position current = this; current.depth > 0; current = current.parent) {
                text.insert(0, current.index);
                if (current.depth > 1) text.insert(0, ", ");
            }
            return text.insert(0, '[').toString();
        }
    }

    /**
     * An anomaly and its position, during a merge.
     *
     * @param anomaly the anomaly
     * @param position the position
     */
    private record Entry(Anomaly anomaly, Position position) {
    }

    /**
     * What makes two anomalies identical: the same position, path, category, severity, expectation, found value, message and cycle target.
     *
     * @param position the position
     * @param path the path
     * @param category the category
     * @param severity the severity
     * @param expected the expectation
     * @param found the found value
     * @param message the message
     * @param cycleTarget the target of a cycle, if any
     */
    private record Identity(Position position, Path path, Category category, Severity severity, String expected, String found, String message,
            Optional<Path> cycleTarget) {

        static Identity of(Entry entry) {
            final Anomaly anomaly = entry.anomaly();
            return new Identity(entry.position(), anomaly.path(), anomaly.category(), anomaly.severity(), anomaly.expected(), anomaly.found(),
                    anomaly.message(), anomaly.cycleTarget());
        }
    }
}
