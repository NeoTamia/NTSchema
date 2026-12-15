package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The report: the success rule, the operations an integrator needs, and the form of a line of
 * {@code format()} (FR-022, FR-026, FR-027; report-format contract "Line of format()").
 */
class ValidationReportTest {

    @Test
    void anEmptyReportIsASuccess() {
        final ValidationReport report = ValidationReport.empty();

        assertTrue(report.anomalies().isEmpty());
        assertTrue(report.errors().isEmpty());
        assertTrue(report.warnings().isEmpty());
        assertTrue(report.isSuccess());
        assertEquals("", report.format(), "no line for no anomaly");
    }

    @Test
    void isAFailureFromOneErrorOnly() {
        final Anomaly error = anomaly(Path.of("a"), Category.WRONG_TYPE);
        final Anomaly warning = anomaly(Path.of("b"), Category.DECIMAL_FOR_INTEGER);

        assertFalse(ValidationReport.of(List.of(error)).isSuccess(), "one error fails the report");
        assertTrue(ValidationReport.of(List.of(warning)).isSuccess(), "a report of warnings is a success");
        assertFalse(ValidationReport.of(List.of(warning, error)).isSuccess());
    }

    @Test
    void separatesErrorsFromWarningsInTheOrderOfTheReport() {
        final Anomaly first = anomaly(Path.of("a"), Category.WRONG_TYPE);
        final Anomaly warning = anomaly(Path.of("b"), Category.DECIMAL_FOR_INTEGER);
        final Anomaly last = anomaly(Path.of("c"), Category.MISSING_VALUE);
        final ValidationReport report = ValidationReport.of(List.of(first, warning, last));

        assertEquals(List.of(first, warning, last), report.anomalies(), "the order of the traversal is kept");
        assertEquals(List.of(first, last), report.errors());
        assertEquals(List.of(warning), report.warnings());
        assertEquals(3, report.anomalies().size());
    }

    @Test
    void copiesTheListGiven() {
        final List<Anomaly> anomalies = new ArrayList<>(List.of(anomaly(Path.of("a"), Category.WRONG_TYPE)));
        final ValidationReport report = ValidationReport.of(anomalies);

        anomalies.clear();

        assertEquals(1, report.anomalies().size(), "the report holds its own copy");
        assertThrows(
                UnsupportedOperationException.class,
                () -> report.anomalies().add(anomaly(Path.root(), Category.WRONG_TYPE)));
    }

    @Test
    void mergesInTheOrderOfTheArguments() {
        final Anomaly first = anomaly(Path.of("a"), Category.WRONG_TYPE);
        final Anomaly second = anomaly(Path.of("b"), Category.MISSING_VALUE);
        final Anomaly third = anomaly(Path.of("c"), Category.UNKNOWN_KEY);

        final ValidationReport merged = ValidationReport.merge(
                ValidationReport.empty(),
                ValidationReport.of(List.of(first)),
                ValidationReport.of(List.of(second, third)));

        assertEquals(List.of(first, second, third), merged.anomalies());
        assertTrue(ValidationReport.merge().isSuccess(), "no report at all is a success");
    }

    @Test
    void rebasesEveryAnomalyUnderAPath() {
        final ValidationReport report = ValidationReport.of(
                List.of(anomaly(Path.root(), Category.WRONG_TYPE), anomaly(Path.of("port"), Category.MISSING_VALUE)));

        final ValidationReport moved = report.prefixed(Path.of("servers", 2));

        assertEquals(Path.of("servers", 2), moved.anomalies().get(0).path());
        assertEquals(Path.of("servers", 2, "port"), moved.anomalies().get(1).path());
        assertEquals(Path.root(), report.anomalies().get(0).path(), "the original report is not modified");
        assertEquals(
                report.anomalies().get(0).category(), moved.anomalies().get(0).category());
    }

    @Test
    void replacesTheSeverityOfOneCategory() {
        final Anomaly unknownKey = anomaly(Path.of("prot"), Category.UNKNOWN_KEY);
        final Anomaly wrongType = anomaly(Path.of("port"), Category.WRONG_TYPE);

        final ValidationReport onlyUnknownKey = ValidationReport.of(List.of(unknownKey));
        final ValidationReport tolerant = onlyUnknownKey.withSeverity(Category.UNKNOWN_KEY, Severity.WARNING);
        assertFalse(onlyUnknownKey.isSuccess());
        assertEquals(Severity.WARNING, tolerant.anomalies().get(0).severity());
        assertTrue(tolerant.isSuccess(), "the only error became a warning");
        assertFalse(onlyUnknownKey.isSuccess(), "the original report is not modified");

        final ValidationReport partially = ValidationReport.of(List.of(unknownKey, wrongType))
                .withSeverity(Category.UNKNOWN_KEY, Severity.WARNING);
        assertEquals(Severity.WARNING, partially.anomalies().get(0).severity());
        assertEquals(Severity.ERROR, partially.anomalies().get(1).severity(), "the other categories are untouched");
        assertFalse(partially.isSuccess(), "one error is left");
        assertFalse(ValidationReport.of(List.of(unknownKey))
                .withSeverity(Category.UNKNOWN_KEY, Severity.ERROR)
                .isSuccess());
    }

    @Test
    void formatsOneLinePerAnomaly() {
        final ValidationReport report = ValidationReport.of(List.of(
                Anomaly.builder(Path.of("servers", 2, "port"), Category.WRONG_TYPE)
                        .expected("integer")
                        .foundValue("abc")
                        .message("Expected integer, found \"abc\".")
                        .build(),
                Anomaly.builder(Path.of("port"), Category.DECIMAL_FOR_INTEGER)
                        .expected("integer")
                        .foundValue(25565.0)
                        .message("Expected integer, found 25565.0 (accepted as 25565).")
                        .build()));

        assertEquals(
                "ERROR $.servers[2].port [wrong-type] Expected integer, found \"abc\".\n"
                        + "WARNING $.port [decimal-for-integer] Expected integer, found 25565.0 (accepted as 25565).\n",
                report.format());
    }

    @Test
    void keepsOneLinePerAnomalyWhenAMessageCarriesALineBreak() {
        final Anomaly anomaly = Anomaly.builder(Path.root(), Category.of("test:custom", Severity.ERROR))
                .expected("nothing")
                .found("\"x\"")
                .message("first line\nsecond line\r\nthird line")
                .build();

        final String formatted = ValidationReport.of(List.of(anomaly)).format();

        assertEquals("ERROR $ [test:custom] first line second line third line\n", formatted);
        assertEquals(1, formatted.lines().count(), "still one line per anomaly");
    }

    @Test
    void formatsThePrefixOfAnIntegratorCategory() {
        final ValidationReport report = ValidationReport.of(
                List.of(Anomaly.builder(Path.of("a.b"), Category.of("ntconfig:precision-loss", Severity.WARNING))
                        .expected("exact value")
                        .foundValue(1.5)
                        .message("The value loses precision.")
                        .build()));

        assertEquals("WARNING $['a.b'] [ntconfig:precision-loss] The value loses precision.\n", report.format());
    }

    @Test
    void doesNothingOnAnEmptyReport() {
        final ValidationReport empty = ValidationReport.empty();

        assertSame(empty, empty.prefixed(Path.of("a")), "there is no anomaly to move");
        assertSame(empty, empty.withSeverity(Category.UNKNOWN_KEY, Severity.WARNING));
        assertTrue(empty.prefixed(Path.of("a")).anomalies().isEmpty());
        assertTrue(empty.withSeverity(Category.UNKNOWN_KEY, Severity.WARNING)
                .anomalies()
                .isEmpty());
    }

    @Test
    void doesNotMoveAnEmptyReportUnderAPath() {
        final ValidationReport prefixed = ValidationReport.empty().prefixed(Path.of("a", 2));

        assertEquals("", prefixed.format());
        assertTrue(prefixed.isSuccess());
    }

    @Test
    void rendersItselfAsItsLinesOrAsASuccess() {
        assertEquals("ValidationReport{success}", ValidationReport.empty().toString());

        final Anomaly anomaly = Anomaly.builder(Path.of("port"), Category.DECIMAL_FOR_INTEGER)
                .expected("integer")
                .foundValue(25565.0)
                .message("Expected integer, found 25565.0 (accepted as 25565).")
                .build();

        assertEquals(
                "ValidationReport{WARNING $.port [decimal-for-integer] "
                        + "Expected integer, found 25565.0 (accepted as 25565).}",
                ValidationReport.of(List.of(anomaly)).toString());
    }

    private static Anomaly anomaly(Path path, Category category) {
        return Anomaly.builder(path, category)
                .expected("expected")
                .found("\"found\"")
                .build();
    }
}
