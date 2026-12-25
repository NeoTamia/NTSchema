package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    /**
     * A failing composition at every level whose alternative restates the recursive property: each {@code no-alternative-matches} holds the anomalies of its
     * first alternative, which hold every level below, so a flat copy of each held list was quadratic in the depth (out of memory at 16,000 levels with a 2 GB
     * heap, a review of phase 2). The held alternatives share the segments of their frames instead. The test JVM has the default heap of Gradle, 512 MB.
     */
    @Test
    void holdsTheAlternativesOfAHundredThousandFailingCompositionsWithoutCopyingThem() {
        final int levels = 100_000;
        final SchemaDocument document = SchemaDocument.builder()
                .define("N",
                        Schemas.object().property("v", Schemas.integer()).property("next", Schemas.ref("N").nullable(true))
                                .anyOf(Schemas.object().open().property("next", Schemas.ref("N").nullable(true)), Schemas.object().open().required("zz")))
                .root(Schemas.ref("N")).build();
        Object data = "bad";
        for (int level = 0; level < levels; level++) {
            final Map<String, Object> next = new LinkedHashMap<>();
            next.put("v", 1);
            next.put("next", data);
            data = next;
        }
        final Object chain = data;
        final Validator validator = Validator.of(document);

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validator.validate(chain),
                "a held alternative shares the anomalies of its frame");

        assertEquals(levels + 1, report.anomalies().size(), "one no-alternative-matches per level and the wrong-type of the leaf");
        final Anomaly first = report.anomalies().getFirst();
        assertEquals(Category.NO_ALTERNATIVE_MATCHES, first.category());
        assertEquals(levels, first.alternatives().getFirst().anomalies().size(), "the first alternative holds every level below and the leaf");
        assertEquals("$" + ".next".repeat(levels), first.alternatives().getFirst().anomalies().getLast().path().toString());

        final ValidationReport moved = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> report.prefixed(Path.of("cfg")).withSeverity(Category.WRONG_TYPE, Severity.WARNING), "a report is moved without copying its paths");
        final Anomaly leaf = moved.anomalies().getFirst().alternatives().getFirst().anomalies().getLast();
        assertEquals("$.cfg" + ".next".repeat(levels), leaf.path().toString(), "the held anomalies move at every depth");
        assertEquals(Severity.WARNING, leaf.severity());
        assertTrue(leaf == moved.anomalies().getLast(), "an instance held at several places is moved once");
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
