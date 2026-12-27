package re.neotamia.schema.internal;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import re.neotamia.schema.validate.Anomaly;

/**
 * The anomalies of a frame as an immutable list that shares the segments of the frame instead of copying them: the anomalies an alternative of a composition
 * holds.
 *
 * <p>
 * Not an API. A failing composition holds the anomalies of each alternative; when an alternative restates a recursive property, those anomalies hold every
 * level below, and a flat copy per level would be quadratic in the depth. This list keeps the items of the frame (anomalies and shared segments) and reads
 * through them: iterating it by {@link #iterator()} (a for-each loop, a stream) is linear in its size, and never copies; the methods of {@link AbstractList}
 * that read by index ({@code listIterator}, {@code subList}, {@code indexOf}, {@code equals}) count as reads by index. A read by {@link #get(int)} descends the
 * segments by their counts, a cost that grows with the nesting and no memory. Once the reads of one list have visited {@value #STEPS_PER_ANOMALY_BEFORE_COPY}
 * items per anomaly it holds, it copies itself once into an array, linear in its size and kept as long as the list, and every later read takes constant time.
 * The memory a list keeps is then at most an eighth of the work its reads already did: a few reads near the start of each list of a deep report copy nothing,
 * and reading every anomaly by index costs a bounded number of steps per anomaly. A consumer that reads deep into every list of a deeply nested report still
 * keeps one copy per list, quadratic in the depth: it should iterate them instead. Two threads that reach the copy together may each make one: the peak is one
 * copy per such thread, and only one is kept. {@code Anomaly.Alternative} keeps the list as it is, since it never changes.
 */
public final class SharedAnomalies extends AbstractList<Anomaly> {

    private final List<Frame.Item> items;
    private final int size;
    /** The items the reads by index of one list visit, per anomaly of the list, before it copies itself into an array. */
    static final int STEPS_PER_ANOMALY_BEFORE_COPY = 8;

    /** The anomalies in order, copied once the reads have done enough steps; a copy made twice by two threads is the same. */
    private volatile Anomaly[] flat;
    /** The items the reads by index visited so far, counted without synchronization: a count two threads lose only delays the copy. */
    private long steps;

    SharedAnomalies(List<Frame.Item> items, int size) {
        this.items = items;
        this.size = size;
    }

    /** The items the list reads through, for the identity of the anomaly that holds it. */
    List<Frame.Item> items() {
        return items;
    }

    /**
     * The parts of the list, for an operation that visits each shared part once: its anomalies and the shared segments it holds, each segment as a list of the
     * same kind, one instance per segment.
     *
     * @return the parts, each an {@link Anomaly} or a {@link SharedAnomalies}, in order
     */
    public List<Object> parts() {
        final List<Object> parts = new ArrayList<>(items.size());
        for (Frame.Item item : items) {
            parts.add(item instanceof Frame.Leaf leaf ? leaf.anomaly() : Frame.segmentOf(item).view());
        }
        return parts;
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public Anomaly get(int index) {
        Objects.checkIndex(index, size);
        final Anomaly[] copied = flat;
        if (copied != null) return copied[index];
        if (steps < (long) STEPS_PER_ANOMALY_BEFORE_COPY * size) return descend(index);
        final Anomaly[] copy = new Anomaly[size];
        int next = 0;
        for (Anomaly anomaly : this) {
            copy[next++] = anomaly;
        }
        flat = copy;
        return copy[index];
    }

    /** The anomaly at an index, found by descending the segments by their counts. */
    private Anomaly descend(int index) {
        List<Frame.Item> level = items;
        int rest = index;
        int next = 0;
        // The counts of the items add up to the size, so the item that holds the index is always found.
        while (true) {
            final Frame.Item item = level.get(next++);
            steps++;
            if (rest >= item.count()) {
                rest -= item.count();
            } else if (item instanceof Frame.Leaf leaf) {
                return leaf.anomaly();
            } else {
                level = Frame.segmentOf(item).items();
                next = 0;
            }
        }
    }

    @Override
    public Iterator<Anomaly> iterator() {
        return new Iterator<>() {

            private final Deque<Iterator<Frame.Item>> pending = new ArrayDeque<>(List.of(items.iterator()));
            private Anomaly next = advance();

            private Anomaly advance() {
                while (!pending.isEmpty()) {
                    final Iterator<Frame.Item> top = pending.peek();
                    if (!top.hasNext()) {
                        pending.pop();
                        continue;
                    }
                    final Frame.Item item = top.next();
                    if (item instanceof Frame.Leaf leaf) return leaf.anomaly();
                    pending.push(Frame.segmentOf(item).items().iterator());
                }
                return null;
            }

            @Override
            public boolean hasNext() {
                return next != null;
            }

            @Override
            public Anomaly next() {
                if (next == null) throw new NoSuchElementException();
                final Anomaly current = next;
                next = advance();
                return current;
            }
        };
    }
}
