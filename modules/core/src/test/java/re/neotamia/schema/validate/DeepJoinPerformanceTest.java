package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

/**
 * A {@code Join} at every level of the data and an anomaly at every level: the merge of a level must not sort, merge and copy again every anomaly below it,
 * which made the validation quadratic in the depth (6 s at 10,000 levels, 28 s at 20,000).
 */
@Tag("performance")
class DeepJoinPerformanceTest {

    private static final int LEVELS = 10_000;

    /**
     * Each level is an object whose {@code c} key holds the next level and whose dependent shape checks {@code c} again against the same definition, so the
     * dependent part replays the finished check of the own keywords at every level, and the Join of the level merges two copies of everything below it.
     */
    @Test
    void mergesTenThousandNestedJoinsInLinearTime() {
        final SchemaDocument document = SchemaDocument.builder().define("N", Schemas.object().open().property("c", Schemas.ref("N"))
                .property("v", Schemas.integer()).dependentSchema("c", Schemas.object().open().property("c", Schemas.ref("N")))).root(Schemas.ref("N")).build();
        final Object data = nested(LEVELS);
        final Validator validator = Validator.of(document);
        validator.validate(nested(100));

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> validator.validate(data),
                "a Join at every level stays linear in the depth");

        assertEquals(LEVELS + 1, report.anomalies().size(), "one wrong-type per level, each kept once although two parts check it");
        assertEquals("$.v", report.anomalies().getFirst().path().toString(), "the value of a level before the next level");
        assertEquals("$" + ".c".repeat(LEVELS) + ".v", report.anomalies().getLast().path().toString());
    }

    /**
     * Two distinct recursive shapes check the same nested objects, each with its own anomaly at every level: {@code N} recurses through {@code c} and applies
     * {@code M} to each level through its dependent shape, and {@code M} recurses on its own. The Join of a level opens the check of {@code M} below it, which
     * overlaps the one of {@code N}; a merge that kept only a flat result would give each level a copy of every anomaly below it, quadratic in time and in the
     * anomalies retained until the end of the validation (a review of phase 1). The result of a merge remembers the checks it was merged from, so the next
     * level finds the check of {@code M} inside it and keeps it whole.
     */
    @Test
    void mergesTwoDistinctRecursionsOverTenThousandLevelsInLinearTime() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("N", Schemas.object().open().property("v", Schemas.integer()).property("c", Schemas.ref("N")).dependentSchema("c", Schemas.ref("M")))
                .define("M", Schemas.object().open().property("v", Schemas.string().maxLength(1)).property("c", Schemas.ref("M"))).root(Schemas.ref("N"))
                .build();
        final Object data = nested(LEVELS);
        final Validator validator = Validator.of(document);
        validator.validate(nested(100));

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> validator.validate(data),
                "two overlapping recursions stay linear in the depth");

        assertEquals(2 * (LEVELS + 1), report.anomalies().size(), "the wrong-type of N and the invalid-length of M at every level");
        assertEquals(List.of("$.v wrong-type", "$.v invalid-length", "$.c.v wrong-type", "$.c.v invalid-length"),
                report.anomalies().subList(0, 4).stream().map(anomaly -> anomaly.path() + " " + anomaly.category().code()).toList(),
                "the own part before the dependent shape, level by level");
        assertEquals("$" + ".c".repeat(LEVELS) + ".v", report.anomalies().getLast().path().toString());
    }

    /** {@code {"v": "bad", "c": {"v": "bad", "c": …}}} over a number of levels, with {@code v} before {@code c} in the order of the data. */
    private static Object nested(int levels) {
        Map<String, Object> current = Map.of("v", "bad");
        for (int level = 0; level < levels; level++) {
            final Map<String, Object> next = new LinkedHashMap<>();
            next.put("v", "bad");
            next.put("c", current);
            current = next;
        }
        return current;
    }

    /** The order of the data is the order of the report, whatever the depth: a list of nested values gives the same order at every level. */
    @Test
    void keepsTheOrderOfTheDataAtEveryLevel() {
        final SchemaDocument document = SchemaDocument.builder().define("N", Schemas.object().open().property("c", Schemas.ref("N"))
                .property("v", Schemas.integer()).dependentSchema("c", Schemas.object().open().property("c", Schemas.ref("N"))))
                .root(Schemas.list(Schemas.ref("N"))).build();

        final ValidationReport report = Validator.of(document).validate(List.of(nested(2), nested(1)));

        assertEquals(List.of("$[0].v", "$[0].c.v", "$[0].c.c.v", "$[1].v", "$[1].c.v"),
                report.anomalies().stream().map(anomaly -> anomaly.path().toString()).toList());
    }
}
