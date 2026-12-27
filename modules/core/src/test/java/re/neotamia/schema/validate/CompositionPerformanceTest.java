package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

/**
 * SC-008 (research.md R12): 10,000 values, each checked by a {@code oneOf} of three objects, are validated in less than 300 ms, median of 5 calls after
 * warm-up, with the protocol of {@link ValidationPerformance}, on conforming data and on data where every value fails. The alternatives fix no key, so every
 * one of them is evaluated for every value: the selection of FR-057 is not the fast path measured here.
 */
@Tag("performance")
class CompositionPerformanceTest {

    private static final int VALUES = 10_000;
    private static final int WARM_UP = 20;
    private static final int MEASUREMENTS = 5;
    private static final long LIMIT_NANOS = 300_000_000L;

    private static final SchemaDocument DOCUMENT = SchemaDocument.of(Schemas.object().property("entries",
            Schemas.list(Schemas.any().oneOf(
                    Schemas.object().requiredProperty("name", Schemas.string().minLength(1)).requiredProperty("port", Schemas.integer().range(1, 65535)),
                    Schemas.object().requiredProperty("path", Schemas.string().pattern("^/")).property("mode", Schemas.enumOf("r", "w")),
                    Schemas.object().requiredProperty("url", Schemas.string().minLength(8)).property("retries", Schemas.integer().minimum(0)))))
            .build());

    @Test
    void validatesTenThousandConformingCompositionsInLessThanThreeHundredMilliseconds() {
        final List<Object> entries = new ArrayList<>(VALUES);
        for (int index = 0; index < VALUES; index++) {
            entries.add(switch (index % 3) {
                case 0 -> mapOf("name", "server-" + index, "port", 1024 + index);
                case 1 -> mapOf("path", "/data/" + index, "mode", "r");
                default -> mapOf("url", "https://example.com/" + index, "retries", index % 5);
            });
        }

        assertUnderLimit("conforming data", mapOf("entries", entries), first -> assertTrue(first.isSuccess(), first::format));
    }

    @Test
    void validatesTenThousandFailingCompositionsInLessThanThreeHundredMilliseconds() {
        final List<Object> entries = new ArrayList<>(VALUES);
        for (int index = 0; index < VALUES; index++) {
            entries.add(mapOf("name", "", "port", 70_000 + index));
        }

        assertUnderLimit("data where every value fails", mapOf("entries", entries), first -> {
            assertEquals(VALUES, first.anomalies().size(), "one no-alternative-matches per value");
            assertEquals(3, first.anomalies().getLast().alternatives().size(), "holding the three alternatives");
        });
    }

    private static void assertUnderLimit(String label, Map<String, Object> data, Consumer<ValidationReport> checkFirst) {
        final Validator validator = Validator.of(DOCUMENT);
        checkFirst.accept(validator.validate(data));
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
        System.out.printf("SC-008 (%s): median %d µs over %d measurements (warm-up %d), slowest %d µs, limit %d µs%n", label, median / 1_000, MEASUREMENTS,
                WARM_UP, timings[MEASUREMENTS - 1] / 1_000, LIMIT_NANOS / 1_000);
        assertTrue(median < LIMIT_NANOS,
                () -> "SC-008 (" + label + "): 10,000 compositions must be validated under 300 ms, median was " + median / 1_000 + " µs");
    }

    private static Map<String, Object> mapOf(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }
}
