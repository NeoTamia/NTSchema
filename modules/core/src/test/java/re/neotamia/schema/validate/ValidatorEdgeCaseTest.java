package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The edge cases of the validation: a cyclic value, the content of a free shape, a value nested over a hundred thousand levels, ten thousand anomalies, a
 * non-finite number, a {@code null} root and a validator shared by eight threads (FR-020, FR-028; edge cases of the spec).
 *
 * <p>
 * Every test that could loop or overflow runs under {@link org.junit.jupiter.api.Assertions#assertTimeoutPreemptively}: a failure is a failed test and not a
 * hung build.
 */
class ValidatorEdgeCaseTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    private static final int HUNDRED_THOUSAND = 100_000;

    /** The length of a chain of references that a recursion per reference cannot follow. */
    private static final int CHAIN = 50_000;

    private static final int THREADS = 8;

    /** The validations of each thread, all started at once, so that they overlap. */
    private static final int ITERATIONS = 200;

    @Test
    void reportsAListThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.list(Schemas.ref("Loop")))
                .root(Schemas.object().property("a", Schemas.ref("Loop"))).build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, mapOf("a", cyclic)));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals("$.a[0]", anomaly.path().toString(), "the occurrence that closes the cycle");
        assertEquals(Category.CYCLIC_VALUE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("acyclic value", anomaly.expected());
        assertEquals("list (cycle to $.a)", anomaly.found());
    }

    @Test
    void reportsAnObjectThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.map(Schemas.ref("Loop")))
                .root(Schemas.object().property("a", Schemas.ref("Loop"))).build();
        final Map<String, Object> cyclic = new LinkedHashMap<>();
        cyclic.put("self", cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(Validator.of(document), mapOf("a", cyclic)));

        assertEquals(1, report.anomalies().size());
        assertEquals("$.a.self", report.anomalies().getFirst().path().toString());
        assertEquals(Category.CYCLIC_VALUE, report.anomalies().getFirst().category());
        assertEquals("object (cycle to $.a)", report.anomalies().getFirst().found());
    }

    @Test
    void reportsAnObjectDeclaredInTheModelThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.object().property("self", Schemas.ref("Loop")))
                .root(Schemas.ref("Loop")).build();
        final Map<String, Object> cyclic = new LinkedHashMap<>();
        cyclic.put("self", cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, cyclic));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals("$.self", anomaly.path().toString());
        assertEquals(Category.CYCLIC_VALUE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("acyclic value", anomaly.expected());
        assertEquals("object (cycle to $)", anomaly.found());
    }

    @Test
    void reportsATupleThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.tuple(Schemas.ref("Loop").build())).root(Schemas.ref("Loop")).build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, cyclic));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals("$[0]", anomaly.path().toString(), "the item that closes the cycle");
        assertEquals(Category.CYCLIC_VALUE, anomaly.category());
        assertEquals("acyclic value", anomaly.expected());
        assertEquals("list (cycle to $)", anomaly.found());
    }

    @Test
    void validatesAValueNestedOverAHundredThousandLevels() {
        final SchemaDocument lists = SchemaDocument.builder().define("Node", Schemas.list(Schemas.ref("Node"))).root(Schemas.ref("Node")).build();
        Object data = "x";
        for (int level = 0; level < 100_000; level++) {
            final List<Object> wrapped = new ArrayList<>(1);
            wrapped.add(data);
            data = wrapped;
        }
        final Object nestedList = data;

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(lists, nestedList));

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().getFirst().category());
        assertEquals("list", report.anomalies().getFirst().expected());
        assertEquals(100_000, report.anomalies().getFirst().path().segments().size(), "one segment per level, no StackOverflowError");

        final SchemaDocument objects = SchemaDocument.builder().define("Node", Schemas.object().property("child", Schemas.ref("Node")))
                .root(Schemas.ref("Node")).build();
        Object nested = "x";
        for (int level = 0; level < 100_000; level++) {
            final Map<String, Object> wrapped = new LinkedHashMap<>();
            wrapped.put("child", nested);
            nested = wrapped;
        }
        final Object nestedObject = nested;

        final ValidationReport objectReport = assertTimeoutPreemptively(LIMIT, () -> validate(objects, nestedObject));

        assertEquals(1, objectReport.anomalies().size());
        assertEquals(Category.WRONG_TYPE, objectReport.anomalies().getFirst().category());
        assertEquals(100_000, objectReport.anomalies().getFirst().path().segments().size());
    }

    @Test
    void terminatesOnASetWhoseItemsContainThemselves() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> selfContaining = new ArrayList<>();
        selfContaining.add(selfContaining);
        final List<Object> twice = new ArrayList<>();
        twice.add(selfContaining);
        twice.add(selfContaining);

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, twice),
                "the identity of the two items is enough");

        assertEquals(List.of("$[1] duplicate", "$[0][0] cyclic-value", "$[1][0] cyclic-value"), positions(report),
                "the duplicate first, then each item traversed as a generic value, which closes its cycle");
        assertEquals("list (cycle to $[0])", report.anomalies().get(1).found());
        assertEquals("list (cycle to $[1])", report.anomalies().get(2).found(), "the container left the path after its first occurrence");
    }

    @Test
    void reportsTheSameContainerTwiceInASet() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> shared = List.of(1);
        final Map<String, Object> object = mapOf("a", shared);

        final ValidationReport report = validate(document, List.of(shared, object, shared, object));

        assertEquals(List.of("$[2] duplicate", "$[3] duplicate"), positions(report), "a container met again, as an item or inside one, is hashed once");
    }

    @Test
    void terminatesOnTwoDistinctSetsThatContainThemselves() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> left = new ArrayList<>();
        left.add(left);
        final List<Object> right = new ArrayList<>();
        right.add(right);
        final List<Object> pair = new ArrayList<>();
        pair.add(left);
        pair.add(right);

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, pair),
                "a cyclic value is not a JSON value: it is a duplicate only of itself");

        assertEquals(List.of("$[0][0] cyclic-value", "$[1][0] cyclic-value"), positions(report));
        assertEquals("list (cycle to $[0])", report.anomalies().getFirst().found());
        assertEquals("list (cycle to $[1])", report.anomalies().get(1).found());
    }

    @Test
    void terminatesOnACyclicObjectInASet() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final Map<String, Object> left = new LinkedHashMap<>();
        left.put("self", left);
        left.put("a", 1);
        final Map<String, Object> right = new LinkedHashMap<>();
        right.put("self", right);
        right.put("a", 1);
        final List<Object> pair = new ArrayList<>();
        pair.add(left);
        pair.add(right);

        pair.add(left);

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, pair));

        assertEquals(List.of("$[2] duplicate", "$[0].self cyclic-value", "$[1].self cyclic-value", "$[2].self cyclic-value"), positions(report),
                "the same cyclic object again is a duplicate, an equal one is not");
        assertEquals("object (2 entries)", report.anomalies().getFirst().found());
        assertEquals("object (cycle to $[0])", report.anomalies().get(1).found());
    }

    @Test
    void reportsTheCyclesAndTheValuesOutsideTheModelOfAFreeShape() {
        final Validator validator = Validator.of(SchemaDocument.of(Schemas.object().property("free", Schemas.any()).open().build()));
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(1);
        cyclic.add(cyclic);
        final Map<Object, Object> keyed = new LinkedHashMap<>();
        keyed.put("a", LocalDate.of(2026, 1, 1));
        keyed.put(2, "b");
        keyed.put("c", Double.NaN);
        final Map<String, Object> data = mapOf("free", cyclic, "other", keyed, "fine", mapOf("a", Arrays.asList(1, "b", true, null)));

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(validator, data));

        assertEquals(List.of("$.free[1] cyclic-value", "$.other.a wrong-type", "$.other wrong-type", "$.other.c wrong-type"), positions(report),
                "a free shape and an undeclared key of an open object are traversed in the order of the data");
        assertEquals("list (cycle to $.free)", report.anomalies().getFirst().found());
        assertEquals("generic value", report.anomalies().get(1).expected());
        assertEquals("<java.time.LocalDate>", report.anomalies().get(1).found());
        assertEquals("text key", report.anomalies().get(2).expected());
        assertEquals("2", report.anomalies().get(2).found());
        assertEquals("NaN", report.anomalies().get(3).found());

        final Map<String, Object> self = new LinkedHashMap<>();
        self.put("self", self);
        assertEquals(List.of("$.free.self cyclic-value"), positions(validate(validator, mapOf("free", self))));
    }

    @Test
    void checksTheValueOfAnExtraNameAsAGenericValue() {
        final Validator validator = Validator.of(SchemaDocument.of(Schemas.object().allowExtra("$schema").build()));

        final ValidationReport report = validate(validator, mapOf("$schema", LocalDate.of(2026, 1, 1)));

        assertEquals(List.of("$['$schema'] wrong-type"), positions(report));
        assertTrue(validate(validator, mapOf("$schema", "./schema.json")).isSuccess());
    }

    @Test
    void rendersACyclicSetAsAList() {
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.set(Schemas.ref("Loop")))
                .root(Schemas.object().property("a", Schemas.ref("Loop"))).build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, mapOf("a", cyclic)));

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.CYCLIC_VALUE, report.anomalies().getFirst().category());
        assertEquals("list (cycle to $.a)", report.anomalies().getFirst().found());
    }

    @Test
    void appliesTheOptionsToACyclicValue() {
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.list(Schemas.ref("Loop"))).root(Schemas.ref("Loop")).build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        final Validator tolerant = Validator.of(document, ValidationOptions.builder().severity(Category.CYCLIC_VALUE, Severity.WARNING).build());

        final ValidationReport report = tolerant.validate(cyclic);

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.CYCLIC_VALUE, report.anomalies().getFirst().category());
        assertEquals(Severity.WARNING, report.anomalies().getFirst().severity());
        assertTrue(report.isSuccess(), "a warning does not fail the report");
    }

    @Test
    void reportsTenThousandIndependentAnomalies() {
        final SchemaDocument document = SchemaDocument.of(Schemas.list(Schemas.integer()).build());
        final List<Object> data = new ArrayList<>(10_000);
        for (int index = 0; index < 10_000; index++) data.add("item " + index);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, data));

        assertEquals(10_000, report.anomalies().size());
        assertEquals(10_000, report.errors().size());
        assertEquals(Path.of(9_999), report.anomalies().get(9_999).path());
        assertFalse(report.isSuccess());
    }

    @Test
    void rendersANonFiniteNumberWithoutFailing() {
        final SchemaDocument decimal = SchemaDocument.of(Schemas.number().build());
        final SchemaDocument integer = SchemaDocument.of(Schemas.integer().build());

        final Anomaly notANumber = validate(decimal, Double.NaN).anomalies().getFirst();
        assertEquals(Category.WRONG_TYPE, notANumber.category());
        assertEquals("NaN", notANumber.found());
        assertEquals("decimal", notANumber.expected());

        assertEquals("Infinity", validate(decimal, Double.POSITIVE_INFINITY).anomalies().getFirst().found());
        assertEquals("-Infinity", validate(decimal, Float.NEGATIVE_INFINITY).anomalies().getFirst().found());
        assertEquals("NaN", validate(integer, Double.NaN).anomalies().getFirst().found(), "an integer shape classifies it before any conversion");
    }

    @Test
    void validatesATextOfAHundredThousandCharactersForEveryFormat() {
        final String run = "a".repeat(HUNDRED_THOUSAND);
        final String digits = "1".repeat(HUNDRED_THOUSAND);
        final Map<StringFormat, List<String>> texts = new LinkedHashMap<>();
        texts.put(StringFormat.URI, List.of("https://example.com/?q=" + run, run));
        texts.put(StringFormat.EMAIL, List.of("a.".repeat(HUNDRED_THOUSAND / 2) + "a@example.com", run));
        texts.put(StringFormat.DATE, List.of("2026-01-01", "2026-01-01" + digits));
        texts.put(StringFormat.TIME, List.of("10:00:00." + digits + "Z", run));
        texts.put(StringFormat.DATE_TIME, List.of("2026-01-01T10:00:00." + digits + "Z", run));
        texts.put(StringFormat.UUID, List.of("2eb8aa08-aa98-11ea-b4aa-73b441d16380", run));
        texts.put(StringFormat.LOCAL_DATE_TIME, List.of("2026-01-01T10:00:00", "2026-01-01T10:00:00." + digits));
        texts.put(StringFormat.LOCAL_TIME, List.of("10:00:00", "10:00:00." + digits));

        for (Map.Entry<StringFormat, List<String>> entry : texts.entrySet()) {
            final Validator validator = Validator.of(SchemaDocument.of(Schemas.string().format(entry.getKey()).build()));
            assertTrue(validate(validator, entry.getValue().getFirst()).isSuccess(), entry.getKey() + " accepts its text");
            final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(validator, entry.getValue().get(1)));
            assertEquals(1, report.anomalies().size(), entry.getKey().toString());
            assertEquals(Category.INVALID_FORMAT, report.anomalies().getFirst().category(), entry.getKey() + " refuses the other");
        }
    }

    @Test
    void reportsAPatternTooLongToDecideInsteadOfOverflowing() {
        final Validator validator = Validator.of(SchemaDocument.of(Schemas.string().pattern("^(a|b)*$").build()));

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(validator, "ab".repeat(HUNDRED_THOUSAND * 5)));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Path.root(), anomaly.path());
        assertEquals(Category.PATTERN_MISMATCH, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("match for ^(a|b)*$", anomaly.expected());
        assertEquals("\"" + "ab".repeat(32) + "…\"", anomaly.found(), "the text truncated as the contract renders it");
        assertTrue(anomaly.message().contains("too long to decide"), anomaly.message());
        assertTrue(validate(validator, "abab").isSuccess(), "a short text is still matched");
        assertEquals("Expected match for ^(a|b)*$, found \"c\".", validate(validator, "c").anomalies().getFirst().message());
    }

    @Test
    void reportsAMissingValueAtTheRoot() {
        final ValidationReport report = validate(SchemaDocument.of(Schemas.integer().build()), null);

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.root(), report.anomalies().getFirst().path());
        assertEquals("$", report.anomalies().getFirst().path().toString());
        assertEquals(Category.MISSING_VALUE, report.anomalies().getFirst().category());
        assertEquals("integer", report.anomalies().getFirst().expected());
        assertEquals("null", report.anomalies().getFirst().found());
    }

    @Test
    void namesTheShapeAtTheEndOfALongChainOfReferencesForAMissingValue() {
        final SchemaDocument.Builder builder = SchemaDocument.builder().root(Schemas.ref("D0"));
        for (int index = 0; index < CHAIN; index++) builder.define("D" + index, Schemas.ref("D" + (index + 1)));
        final SchemaDocument document = builder.define("D" + CHAIN, Schemas.integer()).build();

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, null));

        assertEquals(List.of("$ missing-value"), positions(report), "followed in a loop, not by a recursion per reference");
        assertEquals("integer", report.anomalies().getFirst().expected());
    }

    @Test
    void refusesANullDocument() {
        assertThrows(NullPointerException.class, () -> Validator.of((SchemaDocument) null));
    }

    @Test
    void givesTheSameReportFromEightThreads() throws Exception {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Server", Schemas.object().property("host", Schemas.string().minLength(1)).property("port", Schemas.integer().range(1, 65535)))
                .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server")))).build();
        final Map<String, Object> data = mapOf("servers",
                List.of(mapOf("host", "", "port", 70000), mapOf("host", "b", "port", "abc"), mapOf("host", "c", "port", 25565.0)));
        final Validator validator = Validator.of(document);
        final String expected = validator.validate(data).format();
        final ExecutorService threads = Executors.newFixedThreadPool(THREADS);
        final CyclicBarrier start = new CyclicBarrier(THREADS);
        try {
            final List<Callable<List<String>>> tasks = new ArrayList<>();
            for (int index = 0; index < THREADS; index++) {
                tasks.add(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    final List<String> reports = new ArrayList<>(ITERATIONS);
                    for (int iteration = 0; iteration < ITERATIONS; iteration++) {
                        reports.add(validator.validate(data).format());
                    }
                    return reports;
                });
            }
            final List<Future<List<String>>> futures = threads.invokeAll(tasks);
            for (Future<List<String>> future : futures) {
                assertEquals(Collections.nCopies(ITERATIONS, expected), future.get(), "every thread gets the same report at every iteration");
            }
        } finally {
            threads.shutdown();
            threads.awaitTermination(10, TimeUnit.SECONDS);
        }
        assertFalse(expected.isEmpty(), "the data carries anomalies");
    }

    @Test
    void validatesASharedContainerOnceWhenItIsClean() {
        final SchemaDocument free = SchemaDocument.of(Schemas.any().build());
        final SchemaDocument trees = SchemaDocument.builder().define("Tree", Schemas.map(Schemas.ref("Tree"))).root(Schemas.ref("Tree")).build();
        final SchemaDocument pairs = SchemaDocument.builder().define("Pair", Schemas.list(Schemas.ref("Pair"))).root(Schemas.ref("Pair")).build();
        final SchemaDocument nodes = SchemaDocument.builder()
                .define("Node", Schemas.object().property("left", Schemas.ref("Node").nullable(true)).property("right", Schemas.ref("Node").nullable(true)))
                .root(Schemas.ref("Node")).build();
        final SchemaDocument couples = SchemaDocument.builder()
                .define("Couple", Schemas.tuple(Schemas.ref("Couple").nullable(true).build(), Schemas.ref("Couple").nullable(true).build()))
                .root(Schemas.ref("Couple")).build();
        Object list = List.of();
        Object map = Map.of();
        Object node = mapOf("left", null, "right", null);
        Object couple = Arrays.asList(null, null);
        for (int level = 0; level < 40; level++) {
            list = List.of(list, list);
            map = mapOf("left", map, "right", map);
            node = mapOf("left", node, "right", node);
            couple = List.of(couple, couple);
        }
        final Object lists = list;
        final Object maps = map;
        final Object tree = node;
        final Object tuples = couple;

        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(free, List.of(lists, maps))).isSuccess(),
                "2^40 paths through 80 containers, each validated once");
        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(trees, maps)).isSuccess(), "through a reference too");
        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(pairs, lists)).isSuccess());
        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(nodes, tree)).isSuccess(), "an object of declared properties");
        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(couples, tuples)).isSuccess(), "a tuple");
    }

    @Test
    void compilesThePatternsOfASharedShapeOnce() {
        Schema shape = Schemas.string().pattern("^a+$").build();
        Object clean = "aa";
        Object faulty = "b";
        for (int level = 0; level < 40; level++) {
            shape = Schemas.tuple(shape, shape).build();
            faulty = List.of(faulty, clean);
            clean = List.of(clean, clean);
        }
        final SchemaDocument document = SchemaDocument.of(shape);
        final Object data = faulty;

        final Validator validator = assertTimeoutPreemptively(Duration.ofSeconds(1), () -> Validator.of(document),
                "41 shapes, 2^41 paths through them: each shape is visited once");
        final ValidationReport report = validate(validator, data);
        assertEquals(List.of("$" + "[0]".repeat(40) + " pattern-mismatch"), positions(report), "the pattern of the shared text is compiled and checked");
    }

    @Test
    void reportsASharedContainerWithAnomaliesOnEachPath() {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.object().property("a", Schemas.list(Schemas.integer())).property("b", Schemas.list(Schemas.string()))
                        .property("c", Schemas.list(Schemas.string())).property("d", Schemas.list(Schemas.integer())).build());
        final List<Object> shared = List.of(1);

        final ValidationReport report = validate(document, mapOf("a", shared, "b", shared, "c", shared, "d", shared));

        assertEquals(List.of("$.b[0] wrong-type", "$.c[0] wrong-type"), positions(report),
                "clean against a list of integers, so skipped on $.d, and reported on each path against a list of texts");
    }

    @Test
    void walksALinkedListOnceInsteadOfIndexingIt() {
        final List<Object> linked = new LinkedList<>();
        for (int index = 0; index < HUNDRED_THOUSAND; index++) linked.add(index);
        final List<Object> copy = new LinkedList<>(linked);
        final Duration limit = Duration.ofSeconds(2);

        assertTrue(assertTimeoutPreemptively(limit, () -> validate(SchemaDocument.of(Schemas.set(Schemas.integer()).build()), linked)).isSuccess(),
                "the items and the duplicates of a set: get(index) walks the list from its end each time");
        assertTrue(assertTimeoutPreemptively(limit, () -> validate(SchemaDocument.of(Schemas.any().build()), linked)).isSuccess(), "a free shape");
        assertEquals(List.of("$[1] duplicate"),
                positions(assertTimeoutPreemptively(limit, () -> validate(SchemaDocument.of(Schemas.set(Schemas.any()).build()), List.of(linked, copy)))),
                "and the JSON equality of two linked lists");
        final SchemaDocument pairs = SchemaDocument.of(Schemas.tuple(Schemas.integer().build(), Schemas.integer().build()).build());
        assertEquals(List.of("$[1] wrong-type"), positions(validate(pairs, new LinkedList<>(List.of(1, "a")))), "a tuple, item by item");
        assertEquals(List.of("$ invalid-size", "$[0] wrong-type"), positions(validate(pairs, new LinkedList<>(List.of("a")))),
                "up to the last item of a short list");
        assertEquals(List.of("$ invalid-size", "$[1] wrong-type"), positions(validate(pairs, new LinkedList<>(List.of(1, "a", "b")))),
                "and to the last shape of a long one");
    }

    @Test
    void neverCallsTheEqualsOfAValueOutsideTheModelInASet() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final Object thrower = new ThrowingEquals();
        final Object first = optionalChain(200_000);
        final Object second = optionalChain(200_000);

        final ValidationReport throwing = assertTimeoutPreemptively(LIMIT,
                () -> validate(document, List.of(List.of(thrower), List.of(new ThrowingEquals()), List.of(thrower))));
        final ValidationReport deep = assertTimeoutPreemptively(LIMIT, () -> validate(document, List.of(List.of(first), List.of(second))));

        assertEquals(List.of("$[2] duplicate", "$[0][0] wrong-type", "$[1][0] wrong-type", "$[2][0] wrong-type"), positions(throwing),
                "an equals that throws is never called, and the same object is still a duplicate of itself");
        assertEquals(List.of("$[0][0] wrong-type", "$[1][0] wrong-type"), positions(deep), "Optional.equals would recurse 200,000 times");
    }

    private static Object optionalChain(int depth) {
        Object value = "leaf";
        for (int level = 0; level < depth; level++) {
            value = Optional.of(value);
        }
        return value;
    }

    /** A value outside the model whose {@code equals} and {@code hashCode} throw. */
    private static final class ThrowingEquals {

        @Override
        public boolean equals(Object other) {
            throw new IllegalStateException("equals must not be called");
        }

        @Override
        public int hashCode() {
            throw new IllegalStateException("hashCode must not be called");
        }
    }

    private static ValidationReport validate(SchemaDocument document, Object data) {
        return validate(Validator.of(document), data);
    }

    private static ValidationReport validate(Validator validator, Object data) {
        return validator.validate(data);
    }

    private static List<String> positions(ValidationReport report) {
        final List<String> positions = new ArrayList<>();
        for (Anomaly anomaly : report.anomalies()) {
            positions.add(anomaly.path() + " " + anomaly.category().code());
        }
        return positions;
    }

    private static Map<String, Object> mapOf(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }
}
