package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The validator against the scalar shapes and the objects: one assertion per row of the acceptance scenarios of
 * US2, on the path, the category, the severity, the expected and the found value (FR-020 to FR-029).
 *
 * <p>The message is only checked by substring, and only when it carries a suggestion: the report-format
 * contract states that the text of a message is not contractual.
 */
class ValidatorTest {

    @Test
    void acceptsAConformingValue() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("host", Schemas.string().minLength(1))
                .property("port", Schemas.integer().range(1, 65535))
                .build());
        final Map<String, Object> data = mapOf("host", "localhost", "port", 25565);

        final ValidationReport report = validate(document, data);

        assertTrue(report.anomalies().isEmpty(), () -> report.format());
        assertTrue(report.isSuccess());
    }

    @Test
    void reportsAValueOutsideTheEnumerationWithASuggestion() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.enumOf("easy", "normal", "hard").build());

        final ValidationReport report = validate(document, "Hard");

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Path.root(), anomaly.path());
        assertEquals(Category.NOT_IN_ENUM, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("one of: \"easy\", \"normal\", \"hard\"", anomaly.expected());
        assertEquals("\"Hard\"", anomaly.found());
        assertTrue(anomaly.message().contains("did you mean \"hard\""), anomaly.message());
        assertFalse(report.isSuccess());
    }

    @Test
    void comparesTheEnumerationWithJsonEquality() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.enumOf(1, "two").build());

        assertTrue(validate(document, 1.0).isSuccess(), "1.0 is the integer 1");
        assertTrue(validate(document, new BigDecimal("1.00")).isSuccess());
        assertTrue(validate(document, 1).isSuccess());
        assertFalse(validate(document, 2).isSuccess());
        assertEquals(
                Category.NOT_IN_ENUM, validate(document, 2).anomalies().get(0).category());
    }

    @Test
    void reportsAValueOutsideTheModelInAnEnumerationAsAWrongType() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.enumOf("easy", "normal", "hard").build());

        final Anomaly notANumber = validate(document, Double.NaN).anomalies().get(0);
        assertEquals(Category.WRONG_TYPE, notANumber.category(), "NaN is outside the generic model");
        assertEquals(Path.root(), notANumber.path());
        assertEquals(Severity.ERROR, notANumber.severity());
        assertEquals("one of: \"easy\", \"normal\", \"hard\"", notANumber.expected());
        assertEquals("NaN", notANumber.found());

        final Anomaly infinity =
                validate(document, Double.POSITIVE_INFINITY).anomalies().get(0);
        assertEquals(Category.WRONG_TYPE, infinity.category());
        assertEquals("Infinity", infinity.found());

        final Anomaly date =
                validate(document, LocalDate.of(2026, 1, 1)).anomalies().get(0);
        assertEquals(Category.WRONG_TYPE, date.category());
        assertEquals("<java.time.LocalDate>", date.found());

        assertEquals(
                Category.NOT_IN_ENUM,
                validate(document, "Hard").anomalies().get(0).category(),
                "a text of the model stays a not-in-enum");
    }

    @Test
    void reportsAnInvalidStandardFormat() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.string().format(StringFormat.DATE).build());

        final ValidationReport report = validate(document, "2026-13-01");

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Category.INVALID_FORMAT, anomaly.category());
        assertEquals(Path.root(), anomaly.path());
        assertTrue(anomaly.expected().contains("date"), anomaly.expected());
        assertEquals("\"2026-13-01\"", anomaly.found());
    }

    @Test
    void reportsAnInvalidLocalFormat() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.string().format(StringFormat.LOCAL_TIME).build());

        assertEquals(
                Category.INVALID_FORMAT,
                validate(document, "24:00").anomalies().get(0).category());
        assertTrue(validate(document, "10:00").isSuccess());
    }

    @Test
    void warnsOnADecimalWithAZeroFractionalPartForAnInteger() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.integer().range(1, 65535).build());

        final ValidationReport report = validate(document, 25565.0);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Category.DECIMAL_FOR_INTEGER, anomaly.category());
        assertEquals(Severity.WARNING, anomaly.severity());
        assertEquals(Path.root(), anomaly.path());
        assertEquals("integer", anomaly.expected());
        assertEquals("25565.0", anomaly.found());
        assertTrue(report.isSuccess(), "a warning does not fail the report");
    }

    @Test
    void warnsThenChecksTheOtherConstraintsOfAWholeDecimal() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.integer().range(1, 100).build());

        final ValidationReport report = validate(document, 25565.0);

        assertEquals(List.of("$ decimal-for-integer", "$ out-of-range"), positions(report));
        assertEquals(">= 1 and <= 100", report.anomalies().get(1).expected());
        assertEquals("25565.0", report.anomalies().get(1).found());
        assertFalse(report.isSuccess());
    }

    @Test
    void refusesADecimalWithANonZeroFractionalPartForAnInteger() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.integer().range(1, 65535).build());

        final ValidationReport report = validate(document, 25565.5);

        assertEquals(List.of("$ wrong-type"), positions(report), "one anomaly and no cascade");
        assertEquals("integer", report.anomalies().get(0).expected());
        assertEquals("25565.5", report.anomalies().get(0).found());
    }

    @Test
    void rendersAKeyWithADotOrABracketUnambiguously() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("a.b", Schemas.object().property("port", Schemas.integer()))
                .build());

        final ValidationReport report = validate(document, mapOf("a.b", mapOf("port", "abc")));

        assertEquals(1, report.anomalies().size());
        assertEquals("$['a.b'].port", report.anomalies().get(0).path().toString());
        assertEquals("$['a.b']['port']", report.anomalies().get(0).path().toNormalizedPath());
        assertEquals("integer", report.anomalies().get(0).expected());
        assertEquals("\"abc\"", report.anomalies().get(0).found());
    }

    @Test
    void saysNothingOfAnAbsentProperty() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("port", Schemas.integer().nullable(false))
                .build());

        final ValidationReport report = validate(document, mapOf());

        assertTrue(report.anomalies().isEmpty(), "an absent key is not an anomaly (FR-025)");
        assertTrue(report.isSuccess());
    }

    @Test
    void reportsAValuePresentAndNullForAShapeThatDoesNotAcceptIt() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("port", Schemas.integer()).build());

        final ValidationReport report = validate(document, mapOf("port", null));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Path.of("port"), anomaly.path());
        assertEquals(Category.MISSING_VALUE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("integer", anomaly.expected());
        assertEquals("null", anomaly.found());
    }

    @Test
    void acceptsNullOnANullableShape() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("port", Schemas.integer().nullable(true))
                .build());

        assertTrue(validate(document, mapOf("port", null)).isSuccess());
    }

    @Test
    void stopsAtTheFirstAnomalyOfAValue() {
        final SchemaDocument withBounds = SchemaDocument.of(
                Schemas.string().minLength(5).maxLength(10).pattern("^[a-z]+$").build());

        assertEquals(List.of("$ wrong-type"), positions(validate(withBounds, 12)), "no cascade after wrong-type");
        assertEquals(
                List.of("$ missing-value"),
                positions(
                        validate(SchemaDocument.of(Schemas.string().minLength(5).build()), null)),
                "no cascade after missing-value");
        assertEquals(
                List.of("$ pattern-mismatch", "$ invalid-length"),
                positions(validate(withBounds, "AB")),
                "the constraints follow the order of the contract");
    }

    @Test
    void reportsAnUnknownKeyWithASuggestion() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("host", Schemas.string())
                .property("port", Schemas.integer())
                .build());

        final ValidationReport report = validate(document, mapOf("prot", "localhost"));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Path.of("prot"), anomaly.path(), "the path of the unknown key itself");
        assertEquals(Category.UNKNOWN_KEY, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("one of: host, port", anomaly.expected());
        assertEquals("\"prot\"", anomaly.found());
        assertTrue(anomaly.message().contains("did you mean \"port\""), anomaly.message());
    }

    @Test
    void acceptsADeclaredExtraName() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("servers", Schemas.any())
                .allowExtra("$schema")
                .build());

        assertTrue(validate(document, mapOf("$schema", "./schema.json", "servers", List.of()))
                .isSuccess());

        final ValidationReport report = validate(document, mapOf("$id", "x"));
        assertEquals(1, report.anomalies().size(), "the other keys stay unknown");
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Path.of("$id"), anomaly.path());
        assertEquals(Category.UNKNOWN_KEY, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("one of: servers, $schema", anomaly.expected(), "the extra names are admitted keys too");
        assertEquals("\"$id\"", anomaly.found());
    }

    @Test
    void reportsAnUnknownKeyOfAClosedObjectWithoutProperties() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object().build());

        final ValidationReport report = validate(document, mapOf("a", 1));

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Category.UNKNOWN_KEY, anomaly.category());
        assertEquals(Path.of("a"), anomaly.path());
        assertEquals("no key", anomaly.expected(), "a closed object that declares nothing admits no key");
        assertEquals("\"a\"", anomaly.found());
    }

    @Test
    void acceptsAnythingInAnOpenObject() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("host", Schemas.string()).open().build());

        assertTrue(validate(document, mapOf("host", "localhost", "whatever", 1)).isSuccess());
        assertEquals(
                Category.WRONG_TYPE,
                validate(document, mapOf("host", 1)).anomalies().get(0).category(),
                "a declared key is still checked");
    }

    @Test
    void checksTheAdditionalPropertiesOfATypedObject() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("host", Schemas.string())
                .additional(Schemas.integer().build())
                .build());

        final ValidationReport report = validate(document, mapOf("host", "localhost", "extra", "abc"));

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.of("extra"), report.anomalies().get(0).path());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("integer", report.anomalies().get(0).expected());
        assertTrue(validate(document, mapOf("host", "localhost", "extra", 1)).isSuccess());
    }

    @Test
    void mixesTheUnknownKeysAndTheChildrenInTheOrderOfTheData() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("a", Schemas.integer())
                .property("b", Schemas.integer())
                .build());
        final Map<String, Object> data = new LinkedHashMap<>();
        data.put("a", "abc");
        data.put("unknown1", 1);
        data.put("b", 2.0);
        data.put("unknown2", 2);

        final ValidationReport report = validate(document, data);

        assertEquals(
                List.of(
                        "$.a wrong-type",
                        "$.unknown1 unknown-key",
                        "$.b decimal-for-integer",
                        "$.unknown2 unknown-key"),
                positions(report),
                "one depth-first order, following the data (gap E7)");
    }

    @Test
    void countsTheLengthInCodePoints() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.string().minLength(2).build());

        final ValidationReport report = validate(document, "😀");

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.INVALID_LENGTH, report.anomalies().get(0).category());
        assertEquals("length >= 2", report.anomalies().get(0).expected());
        assertEquals("\"😀\"", report.anomalies().get(0).found());
    }

    @Test
    void refusesATextLongerThanItsMaximum() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.string().maxLength(3).build());

        assertTrue(validate(document, "abc").isSuccess(), "three code points are within the maximum");

        final ValidationReport report = validate(document, "abcd");

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.INVALID_LENGTH, report.anomalies().get(0).category());
        assertEquals(Severity.ERROR, report.anomalies().get(0).severity());
        assertEquals("length <= 3", report.anomalies().get(0).expected());
        assertEquals("\"abcd\"", report.anomalies().get(0).found());
        assertFalse(report.isSuccess());
    }

    @Test
    void searchesThePatternWithoutAnchoring() {
        assertTrue(validate(SchemaDocument.of(Schemas.string().pattern("[a-z]+").build()), "123abc")
                .isSuccess());
        assertEquals(
                Category.PATTERN_MISMATCH,
                validate(SchemaDocument.of(Schemas.string().pattern("^[a-z]+$").build()), "Abc")
                        .anomalies()
                        .get(0)
                        .category());
        assertEquals(
                Category.PATTERN_MISMATCH,
                validate(SchemaDocument.of(Schemas.string().pattern("^abc$").build()), "abc\n")
                        .anomalies()
                        .get(0)
                        .category(),
                "the strict end of ECMA-262 refuses a trailing line break");
        assertEquals(
                "match for ^[a-z]+$",
                validate(SchemaDocument.of(Schemas.string().pattern("^[a-z]+$").build()), "Abc")
                        .anomalies()
                        .get(0)
                        .expected());
    }

    @Test
    void checksAMultipleOfExactly() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.number().multipleOf(0.1).build());

        assertTrue(validate(document, 0.3).isSuccess(), "0.3 is a multiple of 0.1");
        assertTrue(validate(document, new BigDecimal("0.3")).isSuccess());
        assertTrue(
                validate(
                                SchemaDocument.of(Schemas.number()
                                        .multipleOf(new BigDecimal("0.1"))
                                        .build()),
                                0.3)
                        .isSuccess(),
                "the multiple is exact whatever the type of the bound");
        assertEquals(
                Category.NOT_MULTIPLE_OF,
                validate(document, 0.35).anomalies().get(0).category());
        assertEquals(
                "multiple of 0.1", validate(document, 0.35).anomalies().get(0).expected());
    }

    @Test
    void acceptsZeroAsAMultipleOfEveryShape() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.integer().multipleOf(5).build());

        assertTrue(validate(document, 0).isSuccess(), "zero is a multiple of every non-zero number");
        assertTrue(validate(document, new BigDecimal("0.00")).isSuccess());
        assertEquals(
                Category.NOT_MULTIPLE_OF,
                validate(document, 1).anomalies().get(0).category(),
                "the other values are still checked");
    }

    @Test
    void decidesAMultipleWithoutExpandingTheExponent() {
        final BigDecimal huge = new BigDecimal("1E+100000000");
        final BigDecimal tiny = new BigDecimal("1E-100000000");
        final SchemaDocument unit =
                SchemaDocument.of(Schemas.number().multipleOf(1).build());
        final SchemaDocument three =
                SchemaDocument.of(Schemas.number().multipleOf(3).build());

        assertTrue(
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(unit, huge))
                        .isSuccess(),
                "1E+100000000 is a multiple of 1");
        assertEquals(
                Category.NOT_MULTIPLE_OF,
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(three, huge))
                        .anomalies()
                        .get(0)
                        .category(),
                "10 is 1 modulo 3, so 1E+100000000 is not a multiple of 3");
        assertEquals(
                Category.NOT_MULTIPLE_OF,
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(three, tiny))
                        .anomalies()
                        .get(0)
                        .category(),
                "1E-100000000 is not a multiple of 3");
        assertEquals(
                "1E+100000000",
                assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(three, huge))
                        .anomalies()
                        .get(0)
                        .found(),
                "the found value is rendered without expanding it");
        assertTrue(validate(SchemaDocument.of(Schemas.number().multipleOf(0.1).build()), new BigDecimal("0.3"))
                .isSuccess());
    }

    @Test
    void checksBoundsBeyondSixtyFourBits() {
        final BigInteger bound = new BigInteger("9223372036854775808");
        final SchemaDocument document =
                SchemaDocument.of(Schemas.integer().minimum(bound).build());

        final ValidationReport report = validate(document, Long.MAX_VALUE);

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.OUT_OF_RANGE, report.anomalies().get(0).category());
        assertEquals(">= 9223372036854775808", report.anomalies().get(0).expected());
        assertEquals("9223372036854775807", report.anomalies().get(0).found());
        assertTrue(validate(document, bound).isSuccess());
    }

    @Test
    void checksAnExclusiveBound() {
        final SchemaDocument exclusiveMinimum =
                SchemaDocument.of(Schemas.integer().exclusiveMinimum(5).build());

        final ValidationReport tooLow = validate(exclusiveMinimum, 5);
        assertEquals(1, tooLow.anomalies().size());
        assertEquals(Category.OUT_OF_RANGE, tooLow.anomalies().get(0).category());
        assertEquals("> 5", tooLow.anomalies().get(0).expected(), "the clause of the exclusive bound alone");
        assertEquals("5", tooLow.anomalies().get(0).found());
        assertTrue(validate(exclusiveMinimum, 6).isSuccess());

        final SchemaDocument exclusiveMaximum =
                SchemaDocument.of(Schemas.integer().exclusiveMaximum(5).build());

        final ValidationReport tooHigh = validate(exclusiveMaximum, 5);
        assertEquals(1, tooHigh.anomalies().size());
        assertEquals(Category.OUT_OF_RANGE, tooHigh.anomalies().get(0).category());
        assertEquals("< 5", tooHigh.anomalies().get(0).expected());
        assertEquals("5", tooHigh.anomalies().get(0).found());
        assertTrue(validate(exclusiveMaximum, 4).isSuccess());
    }

    @Test
    void reportsATypeOutsideTheGenericModel() {
        final SchemaDocument primitive = SchemaDocument.of(Schemas.string().build());

        final ValidationReport report = validate(primitive, LocalDate.of(2026, 1, 1));
        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("<java.time.LocalDate>", report.anomalies().get(0).found());

        assertEquals(
                "<java.util.concurrent.atomic.AtomicInteger>",
                validate(SchemaDocument.of(Schemas.integer().build()), new AtomicInteger(1))
                        .anomalies()
                        .get(0)
                        .found());
        assertEquals(
                "NaN",
                validate(SchemaDocument.of(Schemas.number().build()), Double.NaN)
                        .anomalies()
                        .get(0)
                        .found(),
                "a NaN is classified before any conversion");
        assertEquals(
                Category.WRONG_TYPE,
                validate(SchemaDocument.of(Schemas.number().build()), Double.POSITIVE_INFINITY)
                        .anomalies()
                        .get(0)
                        .category());
    }

    @Test
    void acceptsEverythingInAFreeShapeAndOnlyNullInANullShape() {
        final SchemaDocument any = SchemaDocument.of(Schemas.any().build());
        assertTrue(validate(any, null).isSuccess());
        assertTrue(validate(any, mapOf("a", List.of(1, "b"))).isSuccess());
        assertTrue(validate(any, LocalDate.of(2026, 1, 1)).isSuccess(), "a free shape checks nothing");

        final SchemaDocument nul = SchemaDocument.of(Schemas.nul().build());
        assertTrue(validate(nul, null).isSuccess());
        final ValidationReport report = validate(nul, 1);
        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("null", report.anomalies().get(0).expected());
    }

    @Test
    void refusesAValueOfAnotherTypeForABooleanShape() {
        final SchemaDocument document = SchemaDocument.of(Schemas.bool().build());

        assertTrue(validate(document, true).isSuccess());

        final ValidationReport report = validate(document, "true");

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("boolean", report.anomalies().get(0).expected());
        assertEquals("\"true\"", report.anomalies().get(0).found());
    }

    @Test
    void acceptsAnIntegerForADecimalShapeAndRefusesTheOtherTypes() {
        final SchemaDocument document = SchemaDocument.of(Schemas.number().build());

        assertTrue(validate(document, 1).isSuccess(), "an integer is a decimal");
        assertTrue(validate(document, 1.5).isSuccess());

        final ValidationReport report = validate(document, "1.5");

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("decimal", report.anomalies().get(0).expected());
        assertEquals("\"1.5\"", report.anomalies().get(0).found());
    }

    @Test
    void namesTheShapeAMissingValueShouldHaveHad() {
        assertEquals("text", expectationOfAMissingValue(Schemas.string().build()));
        assertEquals("integer", expectationOfAMissingValue(Schemas.integer().build()));
        assertEquals("decimal", expectationOfAMissingValue(Schemas.number().build()));
        assertEquals("boolean", expectationOfAMissingValue(Schemas.bool().build()));
        assertEquals(
                "null",
                expectationOfAMissingValue(SchemaDocument.builder()
                        .define("Nothing", Schemas.nul().build())
                        .root(Schemas.ref("Nothing"))
                        .build()),
                "a null shape always accepts null: only a reference to one can find it missing");
        assertEquals("object", expectationOfAMissingValue(Schemas.object().build()));
        assertEquals(
                "object", expectationOfAMissingValue(Schemas.map(Schemas.any()).build()));
        assertEquals(
                "list", expectationOfAMissingValue(Schemas.list(Schemas.any()).build()));
        assertEquals(
                "set", expectationOfAMissingValue(Schemas.set(Schemas.any()).build()));
        assertEquals(
                "list of 2 items",
                expectationOfAMissingValue(
                        Schemas.tuple(Schemas.any().build(), Schemas.any().build())
                                .build()));
        assertEquals(
                "one of: \"easy\", \"hard\"",
                expectationOfAMissingValue(Schemas.enumOf("easy", "hard").build()));
    }

    @Test
    void followsTheSeverityReplacedByTheOptions() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("host", Schemas.string()).build());

        final ValidationReport tolerant = Validator.of(
                        document,
                        ValidationOptions.builder()
                                .severity(Category.UNKNOWN_KEY, Severity.WARNING)
                                .build())
                .validate(mapOf("prot", "localhost"));
        assertEquals(Severity.WARNING, tolerant.anomalies().get(0).severity());
        assertTrue(tolerant.isSuccess(), "an unknown key as a warning is a success");

        final ValidationReport strict = Validator.of(
                        SchemaDocument.of(Schemas.integer().range(1, 65535).build()),
                        ValidationOptions.builder()
                                .severity(Category.DECIMAL_FOR_INTEGER, Severity.ERROR)
                                .build())
                .validate(25565.0);
        assertEquals(Severity.ERROR, strict.anomalies().get(0).severity());
        assertFalse(strict.isSuccess());
    }

    @Test
    void refusesNullOptions() {
        assertThrows(
                NullPointerException.class,
                () -> Validator.of(SchemaDocument.of(Schemas.any().build()), null));
    }

    @Test
    void validatesTheSameDocumentTwiceWithoutKeepingState() {
        final Validator validator =
                Validator.of(SchemaDocument.of(Schemas.integer().build()));

        assertFalse(validator.validate("abc").isSuccess());
        assertTrue(validator.validate(1).isSuccess());
        assertEquals(
                Category.WRONG_TYPE,
                validator.validate("abc").anomalies().get(0).category());
        assertEquals(
                Category.MISSING_VALUE,
                validator.validate(null).anomalies().get(0).category());
    }

    /** The expectation a {@code null} value reports for one shape, which is the name of that shape. */
    private static String expectationOfAMissingValue(Schema shape) {
        return expectationOfAMissingValue(SchemaDocument.of(shape));
    }

    private static String expectationOfAMissingValue(SchemaDocument document) {
        final ValidationReport report = validate(document, null);

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.MISSING_VALUE, report.anomalies().get(0).category());
        assertEquals("null", report.anomalies().get(0).found());
        assertFalse(report.isSuccess());

        return report.anomalies().get(0).expected();
    }

    private static ValidationReport validate(SchemaDocument document, Object data) {
        return Validator.of(document).validate(data);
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
