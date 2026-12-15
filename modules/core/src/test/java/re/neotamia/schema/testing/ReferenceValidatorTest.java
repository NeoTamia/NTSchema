package re.neotamia.schema.testing;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * The reference validator of SC-002, on the cases that the comparison of the verdicts relies on.
 *
 * <p>Everything runs offline: the meta-schemas and the dialect documents are the copies of the test
 * resources, and an URI that is not one of them is refused instead of being fetched.
 */
class ReferenceValidatorTest {

    private static final String DRAFT_07 = "http://json-schema.org/draft-07/schema#";
    private static final String DRAFT_2020_12 = "https://json-schema.org/draft/2020-12/schema";

    private final ReferenceValidator validator = new NetworkntReferenceValidator();

    @Test
    void acceptsAValidDraft07Schema() {
        final String schema = "{\"$schema\": \"" + DRAFT_07 + "\", \"type\": \"string\"}";

        assertTrue(validator.validateSchema(schema).isEmpty(), "the draft-07 meta-schema accepts it");
    }

    @Test
    void refusesAnInvalidDraft07Schema() {
        final String schema = "{\"$schema\": \"" + DRAFT_07 + "\", \"type\": 12}";

        assertFalse(validator.validateSchema(schema).isEmpty(), "`type` must be a string or an array");
    }

    @Test
    void acceptsAValid202012Schema() {
        final String schema = "{\"$schema\": \"" + DRAFT_2020_12 + "\", \"type\": \"string\"}";

        assertTrue(validator.validateSchema(schema).isEmpty(), "the 2020-12 meta-schema accepts it");
    }

    @Test
    void refusesAnInvalid202012Schema() {
        final String schema = "{\"$schema\": \"" + DRAFT_2020_12 + "\", \"type\": 12}";

        assertFalse(validator.validateSchema(schema).isEmpty(), "`type` must be a string or an array");
    }

    @Test
    void assertsTheDateFormatInBothDialects() {
        final String draft07 = "{\"$schema\": \"" + DRAFT_07 + "\", \"format\": \"date\"}";
        final String draft202012 = "{\"$schema\": \"" + DRAFT_2020_12 + "\", \"format\": \"date\"}";
        final String bad = "\"2026-13-01\"";
        final String good = "\"2026-01-01\"";

        assertFalse(validator.validate(draft07, bad).isEmpty(), "month 13 is not a date in draft-07");
        assertFalse(validator.validate(draft202012, bad).isEmpty(), "month 13 is not a date in 2020-12");
        assertTrue(validator.validate(draft07, good).isEmpty(), "a valid date in draft-07");
        assertTrue(validator.validate(draft202012, good).isEmpty(), "a valid date in 2020-12");
    }

    @Test
    void refusesAnUriThatIsNotInTheResources() {
        final String schema = "{\"$schema\": \"" + DRAFT_07 + "\", \"$ref\": \"http://example.com/x.json\"}";

        final RuntimeException failure =
                assertThrows(RuntimeException.class, () -> validator.validateSchema(schema), "no network access");
        assertTrue(failure.getMessage().contains("example.com"), "the message names the refused URI");
    }

    @Test
    void refusesAnUriOnlyInASchemaPosition() {
        assertThrows(
                RuntimeException.class,
                () -> validator.validateSchema("{\"$schema\": \"" + DRAFT_07
                        + "\", \"properties\": {\"a\": {\"$ref\": \"http://example.com/x.json\"}}}"),
                "a reference held by a sub-schema is refused too");

        assertDoesNotThrow(
                () -> validator.validateSchema("{\"$schema\": \"" + DRAFT_07
                        + "\", \"default\": {\"$ref\": \"http://example.com/x.json\"},"
                        + " \"examples\": [{\"$ref\": \"http://example.com/y.json\"}],"
                        + " \"const\": {\"$ref\": \"http://example.com/z.json\"},"
                        + " \"enum\": [{\"$ref\": \"http://example.com/w.json\"}],"
                        + " \"x-vendor\": {\"$ref\": \"http://example.com/v.json\"}}"),
                "a `$ref` inside data is data, not a reference of the schema");

        assertDoesNotThrow(
                () -> validator.validateSchema("{\"$schema\": \"" + DRAFT_07
                        + "\", \"definitions\": {\"x\": {\"type\": \"string\"}},"
                        + " \"items\": {\"$ref\": \"#/definitions/x\"}}"),
                "a fragment reference stays local and is accepted");
    }

    @Test
    void refusesAnUriInADependencySchema() {
        final IllegalArgumentException failure = assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateSchema("{\"$schema\": \"" + DRAFT_07
                        + "\", \"dependencies\": {\"a\": {\"$ref\": \"http://example.com/x.json\"}}}"),
                "each value of `dependencies` is a schema position of its own");
        assertTrue(
                failure.getMessage().contains("is not in the test resources"),
                "the message names the refused URI as a resource that is absent");

        assertDoesNotThrow(
                () -> validator.validateSchema("{\"$schema\": \"" + DRAFT_07
                        + "\", \"dependencies\": {\"a\": [\"b\"], \"c\": {\"type\": \"string\"}}}"),
                "an array of property names is not a schema and is skipped");
    }

    @Test
    void keepsTheMetaSchemasUsableWithoutNetworkAccess() {
        assertDoesNotThrow(() -> validator.validateSchema("{\"$schema\": \"" + DRAFT_2020_12 + "\"}"));
    }
}
