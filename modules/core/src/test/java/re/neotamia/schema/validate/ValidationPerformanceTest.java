package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * SC-006: the validation of data holding 10,000 values terminates in less than 100 ms.
 *
 * <p>The data is 1,000 objects of 10 properties of varied shapes (text with a length, a bounded integer, a
 * decimal that is a multiple of a fraction, a boolean, an enumeration, a format, a pattern, a list, a
 * dictionary and a free shape), that is 10,000 values. The measurement happens after 20 warm-up validations,
 * which let the JIT compile the traversal, and is the median of 5 timings: a single slow measurement (a
 * garbage collection, a context switch) does not decide the verdict.
 *
 * <p>Tagged {@code performance}, so {@code ./gradlew :modules:core:test} skips it: the JaCoCo agent of the
 * test task skews the timings. It runs in {@code ./gradlew :modules:core:performanceTest} instead.
 */
@Tag("performance")
class ValidationPerformanceTest {

    private static final int WARM_UP = 20;
    private static final int MEASUREMENTS = 5;
    private static final long LIMIT_NANOS = 100_000_000L;
    private static final int ENTRIES = 1_000;
    private static final int PROPERTIES = 10;

    @Test
    void validatesTenThousandValuesInLessThanOneHundredMilliseconds() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property(
                        "entries",
                        Schemas.list(Schemas.object()
                                .property("name", Schemas.string().minLength(1).maxLength(64))
                                .property("port", Schemas.integer().range(1, 65535))
                                .property("ratio", Schemas.number().multipleOf(0.25))
                                .property("enabled", Schemas.bool())
                                .property("difficulty", Schemas.enumOf("easy", "normal", "hard"))
                                .property("since", Schemas.string().format(StringFormat.DATE))
                                .property("code", Schemas.string().pattern("^[a-z-]+$"))
                                .property("tags", Schemas.list(Schemas.string()))
                                .property("limits", Schemas.map(Schemas.integer()))
                                .property("extra", Schemas.any())))
                .build());
        // 1,000 objects of 10 properties: 10,000 values, whatever the depth of the containers.
        final Map<String, Object> data = data();
        final Validator validator = Validator.of(document);
        assertTrue(validator.validate(data).isSuccess(), "the measured data conforms to the model");

        for (int round = 0; round < WARM_UP; round++) {
            validator.validate(data);
        }

        final long[] timings = new long[MEASUREMENTS];
        for (int round = 0; round < MEASUREMENTS; round++) {
            final long start = System.nanoTime();
            validator.validate(data);
            timings[round] = System.nanoTime() - start;
        }
        Arrays.sort(timings);
        final long median = timings[MEASUREMENTS / 2];
        System.out.printf(
                "SC-006: median %d µs over %d measurements (warm-up %d), slowest %d µs, limit %d µs%n",
                median / 1_000, MEASUREMENTS, WARM_UP, timings[MEASUREMENTS - 1] / 1_000, LIMIT_NANOS / 1_000);

        assertTrue(
                median < LIMIT_NANOS,
                () -> "SC-006: the validation of 10,000 values must stay under 100 ms, median was " + median / 1_000
                        + " µs");
    }

    private static Map<String, Object> data() {
        final List<Object> entries = new ArrayList<>(ENTRIES);
        for (int index = 0; index < ENTRIES; index++) {
            entries.add(mapOf(
                    "name",
                    "entry-" + index,
                    "port",
                    1024 + index % 60000,
                    "ratio",
                    0.25,
                    "enabled",
                    index % 2 == 0,
                    "difficulty",
                    "normal",
                    "since",
                    "2026-01-01",
                    "code",
                    "value-" + (char) ('a' + index % 26),
                    "tags",
                    List.of("a", "b"),
                    "limits",
                    mapOf("x", 1),
                    "extra",
                    "anything"));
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
