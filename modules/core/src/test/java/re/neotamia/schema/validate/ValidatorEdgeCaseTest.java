package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

/**
 * The edge cases of the validation: a cyclic value, a value nested over a hundred thousand levels, ten
 * thousand anomalies, a non-finite number, a {@code null} root and a validator shared by eight threads
 * (FR-020, FR-028; edge cases of the spec).
 *
 * <p>Every test that could loop or overflow runs under {@link org.junit.jupiter.api.Assertions#assertTimeoutPreemptively}:
 * a failure is a failed test and not a hung build.
 */
class ValidatorEdgeCaseTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    @Test
    void reportsAListThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.list(Schemas.ref("Loop")))
                .root(Schemas.object().property("a", Schemas.ref("Loop")))
                .build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, mapOf("a", cyclic)));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals("$.a[0]", anomaly.path().toString(), "the occurrence that closes the cycle");
        assertEquals(Category.CYCLIC_VALUE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("acyclic value", anomaly.expected());
        assertEquals("list (cycle to $.a)", anomaly.found());
    }

    @Test
    void reportsAnObjectThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.map(Schemas.ref("Loop")))
                .root(Schemas.object().property("a", Schemas.ref("Loop")))
                .build();
        final Map<String, Object> cyclic = new LinkedHashMap<>();
        cyclic.put("self", cyclic);

        final ValidationReport report =
                assertTimeoutPreemptively(LIMIT, () -> validate(Validator.of(document), mapOf("a", cyclic)));

        assertEquals(1, report.anomalies().size());
        assertEquals("$.a.self", report.anomalies().get(0).path().toString());
        assertEquals(Category.CYCLIC_VALUE, report.anomalies().get(0).category());
        assertEquals("object (cycle to $.a)", report.anomalies().get(0).found());
    }

    @Test
    void reportsAnObjectDeclaredInTheModelThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.object().property("self", Schemas.ref("Loop")))
                .root(Schemas.ref("Loop"))
                .build();
        final Map<String, Object> cyclic = new LinkedHashMap<>();
        cyclic.put("self", cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, cyclic));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals("$.self", anomaly.path().toString());
        assertEquals(Category.CYCLIC_VALUE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("acyclic value", anomaly.expected());
        assertEquals("object (cycle to $)", anomaly.found());
    }

    @Test
    void reportsATupleThatContainsItself() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.tuple(Schemas.ref("Loop").build()))
                .root(Schemas.ref("Loop"))
                .build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(document, cyclic));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals("$[0]", anomaly.path().toString(), "the item that closes the cycle");
        assertEquals(Category.CYCLIC_VALUE, anomaly.category());
        assertEquals("acyclic value", anomaly.expected());
        assertEquals("list (cycle to $)", anomaly.found());
    }

    @Test
    void validatesAValueNestedOverAHundredThousandLevels() {
        final SchemaDocument lists = SchemaDocument.builder()
                .define("Node", Schemas.list(Schemas.ref("Node")))
                .root(Schemas.ref("Node"))
                .build();
        Object data = "x";
        for (int level = 0; level < 100_000; level++) {
            final List<Object> wrapped = new ArrayList<>(1);
            wrapped.add(data);
            data = wrapped;
        }
        final Object nestedList = data;

        final ValidationReport report = assertTimeoutPreemptively(LIMIT, () -> validate(lists, nestedList));

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("list", report.anomalies().get(0).expected());
        assertEquals(
                100_000,
                report.anomalies().get(0).path().segments().size(),
                "one segment per level, no StackOverflowError");

        final SchemaDocument objects = SchemaDocument.builder()
                .define("Node", Schemas.object().property("child", Schemas.ref("Node")))
                .root(Schemas.ref("Node"))
                .build();
        Object nested = "x";
        for (int level = 0; level < 100_000; level++) {
            final Map<String, Object> wrapped = new LinkedHashMap<>();
            wrapped.put("child", nested);
            nested = wrapped;
        }
        final Object nestedObject = nested;

        final ValidationReport objectReport = assertTimeoutPreemptively(LIMIT, () -> validate(objects, nestedObject));

        assertEquals(1, objectReport.anomalies().size());
        assertEquals(Category.WRONG_TYPE, objectReport.anomalies().get(0).category());
        assertEquals(100_000, objectReport.anomalies().get(0).path().segments().size());
    }

    @Test
    void terminatesOnASetWhoseItemsContainThemselves() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> selfContaining = new ArrayList<>();
        selfContaining.add(selfContaining);
        final List<Object> twice = new ArrayList<>();
        twice.add(selfContaining);
        twice.add(selfContaining);

        final ValidationReport report = assertTimeoutPreemptively(
                Duration.ofSeconds(5), () -> validate(document, twice), "the identity of the two items is enough");

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.of(1), report.anomalies().get(0).path());
        assertEquals(Category.DUPLICATE, report.anomalies().get(0).category());
    }

    @Test
    void terminatesOnTwoDistinctSetsThatContainThemselves() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> left = new ArrayList<>();
        left.add(left);
        final List<Object> right = new ArrayList<>();
        right.add(right);
        final List<Object> pair = new ArrayList<>();
        pair.add(left);
        pair.add(right);

        final ValidationReport report = assertTimeoutPreemptively(
                Duration.ofSeconds(5),
                () -> validate(document, pair),
                "two cyclic values of the same shape are equal, and the comparison terminates");

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.of(1), report.anomalies().get(0).path());
        assertEquals(Category.DUPLICATE, report.anomalies().get(0).category());
    }

    @Test
    void terminatesOnACyclicObjectInASet() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final Map<String, Object> left = new LinkedHashMap<>();
        left.put("self", left);
        left.put("a", 1);
        final Map<String, Object> right = new LinkedHashMap<>();
        right.put("self", right);
        right.put("a", 1);
        final List<Object> pair = new ArrayList<>();
        pair.add(left);
        pair.add(right);

        final ValidationReport report =
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, pair));

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.of(1), report.anomalies().get(0).path());
        assertEquals(Category.DUPLICATE, report.anomalies().get(0).category());
        assertEquals("object (2 entries)", report.anomalies().get(0).found());
    }

    @Test
    void rendersACyclicSetAsAList() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.set(Schemas.ref("Loop")))
                .root(Schemas.object().property("a", Schemas.ref("Loop")))
                .build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);

        final ValidationReport report =
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, mapOf("a", cyclic)));

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.CYCLIC_VALUE, report.anomalies().get(0).category());
        assertEquals("list (cycle to $.a)", report.anomalies().get(0).found());
    }

    @Test
    void appliesTheOptionsToACyclicValue() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.list(Schemas.ref("Loop")))
                .root(Schemas.ref("Loop"))
                .build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        final Validator tolerant = Validator.of(
                document,
                ValidationOptions.builder()
                        .severity(Category.CYCLIC_VALUE, Severity.WARNING)
                        .build());

        final ValidationReport report = tolerant.validate(cyclic);

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.CYCLIC_VALUE, report.anomalies().get(0).category());
        assertEquals(Severity.WARNING, report.anomalies().get(0).severity());
        assertTrue(report.isSuccess(), "a warning does not fail the report");
    }

    @Test
    void reportsTenThousandIndependentAnomalies() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.list(Schemas.integer()).build());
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

        final Anomaly notANumber = validate(decimal, Double.NaN).anomalies().get(0);
        assertEquals(Category.WRONG_TYPE, notANumber.category());
        assertEquals("NaN", notANumber.found());
        assertEquals("decimal", notANumber.expected());

        assertEquals(
                "Infinity",
                validate(decimal, Double.POSITIVE_INFINITY).anomalies().get(0).found());
        assertEquals(
                "-Infinity",
                validate(decimal, Float.NEGATIVE_INFINITY).anomalies().get(0).found());
        assertEquals(
                "NaN",
                validate(integer, Double.NaN).anomalies().get(0).found(),
                "an integer shape classifies it before any conversion");
    }

    @Test
    void reportsAMissingValueAtTheRoot() {
        final ValidationReport report =
                validate(SchemaDocument.of(Schemas.integer().build()), null);

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.root(), report.anomalies().get(0).path());
        assertEquals("$", report.anomalies().get(0).path().toString());
        assertEquals(Category.MISSING_VALUE, report.anomalies().get(0).category());
        assertEquals("integer", report.anomalies().get(0).expected());
        assertEquals("null", report.anomalies().get(0).found());
    }

    @Test
    void refusesANullDocument() {
        assertThrows(NullPointerException.class, () -> Validator.of((SchemaDocument) null));
    }

    @Test
    void givesTheSameReportFromEightThreads() throws Exception {
        final SchemaDocument document = SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1))
                                .property("port", Schemas.integer().range(1, 65535)))
                .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server"))))
                .build();
        final Map<String, Object> data = mapOf(
                "servers",
                List.of(
                        mapOf("host", "", "port", 70000),
                        mapOf("host", "b", "port", "abc"),
                        mapOf("host", "c", "port", 25565.0)));
        final Validator validator = Validator.of(document);
        final String expected = validator.validate(data).format();
        final ExecutorService threads = Executors.newFixedThreadPool(8);
        try {
            final List<Callable<String>> tasks = new ArrayList<>();
            for (int index = 0; index < 8; index++) {
                tasks.add(() -> validator.validate(data).format());
            }
            final List<Future<String>> futures = threads.invokeAll(tasks);
            for (Future<String> future : futures) {
                assertEquals(expected, future.get(), "every thread gets the same report");
            }
        } finally {
            threads.shutdown();
            threads.awaitTermination(10, TimeUnit.SECONDS);
        }
        assertFalse(expected.isEmpty(), "the data carries anomalies");
    }

    private static ValidationReport validate(SchemaDocument document, Object data) {
        return validate(Validator.of(document), data);
    }

    private static ValidationReport validate(Validator validator, Object data) {
        return validator.validate(data);
    }

    private static Map<String, Object> mapOf(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }
}
