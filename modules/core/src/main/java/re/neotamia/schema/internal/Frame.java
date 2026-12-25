package re.neotamia.schema.internal;

import java.util.AbstractList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Severity;

/**
 * The evaluation of one part of a model against one value: its anomalies and its verdict (research.md R9).
 *
 * <p>
 * Not an API. A shape without parts reports straight into the frame of its caller, so a model of spec 001 only ever fills the root frame of a validation. A
 * shape with parts evaluates its own keywords and each part in a frame of its own, under a {@code Join} task of the traversal that
 * {@linkplain #merge(List, Position) merges} them when they are all complete.
 *
 * <p>
 * The <strong>verdict</strong> is decided with the default severities (FR-052): a frame fails as soon as it receives an anomaly whose category has
 * {@code ERROR} as its default severity, whatever the options made of the severity reported. The flag is kept as the anomalies arrive, so no second pass is
 * needed. The list of the anomalies is allocated with the first one.
 *
 * <p>
 * A frame under a {@code Join} <strong>records</strong> the {@link Position} of each anomaly, the place of its emission in the data, which the merge sorts by.
 * Outside any {@code Join} no position is recorded at all, so a model of spec 001 pays nothing for it (SC-006).
 *
 * <p>
 * A recording frame holds <em>items</em>: an anomaly with its position, or a {@link Segment}, the anomalies of a finished check or of a merge, shared by
 * reference. A segment is immutable and covers the positions of one value and its descendants, so a merge moves it as one item when no other part has an
 * anomaly in that range, and keeps one of two references to one segment at one place without looking inside: a {@code Join} at every level of the data, whose
 * parts check the same child, costs a constant amount of work per level instead of the number of anomalies below it. Only a range two parts really share is
 * opened, and only as deep as they differ.
 */
final class Frame {

    private final boolean records;
    /** The anomalies of a frame that records no position. */
    private List<Anomaly> anomalies;
    /** The items of a recording frame, in the order of the data. */
    private List<Item> items;
    private int count;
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
        if (records) {
            append(new Leaf(anomaly, Objects.requireNonNull(position, "A recording frame needs the position of each anomaly.")));
            return;
        }
        if (anomalies == null) anomalies = new ArrayList<>();
        anomalies.add(anomaly);
        count++;
        if (fails(anomaly)) failed = true;
    }

    private void append(Item item) {
        if (items == null) items = new ArrayList<>();
        items.add(item);
        count += item.count();
        if (item.failed()) failed = true;
    }

    private static boolean fails(Anomaly anomaly) {
        return anomaly.category().defaultSeverity() == Severity.ERROR;
    }

    /**
     * Receives the anomalies of the frames of several parts evaluated on one value, as if they were one shape (FR-053): sorted stably by their position, so
     * that the anomalies of a value come before those of its children, the children in data order and, at one position, the parts in the order of the list; an
     * anomaly identical to one already merged at the same position is kept once, at its first occurrence.
     *
     * <p>
     * The frames of the traversal are already in data order, so the merge takes their items in turn instead of sorting them; a frame that is not (built by
     * hand) is sorted first. A recording frame receives the result as one {@link Segment}.
     *
     * @param parts the frames of the parts, each one recording positions, in the order of the parts
     * @param base the position of the value whose parts are merged: every position of the parts is this one or below it
     * @param keys the identities of the anomalies already compared during the validation
     */
    void merge(List<Frame> parts, Position base, Keys keys) {
        final List<Item> merged = Merge.of(parts, keys);
        if (merged.isEmpty()) return;
        if (!records) {
            for (Item item : merged) {
                item.forEachAnomaly(this::add);
            }
            return;
        }
        if (merged.size() == 1 && merged.getFirst() instanceof Segment segment && segment.base().equals(base)) {
            append(segment);
            return;
        }
        append(Segment.of(merged, base));
    }

    /**
     * {@link #merge(List, Position, Keys)} for the tests: at the root position, with a table of identities of its own.
     *
     * @param parts the frames of the parts
     */
    void merge(List<Frame> parts) {
        merge(parts, Position.ROOT, new Keys());
    }

    /**
     * The number of items of the frame, to delimit the range of one check. It is not the number of anomalies of a recording frame: a segment is one item.
     *
     * @return the number of items
     */
    int mark() {
        if (!records) return count;
        return items == null ? 0 : items.size();
    }

    /**
     * Replaces the items received since a mark by one segment, the anomalies of a finished check: kept for its replay, which then shares the segment instead of
     * copying the anomalies.
     *
     * @param from the mark when the check started, below the current one
     * @param base the position of the value of the check
     * @return the segment, now the last item of the frame
     */
    Segment fold(int from, Position base) {
        final List<Item> range = items.subList(from, items.size());
        if (range.size() == 1 && range.getFirst() instanceof Segment only && only.base().equals(base)) return only;
        final Segment segment = Segment.of(new ArrayList<>(range), base);
        range.clear();
        items.add(segment);
        return segment;
    }

    /**
     * Receives the anomalies of a finished check again, at the same place in the data: the replay of the check. The segment is shared, and moved under another
     * position only when the value of the check is now at another place than when it was recorded.
     *
     * @param segment the anomalies of the finished check
     * @param base the position of the value of the check now
     */
    void replay(Segment segment, Position base) {
        append(segment.base().equals(base) ? segment : new Moved(segment, base));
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
     * The anomalies received, in their order of arrival, segments opened in place.
     *
     * @return an unmodifiable list
     */
    List<Anomaly> anomalies() {
        if (!records) return anomalies == null ? List.of() : Collections.unmodifiableList(anomalies);
        final List<Anomaly> flat = new ArrayList<>(count);
        if (items != null) {
            for (Item item : items) {
                item.forEachAnomaly((anomaly, position) -> flat.add(anomaly));
            }
        }
        return Collections.unmodifiableList(flat);
    }

    /**
     * The anomalies received, as a list that shares the segments of the frame: what an alternative of a composition holds. A flat copy would repeat, at every
     * level of a recursion through one alternative, the anomalies of every level below.
     *
     * @return an immutable list, in the order of {@link #anomalies()}
     */
    List<Anomaly> held() {
        if (!records || items == null) return anomalies();
        return new SharedAnomalies(List.copyOf(items), count);
    }

    /**
     * The number of anomalies received.
     *
     * @return the number
     */
    int size() {
        return count;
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
     * The positions of the anomalies, one per anomaly in the same order, for the tests.
     *
     * @return an unmodifiable list; empty when the frame does not record positions
     */
    List<Position> positions() {
        if (items == null) return List.of();
        final List<Position> flat = new ArrayList<>(count);
        for (Item item : items) {
            item.forEachAnomaly((anomaly, position) -> flat.add(position));
        }
        return Collections.unmodifiableList(flat);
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
     * What receives the anomalies of an item, one by one, with their positions.
     */
    @FunctionalInterface
    interface Receiver {

        /**
         * Receives one anomaly.
         *
         * @param anomaly the anomaly
         * @param position its position
         */
        void receive(Anomaly anomaly, Position position);
    }

    /**
     * One item of a recording frame: an anomaly at its position, or a segment of them.
     */
    sealed interface Item permits Leaf, Segment, Moved {

        /** The first position of the item: the one of the anomaly, or the one of the value a segment covers. */
        Position start();

        /** The number of anomalies of the item. */
        int count();

        /** Tells whether the item holds an anomaly of a category that is an error by default. */
        boolean failed();

        /** Gives the anomalies of the item in order, with their positions; iterative, whatever the nesting of the segments. */
        void forEachAnomaly(Receiver receiver);
    }

    /**
     * An anomaly and its position.
     *
     * @param anomaly the anomaly
     * @param position the position
     */
    record Leaf(Anomaly anomaly, Position position) implements Item {

        @Override
        public Position start() {
            return position;
        }

        @Override
        public int count() {
            return 1;
        }

        @Override
        public boolean failed() {
            return fails(anomaly);
        }

        @Override
        public void forEachAnomaly(Receiver receiver) {
            receiver.receive(anomaly, position);
        }
    }

    /**
     * The anomalies of a finished check or of a merge: immutable items in data order, without two identical anomalies at one position, all at the position of
     * one value or below it. Shared by reference by every frame that receives the check again.
     */
    static final class Segment implements Item {

        private final List<Item> items;
        private final Position base;
        private final int count;
        private final boolean failed;
        /** The segments recorded at this base whose anomalies are all in this one: those a merge opened at its base to build it. */
        private final Set<Segment> components;
        /** The digest of the anomalies of the segment, computed once by a table of identities: it depends on their content alone. */
        private Digest digest;
        /** The segment as a list of anomalies, made once. */
        private SharedAnomalies view;

        private Segment(List<Item> items, Position base, Set<Segment> components) {
            this.items = items;
            this.base = base;
            this.components = components;
            int total = 0;
            boolean fails = false;
            for (Item item : items) {
                total += item.count();
                fails |= item.failed();
            }
            this.count = total;
            this.failed = fails;
        }

        static Segment of(List<Item> items, Position base) {
            return new Segment(Collections.unmodifiableList(items), base, Set.of());
        }

        /** Tells whether every anomaly of another segment recorded at the same base is in this one, at the same place. */
        boolean covers(Segment other) {
            return other == this || other.base.equals(base) && components.contains(other);
        }

        /** The position of the value the segment covers. */
        Position base() {
            return base;
        }

        /** The items of the segment, in order. */
        List<Item> items() {
            return items;
        }

        /** The anomalies of the segment as a shared list, one instance per segment, so that a walk of held anomalies visits the segment once. */
        SharedAnomalies view() {
            if (view == null) view = new SharedAnomalies(items, count);
            return view;
        }

        @Override
        public Position start() {
            return base;
        }

        @Override
        public int count() {
            return count;
        }

        @Override
        public boolean failed() {
            return failed;
        }

        @Override
        public void forEachAnomaly(Receiver receiver) {
            walk(this, null, receiver);
        }
    }

    /**
     * A segment received at another position than the one it was recorded at: its positions are moved under the new base when they are read.
     *
     * @param segment the segment
     * @param base the position of its value here
     */
    record Moved(Segment segment, Position base) implements Item {

        @Override
        public Position start() {
            return base;
        }

        @Override
        public int count() {
            return segment.count();
        }

        @Override
        public boolean failed() {
            return segment.failed();
        }

        @Override
        public void forEachAnomaly(Receiver receiver) {
            walk(segment, new Shift(segment.base(), base), receiver);
        }
    }

    /**
     * A move of positions from one base to another, composed when a moved segment holds another one.
     *
     * @param from the base the positions were recorded under
     * @param to the base they are read under
     */
    private record Shift(Position from, Position to) {

        Position apply(Position position) {
            return position.rebase(from, to);
        }
    }

    /**
     * The segment an item that is not a leaf shares: itself, or the one it moves.
     *
     * @param item a segment, or a moved one
     * @return the segment
     */
    static Segment segmentOf(Item item) {
        return item instanceof Moved moved ? moved.segment() : (Segment) item;
    }

    /** Gives the anomalies of a segment in order, opening the segments it holds with an explicit stack. */
    private static void walk(Segment root, Shift shift, Receiver receiver) {
        final Deque<Source> pending = new ArrayDeque<>();
        pending.push(new Source(root, shift));
        while (!pending.isEmpty()) {
            final Source source = pending.peek();
            if (!source.hasNext()) {
                pending.pop();
                continue;
            }
            final Item item = source.next();
            switch (item) {
                case Leaf leaf -> receiver.receive(leaf.anomaly(), leaf.position());
                case Segment segment -> pending.push(new Source(segment, null));
                case Moved moved -> pending.push(new Source(moved.segment(), new Shift(moved.segment().base(), moved.base())));
            }
        }
    }

    /**
     * The items of a segment read in order, their positions moved by a shift when there is one: a segment held inside a moved one is moved too.
     */
    private static final class Source {

        private final Segment segment;
        private final Shift shift;
        private int next;

        Source(Segment segment, Shift shift) {
            this.segment = segment;
            this.shift = shift;
        }

        boolean hasNext() {
            return next < segment.items.size();
        }

        Item next() {
            final Item item = segment.items.get(next++);
            if (shift == null) return item;
            return switch (item) {
                case Leaf leaf -> new Leaf(leaf.anomaly(), shift.apply(leaf.position()));
                case Segment inner -> new Moved(inner, shift.apply(inner.base()));
                case Moved moved -> new Moved(moved.segment(), shift.apply(moved.base()));
            };
        }
    }

    /**
     * The merge of the items of several parts: a k-way merge of their runs, in data order, ties going to the earlier part (research.md R9).
     *
     * <p>
     * At each step the item with the smallest start is taken. A segment is moved as a whole when no other part has an item in its range; a second reference to
     * the same segment at the same place is dropped, since it holds the same anomalies; a segment another part has an item in is opened, and its items take its
     * place in its part. An anomaly is kept unless an identical one was already kept at the same position.
     */
    private static final class Merge {

        /**
         * The parts that still have items, ordered by the position of their head, then by their place in the list: the next item is always at the front, and a
         * step costs a logarithm of the number of parts instead of a scan of all of them. A cursor is out of the queue while its head moves.
         */
        private final PriorityQueue<Cursor> cursors = new PriorityQueue<>(
                Comparator.<Cursor, Position>comparing(cursor -> cursor.head().start()).thenComparingInt(Cursor::index));
        private final Keys keys;
        private final List<Item> out = new ArrayList<>();
        private final Set<Keys.Placed> kept = new HashSet<>();
        /** The position of the last anomaly kept: a segment at that position may hold a copy of it, and is opened. */
        private Position lastKept;
        /**
         * The ranges of the segments opened and not left yet, the innermost on top. When the merge leaves one, its items become one segment that remembers the
         * segments opened at its base, so that the merge of the next level keeps it whole instead of opening it again.
         */
        private final Deque<Range> ranges = new ArrayDeque<>();

        private Merge(List<Cursor> cursors, Keys keys) {
            this.cursors.addAll(cursors);
            this.keys = keys;
        }

        static List<Item> of(List<Frame> parts, Keys keys) {
            final List<Cursor> cursors = new ArrayList<>(parts.size());
            for (Frame part : parts) {
                if (part.mark() > 0) cursors.add(new Cursor(sorted(part.items), cursors.size()));
            }
            if (cursors.isEmpty()) return List.of();
            if (cursors.size() == 1) return cursors.getFirst().rest();
            final Merge merge = new Merge(cursors, keys);
            merge.run();
            return merge.out;
        }

        private void run() {
            while (!cursors.isEmpty()) {
                // The head closest to the start of the data, ties to the earlier part.
                final Cursor first = cursors.poll();
                final Item head = first.head();
                leave(head.start());
                if (head instanceof Leaf leaf) {
                    first.advance();
                    if (kept.add(new Keys.Placed(leaf.position(), keys.of(leaf.anomaly())))) {
                        out.add(leaf);
                        lastKept = leaf.position();
                    }
                } else if (opens(head)) {
                    enter(head);
                    first.open();
                } else {
                    // No other part has an item in its range: the segment holds the only anomalies there.
                    first.advance();
                    out.add(head);
                }
                requeue(first);
            }
            leave(null);
        }

        /** Enters the range of a segment being opened: a new range, or the current one when it is at the same base. */
        private void enter(Item segment) {
            final Range current = ranges.peek();
            final Range range = current != null && current.base().equals(segment.start()) ? current : new Range(segment.start(), out.size(), identities());
            if (range != current) ranges.push(range);
            // Only a segment recorded at this base stands for what the range gathers at its place.
            if (segmentOf(segment).base().equals(segment.start())) range.sources().add(segmentOf(segment));
        }

        /** Leaves the ranges the next position is not in, every range at the end: the items of each become one segment. */
        private void leave(Position next) {
            while (!ranges.isEmpty() && (next == null || !next.isWithin(ranges.peek().base()))) {
                final Range range = ranges.pop();
                final List<Item> items = out.subList(range.mark(), out.size());
                final Segment segment = new Segment(Collections.unmodifiableList(new ArrayList<>(items)), range.base(), range.sources());
                items.clear();
                out.add(segment);
            }
        }

        private static Set<Segment> identities() {
            return Collections.newSetFromMap(new IdentityHashMap<>());
        }

        /** Puts back a cursor whose head moved, unless it has no item left. */
        private void requeue(Cursor cursor) {
            if (cursor.head() != null) cursors.add(cursor);
        }

        /**
         * Tells whether a segment has to be opened: an anomaly was kept at its position, or another part has an item in its range that is neither the same
         * segment at the same place nor a segment it covers (one opened at its base by the merge that built it). Such a covered segment is dropped from its
         * part on the way, since the segment holds all its anomalies, and is the earlier part at their place. The positions kept before the segment are at most
         * its own, so only the last one can be in its range.
         *
         * <p>
         * The positions in the range of a segment follow one another in data order, from its own one: the items of the other parts in that range are the front
         * of the queue, the owner of the segment being out of it.
         */
        private boolean opens(Item segment) {
            final Position base = segment.start();
            if (base.equals(lastKept)) return true;
            while (!cursors.isEmpty() && cursors.peek().head().start().isWithin(base)) {
                final Item other = cursors.peek().head();
                if (other instanceof Leaf || !other.start().equals(base) || !segmentOf(segment).covers(segmentOf(other))) return true;
                final Cursor twin = cursors.poll();
                twin.advance();
                requeue(twin);
            }
            return false;
        }

        /**
         * The items of a frame in data order: as they are when they already are, which is the case of every frame of the traversal, else its anomalies sorted
         * stably by position.
         */
        private static List<Item> sorted(List<Item> items) {
            Item previous = null;
            boolean ordered = true;
            for (Item item : items) {
                if (previous != null
                        && (item.start().compareTo(previous.start()) < 0 || !(previous instanceof Leaf) && item.start().isWithin(previous.start()))) {
                    ordered = false;
                    break;
                }
                previous = item;
            }
            if (ordered) return items;
            final List<Leaf> leaves = new ArrayList<>();
            for (Item item : items) {
                item.forEachAnomaly((anomaly, position) -> leaves.add(new Leaf(anomaly, position)));
            }
            leaves.sort(Comparator.comparing(Leaf::position));
            return new ArrayList<>(leaves);
        }
    }

    /**
     * The range of a segment opened during a merge: its base, the place in the output where it starts, and the segments recorded at its base opened there.
     *
     * @param base the base
     * @param mark the size of the output when the range was entered
     * @param sources the segments it stands for, by identity
     */
    private record Range(Position base, int mark, Set<Segment> sources) {
    }

    /**
     * The items of one part during a merge: a stack of the segments opened in it, the next item on top.
     */
    private static final class Cursor {

        private final Deque<Source> stack = new ArrayDeque<>();
        private final int index;
        private Item head;

        Cursor(List<Item> items, int index) {
            this.index = index;
            stack.push(new Source(Segment.of(items, Position.ROOT), null));
            advance();
        }

        /** The place of the part in the merge, which decides between two heads at one position. */
        int index() {
            return index;
        }

        Item head() {
            return head;
        }

        /** Moves to the next item of the part. */
        void advance() {
            head = null;
            while (!stack.isEmpty()) {
                final Source top = stack.peek();
                if (top.hasNext()) {
                    head = top.next();
                    return;
                }
                stack.pop();
            }
        }

        /** Replaces the segment at the head by its items. */
        void open() {
            stack.push(head instanceof Moved moved
                    ? new Source(moved.segment(), new Shift(moved.segment().base(), moved.base()))
                    : new Source((Segment) head, null));
            advance();
        }

        /** The head and every item after it, for a part merged alone. */
        List<Item> rest() {
            final List<Item> rest = new ArrayList<>();
            while (head != null) {
                rest.add(head);
                advance();
            }
            return rest;
        }
    }

    /**
     * The identities of the anomalies of one validation: what makes two anomalies identical (the same path, category, severity, expectation, found value,
     * message, cycle target and held anomalies), as one canonical key per identity, computed once per anomaly.
     *
     * <p>
     * The held anomalies of a composition are not flattened: each held list is summed up by a {@link Digest} of its anomalies, computed through the segments it
     * shares, each segment once; two keys whose fields and digests are equal compare their held lists anomaly by anomaly, through canonical keys, which only
     * happens for true duplicates. Confined to the thread of its validation, like the frames.
     */
    static final class Keys {

        private final Map<Anomaly, Key> byAnomaly = new IdentityHashMap<>();
        private final Map<Key, Key> interned = new HashMap<>();

        /** Forgets every identity, once the anomalies compared can no longer meet another one in a merge. */
        void clear() {
            if (byAnomaly.isEmpty()) return;
            byAnomaly.clear();
            interned.clear();
        }

        /**
         * The key of an anomaly, computed once per instance. The held anomalies and the segments they share are keyed first, with an explicit stack: a report
         * nested ten thousand times deep has no recursion here.
         *
         * @param anomaly the anomaly
         * @return its canonical key
         */
        Key of(Anomaly anomaly) {
            final Key known = byAnomaly.get(anomaly);
            if (known != null) return known;
            final Deque<Object> pending = new ArrayDeque<>();
            pending.push(anomaly);
            while (!pending.isEmpty()) {
                final Object current = pending.peek();
                if (current instanceof Segment segment) {
                    if (segment.digest == null && ready(segment.items(), pending)) segment.digest = digest(segment.items());
                    if (segment.digest != null) pending.pop();
                    continue;
                }
                final Anomaly next = (Anomaly) current;
                if (byAnomaly.containsKey(next)) {
                    pending.pop();
                    continue;
                }
                final List<List<Anomaly>> held = Held.lists(next);
                boolean ready = true;
                for (List<Anomaly> list : held) {
                    ready &= list instanceof SharedAnomalies shared ? ready(shared.items(), pending) : readyAnomalies(list, pending);
                }
                if (!ready) continue;
                pending.pop();
                final List<Long> digests = new ArrayList<>(2 * held.size());
                for (List<Anomaly> list : held) {
                    final Digest digest = list instanceof SharedAnomalies shared ? digest(shared.items()) : digestOf(list);
                    digests.add(digest.count());
                    digests.add(digest.hash());
                }
                byAnomaly.put(next, interned.computeIfAbsent(new Key(this, next, Held.shape(next), digests, held), key -> key));
            }
            return byAnomaly.get(anomaly);
        }

        /** Tells whether every anomaly and segment of some items is keyed, and pushes those that are not. */
        private boolean ready(List<Item> items, Deque<Object> pending) {
            boolean ready = true;
            for (Item item : items) {
                if (item instanceof Leaf leaf) {
                    ready &= readyAnomalies(List.of(leaf.anomaly()), pending);
                } else if (segmentOf(item).digest == null) {
                    pending.push(segmentOf(item));
                    ready = false;
                }
            }
            return ready;
        }

        private boolean readyAnomalies(List<Anomaly> anomalies, Deque<Object> pending) {
            boolean ready = true;
            for (Anomaly anomaly : anomalies) {
                if (!byAnomaly.containsKey(anomaly)) {
                    pending.push(anomaly);
                    ready = false;
                }
            }
            return ready;
        }

        /** The digest of items whose anomalies and segments are keyed. */
        private Digest digest(List<Item> items) {
            Digest digest = Digest.EMPTY;
            for (Item item : items) {
                digest = digest.then(item instanceof Leaf leaf ? Digest.of(byAnomaly.get(leaf.anomaly())) : segmentOf(item).digest);
            }
            return digest;
        }

        private Digest digestOf(List<Anomaly> anomalies) {
            Digest digest = Digest.EMPTY;
            for (Anomaly anomaly : anomalies) {
                digest = digest.then(Digest.of(byAnomaly.get(anomaly)));
            }
            return digest;
        }

        /** The canonical keys of a list whose anomalies are keyed, read lazily, for the comparison of two held lists. */
        private List<Key> keys(List<Anomaly> anomalies) {
            return new AbstractList<>() {

                @Override
                public Key get(int index) {
                    return byAnomaly.get(anomalies.get(index));
                }

                @Override
                public Iterator<Key> iterator() {
                    final Iterator<Anomaly> each = anomalies.iterator();
                    return new Iterator<>() {

                        @Override
                        public boolean hasNext() {
                            return each.hasNext();
                        }

                        @Override
                        public Key next() {
                            return byAnomaly.get(each.next());
                        }
                    };
                }

                @Override
                public int size() {
                    return anomalies.size();
                }
            };
        }

        /**
         * An anomaly identity at a place in the data.
         *
         * @param position the place
         * @param key the identity
         */
        record Placed(Position position, Key key) {
        }
    }

    /**
     * The anomalies of a sequence summed up so that the digest of two sequences one after the other comes from their digests alone: their number, and a
     * polynomial hash of their keys, with the power of the base the sequence spans. The grouping of the anomalies into segments does not change it.
     *
     * @param count the number of anomalies
     * @param hash the hash
     * @param power the base raised to the number of anomalies
     */
    record Digest(long count, long hash, long power) {

        private static final long BASE = 0x9E3779B97F4A7C15L;

        static final Digest EMPTY = new Digest(0, 0, 1);

        static Digest of(Key key) {
            return new Digest(1, key.hashCode(), BASE);
        }

        Digest then(Digest next) {
            return new Digest(count + next.count, hash * next.power + next.hash, power * next.power);
        }
    }

    /**
     * The identity of an anomaly: its fields, the shape of what it holds (the indexes of its alternatives, the key and index of its selection) and the digest
     * of each list of held anomalies; two keys equal on all of these compare their held lists through the canonical keys of their anomalies.
     */
    static final class Key {

        private final Keys keys;
        private final List<Object> fields;
        private final List<List<Anomaly>> held;
        private final int hash;

        Key(Keys keys, Anomaly anomaly, List<Object> shape, List<Long> digests, List<List<Anomaly>> held) {
            this.keys = keys;
            this.fields = Arrays.asList(anomaly.path(), anomaly.category(), anomaly.severity(), anomaly.expected(), anomaly.found(), anomaly.message(),
                    anomaly.cycleTarget(), shape, digests);
            this.held = held;
            this.hash = fields.hashCode();
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key that && hash == that.hash && fields.equals(that.fields) && canonical().equals(that.canonical());
        }

        /** The held lists as the canonical keys of their anomalies. */
        private List<List<Key>> canonical() {
            return held.stream().map(keys::keys).toList();
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }

    /**
     * The anomalies an anomaly holds, for its identity: the list of each alternative in order, then the one of its selection, and the shape that places them
     * (the index of each alternative and its number of anomalies, the key and the index of the selection).
     */
    private static final class Held {

        private Held() {}

        static List<List<Anomaly>> lists(Anomaly anomaly) {
            if (anomaly.alternatives().isEmpty() && anomaly.selection().isEmpty()) return List.of();
            final List<List<Anomaly>> held = new ArrayList<>();
            anomaly.alternatives().forEach(alternative -> held.add(alternative.anomalies()));
            anomaly.selection().ifPresent(selection -> held.add(selection.anomalies()));
            return held;
        }

        static List<Object> shape(Anomaly anomaly) {
            if (anomaly.alternatives().isEmpty() && anomaly.selection().isEmpty()) return List.of();
            final List<Object> shape = new ArrayList<>();
            anomaly.alternatives().forEach(alternative -> {
                shape.add(alternative.index());
                shape.add(alternative.anomalies().size());
            });
            anomaly.selection().ifPresent(selection -> {
                shape.add(selection.key());
                shape.add(selection.alternative());
            });
            return shape;
        }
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
         * Tells whether this position is the one of a value or of one of its descendants.
         *
         * @param ancestor the position of the value
         * @return {@code true} if this position is {@code ancestor} or below it; the walk is as long as the distance between them
         */
        boolean isWithin(Position ancestor) {
            if (depth < ancestor.depth) return false;
            Position current = this;
            while (current.depth > ancestor.depth) current = current.parent;
            return current == ancestor || current.equals(ancestor);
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
}
