package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.fixtures.SampleModels;

/**
 * User Story 4, scenario 4: a recursive model validates data nested fifty levels deep, and the anomaly at the
 * bottom carries its full path; data nested a hundred thousand levels deep terminates without a
 * {@code StackOverflowError} (FR-028).
 *
 * <p>The traversal is iterative (research.md R11), and it resolves the references of the document since
 * US2: this class pins that property on a model that is recursive rather than on a hand-made chain.
 */
class RecursiveValidationTest {

    private static final Duration LIMIT = Duration.ofSeconds(30);

    @Test
    void carriesTheFullPathOfAnAnomalyFiftyLevelsDown() {
        final SchemaDocument document = SampleModels.all().get("recursive");
        final Object data = nested(50);

        final ValidationReport report =
                assertTimeoutPreemptively(LIMIT, () -> Validator.of(document).validate(data));

        assertEquals(1, report.anomalies().size(), "one anomaly at the bottom: " + report.format());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals("$" + ".children[0]".repeat(50) + ".name", anomaly.path().toString());
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals("text", anomaly.expected());
        assertEquals("42", anomaly.found());
    }

    @Test
    void terminatesOnDataNestedOverAHundredThousandLevels() {
        final SchemaDocument document = SampleModels.all().get("recursive");
        final Object data = nested(100_000);

        final ValidationReport report =
                assertTimeoutPreemptively(LIMIT, () -> Validator.of(document).validate(data));

        assertEquals(1, report.anomalies().size());
        assertEquals(
                2 * 100_000 + 1,
                report.anomalies().get(0).path().segments().size(),
                "one segment per descent, no StackOverflowError");
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category(), "the innermost name is not a text");
    }

    @Test
    void acceptsDataNestedFiftyLevelsDeep() {
        final SchemaDocument document = SampleModels.all().get("recursive");
        final Object data = nested(50, "leaf");

        final ValidationReport report =
                assertTimeoutPreemptively(LIMIT, () -> Validator.of(document).validate(data));

        assertTrue(report.isSuccess(), () -> "a conforming chain: " + report.format());
    }

    /** A chain of {@code levels} nodes, the innermost one holding a name that is not a text. */
    private static Object nested(int levels) {
        return nested(levels, 42);
    }

    /**
     * A chain of {@code levels} nodes, the innermost one holding {@code innermost} as its name.
     *
     * <p>Built from the bottom up, without recursion: the test must not overflow the stack either.
     */
    private static Object nested(int levels, Object innermost) {
        final Map<String, Object> bottom = new LinkedHashMap<>();
        bottom.put("name", innermost);
        Object data = bottom;
        for (int level = 0; level < levels; level++) {
            final Map<String, Object> node = new LinkedHashMap<>();
            node.put("name", "node");
            node.put("children", List.of(data));
            data = node;
        }
        return data;
    }
}
