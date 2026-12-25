package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * The categories of the report: the thirteen core constants with their code and their default severity, and the integrator categories (report-format contract
 * "Categories"; data-model.md {@code Category}).
 */
class CategoryTest {

    @Test
    void carriesTheThirteenCoreCategoriesOfTheContract() {
        assertCore(Category.MISSING_VALUE, "missing-value", Severity.ERROR);
        assertCore(Category.UNKNOWN_KEY, "unknown-key", Severity.ERROR);
        assertCore(Category.WRONG_TYPE, "wrong-type", Severity.ERROR);
        assertCore(Category.OUT_OF_RANGE, "out-of-range", Severity.ERROR);
        assertCore(Category.NOT_MULTIPLE_OF, "not-multiple-of", Severity.ERROR);
        assertCore(Category.INVALID_FORMAT, "invalid-format", Severity.ERROR);
        assertCore(Category.PATTERN_MISMATCH, "pattern-mismatch", Severity.ERROR);
        assertCore(Category.INVALID_LENGTH, "invalid-length", Severity.ERROR);
        assertCore(Category.INVALID_SIZE, "invalid-size", Severity.ERROR);
        assertCore(Category.DUPLICATE, "duplicate", Severity.ERROR);
        assertCore(Category.NOT_IN_ENUM, "not-in-enum", Severity.ERROR);
        assertCore(Category.DECIMAL_FOR_INTEGER, "decimal-for-integer", Severity.WARNING);
        assertCore(Category.CYCLIC_VALUE, "cyclic-value", Severity.ERROR);
        assertCore(Category.MISSING_KEY, "missing-key", Severity.ERROR);
        assertCore(Category.NO_ALTERNATIVE_MATCHES, "no-alternative-matches", Severity.ERROR);
        assertCore(Category.SEVERAL_ALTERNATIVES_MATCH, "several-alternatives-match", Severity.ERROR);
        assertCore(Category.FORBIDDEN_SHAPE, "forbidden-shape", Severity.ERROR);
    }

    @Test
    void acceptsAnIntegratorCategory() {
        final Category category = Category.of("ntconfig:precision-loss", Severity.WARNING);

        assertEquals("ntconfig:precision-loss", category.code());
        assertEquals(Severity.WARNING, category.defaultSeverity());
        assertEquals("ntconfig:precision-loss", category.toString());
    }

    @Test
    void refusesACodeOutsideTheSyntax() {
        assertThrows(IllegalArgumentException.class, () -> Category.of("precision-loss", Severity.WARNING), "an integrator code without its namespace");
        assertThrows(IllegalArgumentException.class, () -> Category.of("NT:x", Severity.ERROR), "an uppercase namespace");
        assertThrows(IllegalArgumentException.class, () -> Category.of("a:b:c", Severity.ERROR), "two colons");
        assertThrows(IllegalArgumentException.class, () -> Category.of("", Severity.ERROR), "an empty code");
        assertThrows(IllegalArgumentException.class, () -> Category.of("ntconfig:", Severity.ERROR), "an empty code after the namespace");
        assertThrows(IllegalArgumentException.class, () -> Category.of(":x", Severity.ERROR), "an empty namespace");
        assertThrows(IllegalArgumentException.class, () -> Category.of("Upper", Severity.ERROR), "an uppercase code");
        assertThrows(IllegalArgumentException.class, () -> Category.of("a b", Severity.ERROR), "a space in the code");
    }

    @Test
    void comparesByCode() {
        final Category declared = Category.of("ntconfig:precision-loss", Severity.ERROR);

        assertEquals(Category.of("ntconfig:precision-loss", Severity.WARNING), declared, "the same code, whatever the declared severity");
        assertEquals(declared.hashCode(), Category.of("ntconfig:precision-loss", Severity.WARNING).hashCode());
        assertNotEquals(Category.of("ntconfig:precision-loss", Severity.ERROR), Category.of("ntconfig:precision-loss-2", Severity.ERROR));
        assertNotEquals(Category.UNKNOWN_KEY, Category.MISSING_VALUE);
        assertNotEquals(declared, Category.UNKNOWN_KEY);
        assertNotEquals(Category.WRONG_TYPE, "wrong-type", "a category is never a text");
        assertNotEquals(Category.WRONG_TYPE, null, "nor a null");
    }

    @Test
    void rendersItsCode() {
        assertEquals("wrong-type", Category.WRONG_TYPE.toString());
        assertEquals("ntconfig:precision-loss", Category.of("ntconfig:precision-loss", Severity.ERROR).toString());
    }

    private static void assertCore(Category category, String code, Severity severity) {
        assertEquals(code, category.code(), "the code of the constant");
        assertEquals(severity, category.defaultSeverity(), "the default severity of " + code);
        assertEquals(code, category.toString(), "the rendering of " + code);
    }
}
