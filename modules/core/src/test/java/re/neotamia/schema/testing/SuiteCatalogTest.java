package re.neotamia.schema.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.write.Dialect;

/**
 * The reading of a copied file of the suite, and the cases that point into it.
 */
class SuiteCatalogTest {

    @Test
    void findsACaseByItsDescription() {
        final SuiteCatalog.Case found = SuiteCatalog.of("draft2020-12/required.json").find("required validation");

        assertEquals("required validation", found.description());
        assertTrue(found.schema().contains("\"required\":[\"foo\"]"), found.schema());
        final SuiteCatalog.Test first = found.tests().getFirst();
        assertEquals("present required property is valid", first.description());
        assertEquals(Map.of("foo", 1), first.data(), "the data as a generic value");
        assertEquals("{\"foo\":1}", first.json(), "and as JSON text");
        assertTrue(first.valid());
        assertFalse(found.tests().get(1).valid(), "the verdict of each test as the file gives it");
    }

    @Test
    void refusesAnUnknownDescriptionWithTheListOfTheFile() {
        final SuiteCatalog catalog = SuiteCatalog.of("draft7/minProperties.json");
        final AssertionError failure = assertThrows(AssertionError.class, () -> catalog.find("no such case"));

        assertEquals(List.of("minProperties validation", "minProperties validation with a decimal"), catalog.descriptions());
        assertTrue(failure.getMessage().contains("draft7/minProperties.json"), failure.getMessage());
        assertTrue(failure.getMessage().contains(catalog.descriptions().toString()), failure.getMessage());
    }

    @Test
    void readsTheDialectOfACaseFromItsFolder() {
        final SchemaDocument model = SchemaDocument.of(Schemas.any().build());

        assertEquals(Dialect.DRAFT_07, SuiteCase.of("draft7/required.json", "required validation", model).dialect());
        assertEquals(Dialect.DRAFT_2020_12, SuiteCase.of("draft2020-12/required.json", "required validation", model).dialect());
        assertThrows(IllegalArgumentException.class, () -> SuiteCase.of("draft4/required.json", "required validation", model));
        assertEquals("required validation", SuiteCase.of("draft7/required.json", "required validation", model).read().description());
        assertEquals("draft7/required.json / required validation", SuiteCase.of("draft7/required.json", "required validation", model).toString());
    }
}
