package re.neotamia.schema.internal;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import re.neotamia.schema.validate.Anomaly;

/**
 * The anomalies of a frame as an immutable list that shares the segments of the frame instead of copying them: the anomalies an alternative of a composition
 * holds.
 *
 * <p>
 * Not an API. A failing composition holds the anomalies of each alternative; when an alternative restates a recursive property, those anomalies hold every
 * level below, and a flat copy per level would be quadratic in the depth. This list keeps the items of the frame (anomalies and shared segments) and reads
 * through them: iterating it is linear in its size, and {@link #get(int)} descends the segments by their counts. {@code Anomaly.Alternative} keeps it as it is,
 * since it never changes.
 */
public final class SharedAnomalies extends AbstractList<Anomaly> {

    private final List<Frame.Item> items;
    private final int size;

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
        if (index < 0 || index >= size) throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + size);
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
