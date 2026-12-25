package re.neotamia.schema.fixtures;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

/**
 * The lists of the cases are unmodifiable, as their Javadoc states: a test cannot add or drop a case that another one counts on.
 */
class FixturesTest {

    @Test
    void listsTheCasesInAnUnmodifiableMap() {
        final SchemaDocument document = SchemaDocument.of(Schemas.any().build());

        assertThrows(UnsupportedOperationException.class, () -> CoverageModels.all().put("extra", document));
        assertThrows(UnsupportedOperationException.class, () -> SampleModels.all().put("extra", document));
    }
}
