package re.neotamia.schema.testing;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * A file of the official test suite copied under {@code test-suite/}, read as data (research.md R21 of spec 002).
 *
 * <p>
 * A file is a list of cases, each a schema and its tests. The curated cases of {@code SuiteCaseTest} find theirs by its description and read the data and the
 * expected verdicts from the copied file, never retyped. Spec 002 builds no reader of JSON Schema: the model of each case is built by hand in Java, beside it.
 */
public final class SuiteCatalog {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final String file;
    private final List<Case> cases;

    private SuiteCatalog(String file, List<Case> cases) {
        this.file = file;
        this.cases = cases;
    }

    /**
     * Reads a copied file of the suite.
     *
     * @param file the path of the file under {@code test-suite/}, for example {@code draft2020-12/required.json}
     * @return the catalog of the file
     */
    public static SuiteCatalog of(String file) {
        final JsonNode root = MAPPER.readTree(JsonFixtures.readText("test-suite/" + file));
        final List<Case> cases = new ArrayList<>();
        for (JsonNode node : root.values()) {
            final List<Test> tests = new ArrayList<>();
            for (JsonNode test : node.get("tests").values()) {
                final String data = MAPPER.writeValueAsString(test.get("data"));
                tests.add(new Test(test.get("description").stringValue(), JsonFixtures.parse(data), data, test.get("valid").booleanValue()));
            }
            cases.add(new Case(node.get("description").stringValue(), MAPPER.writeValueAsString(node.get("schema")), List.copyOf(tests)));
        }
        return new SuiteCatalog(file, List.copyOf(cases));
    }

    /**
     * The descriptions of the cases of the file, in its order.
     *
     * @return the descriptions
     */
    public List<String> descriptions() {
        return cases.stream().map(Case::description).toList();
    }

    /**
     * The case of a description.
     *
     * @param description the description of the case, as the file gives it
     * @return the case
     * @throws AssertionError if the file has no such case, with the descriptions it has
     */
    public Case find(String description) {
        for (Case found : cases) {
            if (found.description().equals(description)) return found;
        }
        throw new AssertionError("No case \"" + description + "\" in test-suite/" + file + "; its cases are " + descriptions());
    }

    /**
     * A case of the suite: a schema and its tests.
     *
     * @param description the description of the case
     * @param schema the schema, as JSON text
     * @param tests the tests, in the order of the file
     */
    public record Case(String description, String schema, List<Test> tests) {
    }

    /**
     * A test of a case: a value and its expected verdict.
     *
     * @param description the description of the test
     * @param data the value, as a generic value
     * @param json the value, as JSON text
     * @param valid the verdict the suite expects
     */
    public record Test(String description, Object data, String json, boolean valid) {
    }
}
