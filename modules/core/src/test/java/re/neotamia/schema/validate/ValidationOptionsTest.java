package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The options of a validation: the default severities, and the replacement of the severity of a category,
 * core or integrator (data-model.md {@code ValidationOptions}; FR-029).
 */
class ValidationOptionsTest {

    @Test
    void defaultsToTheSeverityOfEachCategory() {
        final ValidationOptions options = ValidationOptions.defaults();

        for (Category category : coreCategories()) {
            assertEquals(category.defaultSeverity(), options.severityOf(category), "the default of " + category);
        }
        assertEquals(
                Severity.ERROR,
                options.severityOf(Category.of("ntconfig:precision-loss", Severity.ERROR)),
                "an integrator category keeps the severity it declares");
        assertEquals(
                Severity.WARNING,
                options.severityOf(Category.of("ntconfig:precision-loss", Severity.WARNING)),
                "an integrator category replaces nothing by default");
    }

    @Test
    void replacesTheSeverityOfACoreCategoryAndOfAnIntegratorCategory() {
        final Category integrator = Category.of("ntconfig:precision-loss", Severity.ERROR);
        final ValidationOptions options = ValidationOptions.builder()
                .severity(Category.UNKNOWN_KEY, Severity.WARNING)
                .severity(Category.DECIMAL_FOR_INTEGER, Severity.ERROR)
                .severity(integrator, Severity.WARNING)
                .build();

        assertEquals(Severity.WARNING, options.severityOf(Category.UNKNOWN_KEY));
        assertEquals(Severity.ERROR, options.severityOf(Category.DECIMAL_FOR_INTEGER), "a warning becomes an error");
        assertEquals(Severity.WARNING, options.severityOf(integrator), "equality by code finds the entry");
        assertEquals(
                Severity.WARNING,
                options.severityOf(Category.of("ntconfig:precision-loss", Severity.WARNING)),
                "another instance of the same code");
        assertEquals(Severity.ERROR, options.severityOf(Category.WRONG_TYPE), "the others are untouched");
        assertEquals(Severity.ERROR, ValidationOptions.defaults().severityOf(Category.UNKNOWN_KEY), "no leak");
    }

    @Test
    void theBuiltOptionsCopyTheEntriesOfTheirBuilder() {
        final ValidationOptions.Builder builder =
                ValidationOptions.builder().severity(Category.UNKNOWN_KEY, Severity.WARNING);
        final ValidationOptions options = builder.build();

        builder.severity(Category.WRONG_TYPE, Severity.WARNING);

        assertEquals(
                Severity.ERROR,
                options.severityOf(Category.WRONG_TYPE),
                "the built options copied the entries they had");
        assertEquals(Severity.WARNING, builder.build().severityOf(Category.WRONG_TYPE), "the builder kept the change");
    }

    @Test
    void buildsTheDefaultOptionsWhenNothingIsReplaced() {
        final ValidationOptions options = ValidationOptions.builder().build();

        assertSame(ValidationOptions.defaults(), options, "nothing to replace, the default options themselves");
        assertEquals(Severity.ERROR, options.severityOf(Category.WRONG_TYPE));
    }

    @Test
    void refusesANullArgument() {
        assertThrows(
                NullPointerException.class, () -> ValidationOptions.defaults().severityOf(null));
        assertThrows(
                NullPointerException.class, () -> ValidationOptions.builder().severity(null, Severity.ERROR));
        assertThrows(
                NullPointerException.class, () -> ValidationOptions.builder().severity(Category.UNKNOWN_KEY, null));
    }

    private static List<Category> coreCategories() {
        return List.of(
                Category.MISSING_VALUE,
                Category.UNKNOWN_KEY,
                Category.WRONG_TYPE,
                Category.OUT_OF_RANGE,
                Category.NOT_MULTIPLE_OF,
                Category.INVALID_FORMAT,
                Category.PATTERN_MISMATCH,
                Category.INVALID_LENGTH,
                Category.INVALID_SIZE,
                Category.DUPLICATE,
                Category.NOT_IN_ENUM,
                Category.DECIMAL_FOR_INTEGER,
                Category.CYCLIC_VALUE);
    }
}
