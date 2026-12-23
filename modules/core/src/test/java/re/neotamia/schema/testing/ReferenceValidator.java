package re.neotamia.schema.testing;

import java.util.List;

/**
 * A third-party JSON Schema validator, used as the reference of the verdicts (SC-002, research.md R2).
 *
 * <p>
 * It is a test tool: it is behind this interface so that the implementation can be swapped without touching the tests, and it is a test dependency of the core
 * only, never a runtime dependency.
 */
public interface ReferenceValidator {

    /**
     * Validates a JSON instance against a JSON schema.
     *
     * @param schemaJson the schema, as JSON text
     * @param instanceJson the instance to validate, as JSON text
     * @return the validation messages; an empty list means that the instance is valid
     */
    List<String> validate(String schemaJson, String instanceJson);

    /**
     * Validates a JSON schema against the meta-schema designated by its {@code $schema}.
     *
     * @param schemaJson the schema, as JSON text
     * @return the validation messages; an empty list means that the schema is valid
     */
    List<String> validateSchema(String schemaJson);
}
