package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

/**
 * The report as an integrator uses it: its own categories, its own anomalies, merged into the report of the
 * validator under a path, and a severity replaced by the options (FR-027; report-format contract "Integrator
 * categories").
 *
 * <p>This test pins the format: an integrator adds its checks to the ones of the library without
 * re-implementing the report.
 */
class IntegratorReportTest {

    private static final Category PRECISION = Category.of("test:custom", Severity.WARNING);

    @Test
    void buildsAnAnomalyOfAnIntegratorCategory() {
        final Anomaly anomaly = Anomaly.builder(Path.of("a", 1), PRECISION)
                .expected("a number of two decimals at most")
                .foundValue(1.23456)
                .message("The value loses precision.")
                .build();

        assertEquals(PRECISION, anomaly.category());
        assertEquals(Severity.WARNING, anomaly.severity(), "the default severity of the category");
        assertEquals(Path.of("a", 1), anomaly.path());
        assertEquals("1.23456", anomaly.found());
        assertEquals("WARNING $.a[1] [test:custom] The value loses precision.", anomaly.toString());
    }

    @Test
    void mergesTheReportOfTheValidatorWithItsOwnUnderAPrefix() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("port", Schemas.integer()).build());
        final ValidationReport validation = Validator.of(document).validate(Map.of("port", "abc"));
        final ValidationReport mine = ValidationReport.of(List.of(Anomaly.builder(Path.of("note"), PRECISION)
                        .expected("a number of two decimals at most")
                        .foundValue(1.5)
                        .message("The value loses precision.")
                        .build()))
                .prefixed(Path.of("custom"));

        final ValidationReport merged = ValidationReport.merge(validation, mine);

        assertEquals(
                "ERROR $.port [wrong-type] Expected integer, found \"abc\".\n"
                        + "WARNING $.custom.note [test:custom] The value loses precision.\n",
                merged.format(),
                "one line per anomaly, in the order of the merge");
        assertFalse(merged.isSuccess(), "the error of the validator is kept");
        assertEquals(1, merged.errors().size());
        assertEquals(1, merged.warnings().size());

        final ValidationReport rebased = merged.prefixed(Path.of("doc"));
        assertEquals(
                "ERROR $.doc.port [wrong-type] Expected integer, found \"abc\".\n"
                        + "WARNING $.doc.custom.note [test:custom] The value loses precision.\n",
                rebased.format(),
                "a whole report is rebased too");
    }

    @Test
    void aReportOfIntegratorWarningsIsASuccess() {
        final ValidationReport mine = ValidationReport.of(List.of(Anomaly.builder(Path.root(), PRECISION)
                .foundValue("the value of the adapter")
                .message("The adapter replaced the value.")
                .build()));

        assertTrue(mine.isSuccess());
        assertEquals("WARNING $ [test:custom] The adapter replaced the value.\n", mine.format());
    }

    @Test
    void replacesTheSeverityOfAnIntegratorCategory() {
        final ValidationOptions options =
                ValidationOptions.builder().severity(PRECISION, Severity.ERROR).build();

        assertEquals(Severity.ERROR, options.severityOf(PRECISION));
        assertEquals(
                Severity.WARNING,
                ValidationOptions.defaults().severityOf(PRECISION),
                "without an option, the category declares its own severity");

        final ValidationReport strict = ValidationReport.of(List.of(Anomaly.builder(Path.root(), PRECISION)
                        .foundValue(1.23456)
                        .message("Too precise.")
                        .build()))
                .withSeverity(PRECISION, Severity.ERROR);
        assertFalse(strict.isSuccess(), "the strict mode of an integrator");
        assertEquals("ERROR $ [test:custom] Too precise.\n", strict.format());
    }
}
