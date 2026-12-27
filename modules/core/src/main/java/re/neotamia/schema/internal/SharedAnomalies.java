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
 * through them: iterating it is linear in its size, and never copies. A read by {@link #get(int)} descends the segments by their counts, a cost that grows with
 * the nesting and no memory, so that reading one anomaly of each list of a deep report copies nothing; from the {@value #READS_BEFORE_COPY}th read of one list,
 * it copies that list once into an array, linear in its size and kept as long as the list, and every later read takes constant time. A walk over the lists of a
 * deeply nested report iterates them. {@code Anomaly.Alternative} keeps the list as it is, since it never changes.
 */
public final class SharedAnomalies extends AbstractList<Anomaly> {

    private final List<Frame.Item> items;
    private final int size;
    /** The number of reads by index of one list from which it copies itself into an array. */
    static final int READS_BEFORE_COPY = 8;

    /** The anomalies in order, copied at the read {@link #READS_BEFORE_COPY}; a copy made twice by two threads is the same. */
    private volatile Anomaly[] flat;
    /** The reads by index so far, counted without synchronization: a count two threads lose only delays the copy. */
    private int reads;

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
        if (++reads < READS_BEFORE_COPY) return descend(index);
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
