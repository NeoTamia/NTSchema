package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The options of a validation: the default severities, the replacement of the severity of a category, core or integrator, and the check of the formats as
 * annotations (data-model.md {@code ValidationOptions}; FR-022, FR-029).
 */
class ValidationOptionsTest {

    @Test
    void defaultsToTheSeverityOfEachCategory() {
        final ValidationOptions options = ValidationOptions.defaults();

        for (Category category : coreCategories()) {
            assertEquals(category.defaultSeverity(), options.severityOf(category), "the default of " + category);
        }
        assertEquals(Severity.ERROR, options.severityOf(Category.of("ntconfig:precision-loss", Severity.ERROR)),
                "an integrator category keeps the severity it declares");
        assertEquals(Severity.WARNING, options.severityOf(Category.of("ntconfig:precision-loss", Severity.WARNING)),
                "an integrator category replaces nothing by default");
    }

    @Test
    void replacesTheSeverityOfACoreCategoryAndOfAnIntegratorCategory() {
        final Category integrator = Category.of("ntconfig:precision-loss", Severity.ERROR);
        final ValidationOptions options = ValidationOptions.builder().severity(Category.UNKNOWN_KEY, Severity.WARNING)
                .severity(Category.DECIMAL_FOR_INTEGER, Severity.ERROR).severity(integrator, Severity.WARNING).build();

        assertEquals(Severity.WARNING, options.severityOf(Category.UNKNOWN_KEY));
        assertEquals(Severity.ERROR, options.severityOf(Category.DECIMAL_FOR_INTEGER), "a warning becomes an error");
        assertEquals(Severity.WARNING, options.severityOf(integrator), "equality by code finds the entry");
        assertEquals(Severity.WARNING, options.severityOf(Category.of("ntconfig:precision-loss", Severity.WARNING)), "another instance of the same code");
        assertEquals(Severity.ERROR, options.severityOf(Category.WRONG_TYPE), "the others are untouched");
        assertEquals(Severity.ERROR, ValidationOptions.defaults().severityOf(Category.UNKNOWN_KEY), "no leak");
    }

    @Test
    void theBuiltOptionsCopyTheEntriesOfTheirBuilder() {
        final ValidationOptions.Builder builder = ValidationOptions.builder().severity(Category.UNKNOWN_KEY, Severity.WARNING);
        final ValidationOptions options = builder.build();

        builder.severity(Category.WRONG_TYPE, Severity.WARNING);

        assertEquals(Severity.ERROR, options.severityOf(Category.WRONG_TYPE), "the built options copied the entries they had");
        assertEquals(Severity.WARNING, builder.build().severityOf(Category.WRONG_TYPE), "the builder kept the change");
    }

    @Test
    void buildsTheDefaultOptionsWhenNothingIsReplaced() {
        final ValidationOptions options = ValidationOptions.builder().build();

        assertSame(ValidationOptions.defaults(), options, "nothing to replace, the default options themselves");
        assertEquals(Severity.ERROR, options.severityOf(Category.WRONG_TYPE));
    }

    @Test
    void checksTheFormatsByDefault() {
        assertTrue(ValidationOptions.defaults().checksFormats(), "the formats of the model are checked by default");
        assertTrue(ValidationOptions.builder().build().checksFormats());
        assertTrue(ValidationOptions.builder().severity(Category.UNKNOWN_KEY, Severity.WARNING).build().checksFormats(),
                "a severity leaves the formats checked");
        assertFalse(ValidationOptions.builder().checkFormats(false).build().checksFormats());
        assertTrue(ValidationOptions.builder().checkFormats(false).checkFormats(true).build().checksFormats(), "the last call wins");
    }

    @Test
    void turnsTheStandardFormatsOffAndKeepsTheLocalOnesChecked() {
        final SchemaDocument document = formats();
        final ValidationOptions options = ValidationOptions.builder().checkFormats(false).build();

        for (String format : List.of("date", "uri", "regex")) {
            assertFalse(reports(document, options, format), format + " is not checked when the formats are annotations");
            assertTrue(reports(document, ValidationOptions.defaults(), format), format + " is checked by default");
        }
        for (String local : List.of("when", "at")) {
            assertTrue(reports(document, options, local), local + " is written as a pattern, which every validation asserts");
        }
    }

    @Test
    void refusesANullArgument() {
        assertThrows(NullPointerException.class, () -> ValidationOptions.defaults().severityOf(null));
        assertThrows(NullPointerException.class, () -> ValidationOptions.builder().severity(null, Severity.ERROR));
        assertThrows(NullPointerException.class, () -> ValidationOptions.builder().severity(Category.UNKNOWN_KEY, null));
    }

    /**
     * One document with a text of each format the check of {@code format} covers, and the two local formats of spec 001, which are written as a pattern.
     */
    private static SchemaDocument formats() {
        return SchemaDocument.builder()
                .root(Schemas.object().property("date", Schemas.string().format(StringFormat.DATE)).property("uri", Schemas.string().format(StringFormat.URI))
                        .property("regex", Schemas.string().format(StringFormat.REGEX)).property("when", Schemas.string().format(StringFormat.LOCAL_DATE_TIME))
                        .property("at", Schemas.string().format(StringFormat.LOCAL_TIME)))
                .build();
    }

    /**
     * A text that each property of {@link #formats()} refuses.
     */
    private static final Map<String, String> INVALID = Map.of("date", "2026-13-01", "uri", "/relative", "regex", "[", "when", "2026-01-01", "at", "10:00Z");

    /**
     * Tells whether the validation of a text that fails the format of a property reports an anomaly.
     */
    private static boolean reports(SchemaDocument document, ValidationOptions options, String property) {
        return !Validator.of(document, options).validate(Map.of(property, INVALID.get(property))).isSuccess();
    }

    private static List<Category> coreCategories() {
        return List.of(Category.MISSING_VALUE, Category.UNKNOWN_KEY, Category.WRONG_TYPE, Category.OUT_OF_RANGE, Category.NOT_MULTIPLE_OF,
                Category.INVALID_FORMAT, Category.PATTERN_MISMATCH, Category.INVALID_LENGTH, Category.INVALID_SIZE, Category.DUPLICATE, Category.NOT_IN_ENUM,
                Category.DECIMAL_FOR_INTEGER, Category.CYCLIC_VALUE);
    }
}
