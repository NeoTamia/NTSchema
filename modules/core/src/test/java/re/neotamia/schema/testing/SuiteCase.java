package re.neotamia.schema.testing;

import java.util.Objects;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.write.Dialect;

/**
 * A curated case of the official test suite: its file, its description, its dialect and the model that says the same thing, built by hand in Java (research.md
 * R21 of spec 002).
 *
 * @param file the path of the file under {@code test-suite/}, for example {@code draft2020-12/required.json}
 * @param description the description of the case in the file
 * @param dialect the dialect of the file, which the model is written in
 * @param model the model of the schema of the case
 */
public record SuiteCase(String file, String description, Dialect dialect, SchemaDocument model) {

    /**
     * A case, its dialect read from the folder of its file.
     *
     * @param file the path of the file under {@code test-suite/}, starting with {@code draft7/} or {@code draft2020-12/}
     * @param description the description of the case in the file
     * @param model the model of the schema of the case
     * @return the case
     */
    public static SuiteCase of(String file, String description, SchemaDocument model) {
        Objects.requireNonNull(model, "The model of a case must not be null.");
        if (file.startsWith("draft7/")) return new SuiteCase(file, description, Dialect.DRAFT_07, model);
        if (file.startsWith("draft2020-12/")) return new SuiteCase(file, description, Dialect.DRAFT_2020_12, model);
        throw new IllegalArgumentException("The file of a case is under draft7/ or draft2020-12/, found " + file);
    }

    /**
     * The case of the suite this one designates.
     *
     * @return the schema and the tests read from the copied file
     */
    public SuiteCatalog.Case read() {
        return SuiteCatalog.of(file).find(description);
    }

    @Override
    public String toString() {
        return file + " / " + description;
    }
}
