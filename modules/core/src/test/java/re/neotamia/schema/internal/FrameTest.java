package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.Path;
import re.neotamia.schema.validate.Severity;
import re.neotamia.schema.validate.ValidationOptions;

/**
 * The frame of research.md R9: the evaluation of one part, its verdict with the default severities, the merge of the parts in data order and the deduplication.
 */
class FrameTest {

    @Test
    void decidesTheVerdictWithTheDefaultSeverities() {
        final Frame warned = new Frame(false);
        warned.add(anomaly(Path.root(), Category.DECIMAL_FOR_INTEGER, Severity.ERROR, "integer"), null);

        assertEquals(Frame.Verdict.PASS, warned.verdict(), "a category whose default is WARNING never fails a frame, even raised to ERROR");
        assertEquals(Severity.ERROR, warned.anomalies().getFirst().severity(), "the reported severity is the one of the options");

        final Frame failed = new Frame(false);
        failed.add(anomaly(Path.root(), Category.WRONG_TYPE, Severity.WARNING, "integer"), null);

        assertEquals(Frame.Verdict.FAIL, failed.verdict(), "a category whose default is ERROR fails a frame, even lowered to WARNING");
        assertEquals(Severity.WARNING, failed.anomalies().getFirst().severity());

        final Frame empty = new Frame(false);
        assertEquals(Frame.Verdict.PASS, empty.verdict(), "a frame without anomaly passes");
        assertEquals(List.of(), empty.anomalies(), "and holds nothing");
        assertEquals(0, empty.size());
    }

    @Test
    void keepsTheVerdictAsTheAnomaliesArrive() {
        final Frame frame = new Frame(false);
        frame.add(anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text"), null);
        frame.add(anomaly(Path.root(), Category.DECIMAL_FOR_INTEGER, Severity.WARNING, "integer"), null);

        assertEquals(Frame.Verdict.FAIL, frame.verdict(), "a later warning does not clear a failure");
        assertEquals(2, frame.size());
    }

    @Test
    void mergesThePartsInDataOrder() {
        final Frame.Position value = Frame.Position.ROOT;
        final Frame own = new Frame(true);
        own.add(anomaly(Path.root().key("b"), Category.WRONG_TYPE, Severity.ERROR, "text"), value.child(1));
        own.add(anomaly(Path.root(), Category.INVALID_SIZE, Severity.ERROR, "size >= 3"), value);
        final Frame part = new Frame(true);
        part.add(anomaly(Path.root().key("a").index(0), Category.WRONG_TYPE, Severity.ERROR, "integer"), value.child(0).child(0));
        part.add(anomaly(Path.root().key("b"), Category.OUT_OF_RANGE, Severity.ERROR, ">= 1"), value.child(1));
        part.add(anomaly(Path.root(), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), value);
        part.add(anomaly(Path.root().key("a"), Category.INVALID_SIZE, Severity.ERROR, "size <= 1"), value.child(0));

        final Frame target = new Frame(false);
        target.merge(List.of(own, part));

        assertEquals(List.of("$ invalid-size", "$ not-in-enum", "$.a invalid-size", "$.a[0] wrong-type", "$.b wrong-type", "$.b out-of-range"),
                render(target.anomalies()), "the value before its children, the children in data order, at one position the parts in their order");
        assertEquals(Frame.Verdict.FAIL, target.verdict(), "the merge carries the verdict");
        assertEquals(List.of(), target.positions(), "a target outside a Join records no position");
    }

    @Test
    void keepsThePositionOfTheEntryOfANonTextKey() {
        // The anomaly of a non-text key is reported at the path of the map, in the place of its entry (spec 001).
        final Frame own = new Frame(true);
        own.add(anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text key"), Frame.Position.ROOT.child(2));
        final Frame part = new Frame(true);
        part.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "integer"), Frame.Position.ROOT.child(0));
        part.add(anomaly(Path.root(), Category.INVALID_SIZE, Severity.ERROR, "size >= 4"), Frame.Position.ROOT);
        final Frame target = new Frame(true);
        target.merge(List.of(own, part));

        assertEquals(List.of("$ invalid-size", "$.a wrong-type", "$ wrong-type"), render(target.anomalies()), "the key keeps the place of its entry");
        assertEquals(List.of(Frame.Position.ROOT, Frame.Position.ROOT.child(0), Frame.Position.ROOT.child(2)), target.positions(),
                "a recording target keeps the positions, for the Join above it");
    }

    @Test
    void keepsIdenticalAnomaliesOnce() {
        final Frame.Position at = Frame.Position.ROOT.child(0);
        final Anomaly first = anomaly(Path.root().key("port"), Category.WRONG_TYPE, Severity.ERROR, "integer");
        final Frame left = new Frame(true);
        left.add(first, at);
        final Frame right = new Frame(true);
        right.add(anomaly(Path.root().key("port"), Category.WRONG_TYPE, Severity.ERROR, "integer"), at);
        right.add(anomaly(Path.root().key("port"), Category.WRONG_TYPE, Severity.WARNING, "integer"), at);
        right.add(anomaly(Path.root().key("port"), Category.WRONG_TYPE, Severity.ERROR, "decimal"), at);
        right.add(anomaly(Path.root().key("port"), Category.WRONG_TYPE, Severity.ERROR, "integer"), Frame.Position.ROOT.child(1));
        right.add(anomaly(Path.root().key("host"), Category.WRONG_TYPE, Severity.ERROR, "integer"), at);
        right.add(Anomaly.builder(Path.root().key("port"), Category.WRONG_TYPE).expected("integer").found("\"x\"").message("Another sentence.").build(), at);
        right.add(Anomaly.builder(Path.root().key("port"), Category.WRONG_TYPE).expected("integer").found("\"y\"").build(), at);
        right.add(Anomaly.builder(Path.root().key("port"), Category.CYCLIC_VALUE).expected("acyclic value").foundCycle("list", Path.root()).build(), at);
        right.add(Anomaly.builder(Path.root().key("port"), Category.CYCLIC_VALUE).expected("acyclic value").foundCycle("list", Path.root()).build(), at);
        right.add(Anomaly.builder(Path.root().key("port"), Category.CYCLIC_VALUE).expected("acyclic value").found("list (cycle to $)").build(), at);
        final Frame target = new Frame(false);
        target.merge(List.of(left, right));

        assertEquals(9, target.size(), "only the copies of the same anomaly at the same position are dropped");
        assertTrue(target.anomalies().getFirst() == first, "the first occurrence is kept");
        assertEquals(List.of("$.port wrong-type", "$.port wrong-type", "$.port wrong-type", "$.host wrong-type", "$.port wrong-type", "$.port wrong-type",
                "$.port cyclic-value", "$.port cyclic-value", "$.port wrong-type"), render(target.anomalies()));
        assertEquals(Severity.WARNING, target.anomalies().get(1).severity(), "another severity is another anomaly");
        assertTrue(target.anomalies().get(6).cycleTarget().isPresent(), "a cycle target is part of the identity");
        assertFalse(target.anomalies().get(7).cycleTarget().isPresent(), "the same rendering without a cycle target is another anomaly");
    }

    @Test
    void recordsNoPositionOutsideAJoin() {
        final Traversal traversal = new Traversal(SchemaDocument.of(Schemas.object().property("a", Schemas.list(Schemas.integer())).build()),
                ValidationOptions.defaults());
        final Frame frame = traversal.evaluate(Map.of("a", List.of("x", "y"), "b", 1));

        assertEquals(3, frame.size(), "a model of spec 001 reports in the root frame");
        assertFalse(frame.records(), "outside a Join the frame records no position");
        assertEquals(List.of(), frame.positions());
        assertEquals(Frame.Verdict.FAIL, frame.verdict());
    }

    @Test
    void aJoinRemembersACleanContainerOnlyOnceItsPartsPass() {
        final Schema schema = Schemas.object().open().dependentSchema("a", Schemas.object().open().required("b")).build();
        final Traversal traversal = new Traversal(SchemaDocument.of(schema), ValidationOptions.defaults());
        final Map<String, Object> clean = Map.of("a", 1, "b", 2);
        final Map<String, Object> failing = Map.of("a", 1);

        assertTrue(traversal.remembersClean(clean, clean, schema), "the Join of a clean object remembers it for its shape");
        assertFalse(traversal.remembersClean(failing, failing, schema), "the own keywords pass, the dependent shape does not: not remembered");
        assertFalse(traversal.remembersClean(Map.of("b", 1), Map.of(), schema), "another container is not remembered");
    }

    @Test
    void remembersOnlyAContainerAsClean() {
        final Schema text = Schemas.string().allOf(Schemas.string().minLength(1)).build();
        final Traversal traversal = new Traversal(SchemaDocument.of(text), ValidationOptions.defaults());
        final String value = "abc";

        assertTrue(traversal.validate(value).isSuccess());
        assertFalse(traversal.remembersClean(value, value, text), "a Join of a scalar remembers nothing: only a container is met again by identity");
        final Schema list = Schemas.list(Schemas.string()).allOf(Schemas.list(Schemas.any())).build();
        final List<Object> items = List.of("a");
        assertTrue(new Traversal(SchemaDocument.of(list), ValidationOptions.defaults()).remembersClean(items, items, list),
                "the Join of a clean list remembers it");
    }

    @Test
    void replaysTheAnomaliesOfAnotherFrame() {
        final Frame.Position old = Frame.Position.ROOT.child(1);
        final Frame source = new Frame(true);
        source.add(anomaly(Path.root().key("before"), Category.WRONG_TYPE, Severity.ERROR, "text"), Frame.Position.ROOT);
        final int mark = source.mark();
        source.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), old);
        source.add(anomaly(Path.root().key("a").index(0), Category.WRONG_TYPE, Severity.ERROR, "text"), old.child(0));
        final Frame.Segment check = source.fold(mark, old);
        assertEquals(2, source.mark(), "the range of the finished check is one item of its frame");
        assertEquals(3, source.size(), "which still holds every anomaly");
        assertTrue(check == source.fold(1, old), "a range already folded is not folded again");

        final Frame same = new Frame(true);
        same.replay(check, Frame.Position.ROOT.child(1));
        assertEquals(List.of("$.a wrong-type", "$.a[0] wrong-type"), render(same.anomalies()), "the range of the finished check only");
        assertTrue(same.positions().get(1) == source.positions().get(2), "an equal base reuses the recorded positions");
        assertEquals(Frame.Verdict.FAIL, same.verdict(), "and carries its verdict");

        final Frame moved = new Frame(true);
        moved.replay(check, Frame.Position.ROOT.child(5).child(2));
        assertEquals(List.of(Frame.Position.ROOT.child(5).child(2), Frame.Position.ROOT.child(5).child(2).child(0)), moved.positions(),
                "another base moves them under it");
        final Frame outer = new Frame(true);
        outer.add(anomaly(Path.root(), Category.INVALID_SIZE, Severity.ERROR, "size >= 3"), Frame.Position.ROOT.child(5));
        outer.replay(check, Frame.Position.ROOT.child(5).child(2));
        final Frame.Segment wrapping = outer.fold(0, Frame.Position.ROOT.child(5));
        final Frame twice = new Frame(true);
        twice.replay(wrapping, Frame.Position.ROOT.child(7));
        assertEquals(List.of(Frame.Position.ROOT.child(7), Frame.Position.ROOT.child(7).child(2), Frame.Position.ROOT.child(7).child(2).child(0)),
                twice.positions(), "a moved segment inside a moved one moves under both");

        Frame.Position deep = Frame.Position.ROOT;
        for (int level = 0; level < 100_000; level++) {
            deep = deep.child(0);
        }
        assertEquals(100_001, deep.rebase(Frame.Position.ROOT, Frame.Position.ROOT.child(3)).toString().split(",").length,
                "a rebase is iterative: no recursion per level");
    }

    @Test
    void sharesASegmentInsteadOfCopyingIt() {
        final Frame.Position child = Frame.Position.ROOT.child(0);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        inner.add(anomaly(Path.root().key("a").index(1), Category.WRONG_TYPE, Severity.ERROR, "text"), child.child(1));
        final Frame.Segment check = inner.fold(0, child);
        final Frame own = new Frame(true);
        own.replay(check, child);
        own.add(anomaly(Path.root().key("b"), Category.WRONG_TYPE, Severity.ERROR, "integer"), Frame.Position.ROOT.child(1));
        final Frame part = new Frame(true);
        part.replay(check, child);
        part.add(anomaly(Path.root().key("b"), Category.OUT_OF_RANGE, Severity.ERROR, ">= 1"), Frame.Position.ROOT.child(1));

        final Frame target = new Frame(true);
        target.merge(List.of(own, part));
        assertEquals(List.of("$.a wrong-type", "$.a[1] wrong-type", "$.b wrong-type", "$.b out-of-range"), render(target.anomalies()),
                "two references to one segment at one place are one");

        final Frame interleaved = new Frame(true);
        interleaved.add(anomaly(Path.root().key("a"), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), child);
        interleaved.add(anomaly(Path.root().key("a").index(0), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), child.child(0));
        interleaved.add(anomaly(Path.root().key("a").index(1), Category.WRONG_TYPE, Severity.ERROR, "text"), child.child(1));
        final Frame opened = new Frame(false);
        opened.merge(List.of(own, interleaved));
        assertEquals(List.of("$.a wrong-type", "$.a not-in-enum", "$.a[0] not-in-enum", "$.a[1] wrong-type", "$.b wrong-type"), render(opened.anomalies()),
                "a segment another part has an anomaly in is opened, and its copies dropped");

        final Frame before = new Frame(true);
        before.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        final Frame after = new Frame(false);
        after.merge(List.of(before, part));
        assertEquals(List.of("$.a wrong-type", "$.a[1] wrong-type", "$.b out-of-range"), render(after.anomalies()),
                "a segment after an anomaly kept at its position is opened, so a copy of that anomaly inside it is dropped");

        final Frame unordered = new Frame(true);
        unordered.replay(check, child);
        unordered.add(anomaly(Path.root().key("a").index(0), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), child.child(0));
        final Frame sorted = new Frame(false);
        sorted.merge(List.of(unordered, new Frame(true)));
        assertEquals(List.of("$.a wrong-type", "$.a[0] not-in-enum", "$.a[1] wrong-type"), render(sorted.anomalies()),
                "an anomaly inside the range of a segment before it is sorted into it");
    }

    @Test
    void keepsOnceTheAnomaliesOfASegmentReopenedInAnotherPart() {
        final Frame.Position child = Frame.Position.ROOT.child(0);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        inner.add(anomaly(Path.root().key("a").index(1), Category.WRONG_TYPE, Severity.ERROR, "text"), child.child(1));
        final Frame.Segment check = inner.fold(0, child);
        final Frame first = new Frame(true);
        first.replay(check, child);
        final Frame second = new Frame(true);
        second.add(anomaly(Path.root().key("a"), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), child);
        second.replay(check, child);

        final Frame target = new Frame(false);
        target.merge(List.of(first, second));

        assertEquals(List.of("$.a wrong-type", "$.a not-in-enum", "$.a[1] wrong-type"), render(target.anomalies()),
                "the segment of the first part is opened for the anomaly of the second, whose own copy is opened after it and keeps nothing");
    }

    @Test
    void mergesMovedSegments() {
        final Frame.Position recorded = Frame.Position.ROOT.child(3);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), recorded);
        inner.add(anomaly(Path.root().key("a").index(0), Category.WRONG_TYPE, Severity.ERROR, "text"), recorded.child(0));
        final Frame.Segment leaf = inner.fold(0, recorded);
        final Frame outer = new Frame(true);
        outer.replay(leaf, recorded);
        final Frame.Segment wrapping = outer.fold(0, recorded);
        final Frame.Position here = Frame.Position.ROOT.child(0);
        final Frame moved = new Frame(true);
        moved.replay(wrapping, here);
        final Frame twin = new Frame(true);
        twin.replay(wrapping, here);
        final Frame other = new Frame(true);
        other.add(anomaly(Path.root().key("a").index(0), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), here.child(0));

        final Frame shared = new Frame(true);
        shared.merge(List.of(moved, twin));
        assertEquals(List.of(here, here.child(0)), shared.positions(), "a moved segment and its twin are one, at their new place");
        final Frame opened = new Frame(true);
        opened.merge(List.of(moved, other));
        assertEquals(List.of("$.a wrong-type", "$.a[0] wrong-type", "$.a[0] not-in-enum"), render(opened.anomalies()), "a moved segment opened in place");
        assertEquals(List.of(here, here.child(0), here.child(0)), opened.positions());

        final Frame.Position below = recorded.child(1);
        final Frame deeper = new Frame(true);
        deeper.add(anomaly(Path.root().key("b"), Category.WRONG_TYPE, Severity.ERROR, "text"), below);
        final Frame.Segment nested = deeper.fold(0, below);
        final Frame holder = new Frame(true);
        holder.add(anomaly(Path.root(), Category.INVALID_SIZE, Severity.ERROR, "size >= 3"), recorded);
        holder.replay(nested, below);
        final Frame.Segment wrapper = holder.fold(0, recorded);
        final Frame read = new Frame(true);
        read.replay(wrapper, here);
        assertEquals(List.of(here, here.child(1)), read.positions(), "a segment held as it is inside a moved one moves with it");

        final Frame same = new Frame(true);
        same.replay(nested, below);
        final Frame inside = new Frame(true);
        inside.replay(nested, below.child(4));
        final Frame both = new Frame(false);
        both.merge(List.of(same, inside));
        assertEquals(2, both.size(), "one segment at two places is opened, not taken for its twin");
    }

    @Test
    void keepsTheSegmentOfASinglePartAsItIs() {
        final Frame.Position child = Frame.Position.ROOT.child(0);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.DECIMAL_FOR_INTEGER, Severity.WARNING, "integer"), Frame.Position.ROOT);
        final Frame.Segment warned = inner.fold(0, Frame.Position.ROOT);
        final Frame part = new Frame(true);
        part.replay(warned, Frame.Position.ROOT);

        assertEquals(Frame.Verdict.PASS, part.verdict(), "a segment of warnings only does not fail the frame it is appended to");
        final Frame target = new Frame(true);
        target.merge(List.of(part, new Frame(true)));
        assertEquals(List.of("$.a decimal-for-integer"), render(target.anomalies()), "the one segment of the merge at its base is kept as it is");
        assertEquals(Frame.Verdict.PASS, target.verdict());

        final Frame inside = new Frame(true);
        inside.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        final Frame.Segment below = inside.fold(0, child);
        final Frame holder = new Frame(true);
        holder.replay(below, child);
        final Frame wrapped = new Frame(true);
        wrapped.merge(List.of(holder));
        assertEquals(List.of(child), wrapped.positions(), "one segment below the base is wrapped in a segment at the base");
        assertEquals(Frame.Verdict.FAIL, wrapped.verdict());

        assertEquals(List.of(), new Frame(true).anomalies(), "a recording frame without anomaly");
        assertEquals(List.of(), new Frame(true).positions());
    }

    @Test
    void mergesManyPartsWithoutScanningTheExhaustedOnes() {
        final List<Frame> parts = new ArrayList<>();
        for (int index = 0; index < 50_000; index++) {
            final Frame part = new Frame(true);
            part.add(anomaly(Path.root().index(index), Category.WRONG_TYPE, Severity.ERROR, "text"), Frame.Position.ROOT.child(index % 7));
            parts.add(part);
        }
        final Frame target = new Frame(false);

        assertTimeoutPreemptively(Duration.ofSeconds(2), () -> target.merge(parts), "one step per anomaly, not one scan of every part per anomaly");
        assertEquals(50_000, target.size());
        final List<Anomaly> merged = target.anomalies();
        assertEquals("$[0]", merged.getFirst().path().toString(), "the parts at the first place, in their order");
        assertEquals("$[7]", merged.get(1).path().toString());
        assertEquals("$[6]", merged.get(42_858).path().toString(), "then the second place, and so on");
    }

    @Test
    void coversTheSegmentsAMergeOpenedAtItsBase() {
        final Frame.Position base = Frame.Position.ROOT;
        final Frame first = new Frame(true);
        first.add(anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text"), base.child(0));
        final Frame.Segment left = first.fold(0, base);
        final Frame second = new Frame(true);
        second.add(anomaly(Path.root(), Category.NOT_IN_ENUM, Severity.ERROR, "one of: 1"), base.child(0));
        final Frame.Segment right = second.fold(0, base);
        final Frame partLeft = new Frame(true);
        partLeft.replay(left, base);
        final Frame partRight = new Frame(true);
        partRight.replay(right, base);
        final Frame merged = new Frame(true);
        merged.merge(List.of(partLeft, partRight));
        final Frame.Segment both = merged.fold(0, base);

        assertTrue(both.covers(left), "a segment opened at the base of the merge");
        assertTrue(both.covers(right));
        assertTrue(both.covers(both), "a segment covers itself");
        assertFalse(left.covers(right), "two folded checks cover nothing but themselves");
        final Frame elsewhere = new Frame(true);
        elsewhere.add(anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text"), base.child(1).child(0));
        assertFalse(both.covers(elsewhere.fold(0, base.child(1))), "nor a segment at another base");

        final Frame again = new Frame(true);
        again.replay(right, base);
        final Frame twice = new Frame(false);
        twice.merge(List.of(merged, again));
        assertEquals(List.of("$ wrong-type", "$ not-in-enum"), render(twice.anomalies()), "a covered segment met again adds nothing");
    }

    @Test
    void holdsItsAnomaliesAsAListThatSharesItsSegments() {
        final Frame.Position child = Frame.Position.ROOT.child(0);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        inner.add(anomaly(Path.root().key("a").index(0), Category.WRONG_TYPE, Severity.ERROR, "text"), child.child(0));
        final Frame.Segment segment = inner.fold(0, child);
        final Frame frame = new Frame(true);
        frame.add(anomaly(Path.root(), Category.INVALID_SIZE, Severity.ERROR, "size >= 3"), Frame.Position.ROOT);
        frame.replay(segment, child);
        frame.replay(segment, Frame.Position.ROOT.child(1));
        frame.add(anomaly(Path.root().key("z"), Category.WRONG_TYPE, Severity.ERROR, "text"), Frame.Position.ROOT.child(2));

        final List<Anomaly> held = frame.held();

        assertEquals(frame.anomalies(), held, "the same anomalies, in the same order");
        assertEquals(6, held.size());
        assertEquals("$.a[0]", held.get(4).path().toString(), "read through a moved segment");
        assertEquals("$.z", held.get(5).path().toString());
        assertEquals("$", held.getFirst().path().toString());
        final List<Anomaly> iterated = new ArrayList<>(held);
        // Every read visits at least one item, so these rounds descend until the reads have done enough steps, then read the copy.
        for (int round = 0; round < SharedAnomalies.STEPS_PER_ANOMALY_BEFORE_COPY + 1; round++) {
            for (int index = 0; index < 6; index++) {
                assertSame(iterated.get(index), held.get(index), "read by index as when iterated, descending then copied, at " + index);
            }
        }
        assertThrows(IndexOutOfBoundsException.class, () -> held.get(6));
        assertThrows(IndexOutOfBoundsException.class, () -> held.get(-1));
        final Iterator<Anomaly> each = held.iterator();
        for (int index = 0; index < 6; index++) each.next();
        assertFalse(each.hasNext());
        assertThrows(NoSuchElementException.class, each::next);
        assertThrows(UnsupportedOperationException.class, () -> held.add(held.getFirst()), "immutable");
        assertTrue(held instanceof SharedAnomalies);
        assertEquals(List.of(), new Frame(true).held(), "a frame without anomaly holds none");
        final Frame flat = new Frame(false);
        flat.add(anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text"), null);
        assertEquals(flat.anomalies(), flat.held(), "a frame outside a Join holds its plain list");
    }

    @Test
    void makesOneViewOfASegmentWhenTwoThreadsAskForItTogether() throws Exception {
        final Frame.Position child = Frame.Position.ROOT.child(0);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        final Frame.Segment segment = inner.fold(0, child);
        final SharedAnomalies[] seen = new SharedAnomalies[1];
        final Thread other = new Thread(() -> seen[0] = segment.view());
        final SharedAnomalies made;

        // The other thread finds no view and waits for the lock, which this thread holds while it makes the view.
        synchronized (segment) {
            other.start();
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
                while (other.getState() != Thread.State.BLOCKED) Thread.onSpinWait();
            });
            made = segment.view();
        }
        other.join(5_000);

        assertSame(made, seen[0], "the waiting thread takes the view made meanwhile");
        assertSame(made, segment.view());
    }

    @Test
    void keysTheHeldListsOfAnAnomalyThroughTheirSegments() {
        final Frame.Position child = Frame.Position.ROOT.child(0);
        final Frame inner = new Frame(true);
        inner.add(anomaly(Path.root().key("a"), Category.WRONG_TYPE, Severity.ERROR, "text"), child);
        final Frame.Segment segment = inner.fold(0, child);
        final Frame frame = new Frame(true);
        frame.replay(segment, child);
        final Frame other = new Frame(true);
        other.replay(segment, child);
        final Anomaly shared = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, frame.held())
                .alternative(1, frame.held()).build();
        final Anomaly same = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, other.held())
                .alternative(1, other.held()).build();
        final Anomaly flat = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, frame.anomalies())
                .alternative(1, frame.anomalies()).build();
        final Frame.Keys keys = new Frame.Keys();

        assertTrue(keys.of(shared) == keys.of(same), "two lists over one segment hold the same anomalies");
        assertTrue(keys.of(shared) == keys.of(flat), "and so does a flat copy: the digest does not see the segments");

        final Frame.Key key = keys.of(shared);
        final Frame.Key forged = new Frame.Key(keys, shared, List.of(0, 1, 1, 1), List.of(1L, 0L, 1L, 0L), List.of(List.of(), List.of()));
        final Frame.Key twin = new Frame.Key(keys, shared, List.of(0, 1, 1, 1), List.of(1L, 0L, 1L, 0L), List.of(List.of(), List.of()));
        final Frame.Key held = new Frame.Key(keys, shared, List.of(0, 1, 1, 1), List.of(1L, 0L, 1L, 0L), List.of(frame.held(), frame.held()));
        assertEquals(forged, twin, "equal fields and equal held anomalies");
        assertNotEquals(forged, held, "equal fields and digests, other held anomalies: compared one by one");
        assertNotEquals(key, forged);
    }

    @Test
    void keysAnAnomalyByWhatMakesItIdentical() {
        final Frame.Keys keys = new Frame.Keys();
        final Anomaly anomaly = anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text");
        final Anomaly same = anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "text");
        final Anomaly held = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, List.of(anomaly, anomaly)).build();
        final Anomaly heldSame = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, List.of(same, same)).build();
        final Anomaly heldOther = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1)
                .alternative(0, List.of(same, anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "integer"))).build();
        final Anomaly selected = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, List.of(same, same))
                .selection(Anomaly.Selection.selected("type", 0)).build();

        assertTrue(keys.of(anomaly) == keys.of(anomaly), "computed once per instance");
        assertTrue(keys.of(anomaly) == keys.of(same), "two equal anomalies have one key");
        assertTrue(keys.of(held) == keys.of(heldSame), "and so do two equal held anomalies");
        assertNotEquals(keys.of(held), keys.of(heldOther), "another held anomaly is another key");
        assertNotEquals(keys.of(held), keys.of(selected), "and so is a selection");
        assertNotEquals(keys.of(held), keys.of(anomaly));
        assertNotEquals(keys.of(anomaly), (Object) "key");
        assertEquals(keys.of(anomaly).hashCode(), keys.of(same).hashCode());
        final Anomaly aa = Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("Aa").found("1").message("M.").build();
        final Anomaly bb = Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("BB").found("1").message("M.").build();
        assertEquals(keys.of(aa).hashCode(), keys.of(bb).hashCode(), "\"Aa\" and \"BB\" share a hash");
        assertNotEquals(keys.of(aa), keys.of(bb), "two keys of one hash are still compared field by field");
        for (Anomaly different : List.of(anomaly(Path.root().key("x"), Category.WRONG_TYPE, Severity.ERROR, "text"),
                anomaly(Path.root(), Category.NOT_IN_ENUM, Severity.ERROR, "text"), anomaly(Path.root(), Category.WRONG_TYPE, Severity.WARNING, "text"),
                anomaly(Path.root(), Category.WRONG_TYPE, Severity.ERROR, "integer"),
                Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("text").found("\"y\"").build(),
                Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("text").found("\"x\"").message("Other.").build(),
                Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("text").foundCycle("list", Path.root()).build())) {
            assertNotEquals(keys.of(anomaly), keys.of(different), different::toString);
        }
        final Anomaly fresh = anomaly(Path.root().key("f"), Category.WRONG_TYPE, Severity.ERROR, "text");
        final Anomaly twice = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1).alternative(0, List.of(fresh, fresh)).build();
        assertTrue(keys.of(twice) != null, "an anomaly held twice is keyed once");
        final Anomaly unselected = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1)
                .selection(Anomaly.Selection.unselected("type", List.of(fresh))).build();
        assertNotEquals(keys.of(twice), keys.of(unselected), "a selection without alternative has a shape of its own");
        keys.clear();
        keys.clear();
        assertTrue(keys.of(same) != null, "a cleared table keys again");
    }

    @Test
    void comparesPositionsLikeTheData() {
        final Frame.Position root = Frame.Position.ROOT;

        assertTrue(root.compareTo(root.child(0)) < 0, "a value before its children");
        assertTrue(root.child(0).child(5).compareTo(root.child(1)) < 0, "the descendants of a child before the next child");
        assertTrue(root.child(2).compareTo(root.child(10)) < 0, "the indexes as numbers");
        assertEquals(0, root.child(3).child(1).compareTo(Frame.Position.ROOT.child(3).child(1)), "two positions built apart are equal");
        assertEquals(root.child(3).child(1), Frame.Position.ROOT.child(3).child(1));
        assertEquals(root.child(3).child(1).hashCode(), Frame.Position.ROOT.child(3).child(1).hashCode());
        assertNotEquals(root.child(3), root.child(3).child(1));
        final Frame.Position same = root.child(4);
        assertTrue(same.equals(same), "a position equals itself");
        assertEquals(root.child(0).child(31).hashCode(), root.child(1).child(0).hashCode(), "two positions of one hash");
        assertNotEquals(root.child(0).child(31), root.child(1).child(0), "are still compared");
        assertNotEquals(root.child(3), (Object) "3");
        assertEquals("[3, 1]", root.child(3).child(1).toString());
        final Frame.Position base = root.child(2).child(7);
        final Frame.Position deep = base.child(0).child(4);
        assertEquals(root.child(9).child(0).child(4), deep.rebase(base, root.child(9)), "the indexes below the old base, under the new one");
        assertEquals(root.child(9), base.rebase(base, root.child(9)), "the base itself becomes the new base");
        assertTrue(root.child(1).child(2).compareTo(root.child(1).child(3)) < 0, "the difference closest to the value decides");
        assertTrue(root.child(2).child(0).compareTo(root.child(1).child(9)) > 0);
        assertTrue(root.child(1).child(2).isWithin(root.child(1)), "a descendant is within its ancestor");
        assertTrue(root.child(1).isWithin(Frame.Position.ROOT.child(1)), "a position is within an equal one");
        assertFalse(root.child(1).isWithin(root.child(1).child(2)), "an ancestor is not within its descendant");
        assertFalse(root.child(2).child(0).isWithin(root.child(1)), "nor a sibling's child");
        assertEquals("[]", root.toString());
        assertTrue(root.child(1).child(2).isWithin(root.child(1)), "a descendant is within its ancestor");
        assertTrue(root.child(1).isWithin(Frame.Position.ROOT.child(1)), "a position is within an equal one");
        assertFalse(root.child(1).isWithin(root.child(1).child(2)), "an ancestor is not within its descendant");
        assertFalse(root.child(2).child(0).isWithin(root.child(1)), "nor a sibling's child");
    }

    @Test
    void hasAVerdictWithRoomForMore() {
        assertEquals(List.of("PASS", "FAIL"), List.of(Frame.Verdict.values()).stream().map(Enum::name).toList(),
                "an enum, to which spec 003 adds its undecided verdict");
    }

    private static Anomaly anomaly(Path path, Category category, Severity severity, String expected) {
        return Anomaly.builder(path, category).severity(severity).expected(expected).found("\"x\"").build();
    }

    private static List<String> render(List<Anomaly> anomalies) {
        final List<String> rendered = new ArrayList<>();
        anomalies.forEach(anomaly -> rendered.add(anomaly.path() + " " + anomaly.category().code()));
        return rendered;
    }
}
