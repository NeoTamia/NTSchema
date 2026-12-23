package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * SC-006: the validation of data holding 10,000 values terminates in less than 100 ms. The measurement shared by {@link ConformingDataPerformanceTest} and
 * {@link AnomalousDataPerformanceTest}, one class per data set.
 *
 * <p>
 * The data is 1,000 objects of 10 properties of varied shapes (text with a length, a bounded integer, a decimal that is a multiple of a fraction, a boolean, an
 * enumeration, a format, a pattern, a list, a dictionary and a free shape), that is 10,000 values, in two data sets: one that conforms to the model, and one
 * where every object breaks nine of its ten properties, so that the report holds 9,000 anomalies. For each data set the verdict is the median of 5 timings
 * taken after 20 warm-up validations, which let the JIT compile the traversal: a single slow measurement (a garbage collection, a context switch) does not
 * decide it.
 *
 * <p>
 * The first validation of each data set is timed and printed too, but not asserted. The {@code performanceTest} task forks a JVM per test class, so that call
 * is the first validation of its JVM: it pays the loading of the classes of the validator and runs paths the JIT has not compiled yet, so its time measures the
 * state of the JVM and the speed of the machine more than the library, and a bound on it would fail on a slow CI runner without saying anything about the code.
 * The task shows the standard output of the tests, so the printed line reaches the console and lets a reader check it on a development machine.
 *
 * <p>
 * Both classes are tagged {@code performance}, so {@code ./gradlew :modules:core:test} skips them: the JaCoCo agent of the test task skews the timings. They
 * run in {@code ./gradlew :modules:core:performanceTest} instead.
 */
final class ValidationPerformance {

    /** The objects of each data set. */
    static final int ENTRIES = 1_000;

    /** The properties each object of the data set full of anomalies breaks. */
    static final int BROKEN_PROPERTIES = 9;

    private static final int WARM_UP = 20;
    private static final int MEASUREMENTS = 5;
    private static final long LIMIT_NANOS = 100_000_000L;

    private static final SchemaDocument DOCUMENT = SchemaDocument.of(Schemas.object()
            .property("entries", Schemas.list(Schemas.object().property("name", Schemas.string().minLength(1).maxLength(64))
                    .property("port", Schemas.integer().range(1, 65535)).property("ratio", Schemas.number().multipleOf(0.25))
                    .property("enabled", Schemas.bool()).property("difficulty", Schemas.enumOf("easy", "normal", "hard"))
                    .property("since", Schemas.string().format(StringFormat.DATE)).property("code", Schemas.string().pattern("^[a-z-]+$"))
                    .property("tags", Schemas.list(Schemas.string())).property("limits", Schemas.map(Schemas.integer())).property("extra", Schemas.any())))
            .build());

    private ValidationPerformance() {}

    /**
     * Times the first validation of {@code data}, hands its report to {@code checkFirst}, then asserts that the median of the warm validations stays under 100
     * ms, and prints both times.
     *
     * @param label the data set, for the printed line and the failure message
     * @param data the 10,000 values to validate
     * @param checkFirst the assertions on the report of the first validation, which prove the data set is the one described
     */
    static void assertUnderLimit(String label, Map<String, Object> data, Consumer<ValidationReport> checkFirst) {
        final Validator validator = Validator.of(DOCUMENT);

        final long start = System.nanoTime();
        final ValidationReport first = validator.validate(data);
        final long firstCall = System.nanoTime() - start;
        checkFirst.accept(first);

        for (int round = 0; round < WARM_UP; round++) {
            validator.validate(data);
        }

        final long[] timings = new long[MEASUREMENTS];
        for (int round = 0; round < MEASUREMENTS; round++) {
            final long begin = System.nanoTime();
            validator.validate(data);
            timings[round] = System.nanoTime() - begin;
        }
        Arrays.sort(timings);
        final long median = timings[MEASUREMENTS / 2];
        System.out.printf(
                "SC-006 (%s): cold first call of the JVM %d µs (reported only), median %d µs over %d measurements (warm-up %d), slowest %d µs, limit %d µs%n",
                label, firstCall / 1_000, median / 1_000, MEASUREMENTS, WARM_UP, timings[MEASUREMENTS - 1] / 1_000, LIMIT_NANOS / 1_000);

        assertTrue(median < LIMIT_NANOS,
                () -> "SC-006 (" + label + "): the validation of 10,000 values must stay under 100 ms, median was " + median / 1_000 + " µs");
    }

    /**
     * The conforming data set.
     *
     * @return 1,000 objects that each match the model
     */
    static Map<String, Object> conformingData() {
        final List<Object> entries = new ArrayList<>(ENTRIES);
        for (int index = 0; index < ENTRIES; index++) {
            entries.add(mapOf("name", "entry-" + index, "port", 1024 + index % 60000, "ratio", 0.25, "enabled", index % 2 == 0, "difficulty", "normal", "since",
                    "2026-01-01", "code", "value-" + (char) ('a' + index % 26), "tags", List.of("a", "b"), "limits", mapOf("x", 1), "extra", "anything"));
        }
        return mapOf("entries", entries);
    }

    /**
     * Every property but {@code extra} breaks its shape, each with one anomaly of a different category: too short, out of range, not a multiple, wrong type,
     * not in the enumeration, invalid format, pattern mismatch, and a wrong item type in the list and in the dictionary.
     *
     * @return 1,000 objects that each break nine properties of the model
     */
    static Map<String, Object> brokenData() {
        final List<Object> entries = new ArrayList<>(ENTRIES);
        for (int index = 0; index < ENTRIES; index++) {
            entries.add(mapOf("name", "", "port", 70_000 + index, "ratio", 0.3, "enabled", "yes", "difficulty", "insane", "since", "2026-13-" + index, "code",
                    "VALUE-" + index, "tags", List.of("a", index), "limits", mapOf("x", "one"), "extra", "anything"));
        }
        return mapOf("entries", entries);
    }

    private static Map<String, Object> mapOf(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }
}
