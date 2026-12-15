package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The validator against the containers and the references: lists, sets, tuples, dictionaries and the shapes a
 * document names (FR-020, FR-028; edge cases of the spec; research.md R11).
 */
class ValidatorContainersTest {

    @Test
    void reportsAnItemOfAListWithItsFullPath() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property(
                        "servers",
                        Schemas.list(Schemas.object()
                                .property("host", Schemas.string())
                                .property("port", Schemas.integer())))
                .build());
        final Map<String, Object> data = mapOf(
                "servers",
                List.of(
                        mapOf("host", "a", "port", 25565),
                        mapOf("host", "b", "port", 25566),
                        mapOf("host", "c", "port", "abc")));

        final ValidationReport report = validate(document, data);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals("$.servers[2].port", anomaly.path().toString());
        assertEquals("$['servers'][2]['port']", anomaly.path().toNormalizedPath());
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("integer", anomaly.expected());
        assertEquals("\"abc\"", anomaly.found());
        assertFalse(report.isSuccess());
    }

    @Test
    void reportsExactlyOneAnomalyOfEachCoreCategory() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Loop", Schemas.list(Schemas.ref("Loop")))
                .root(Schemas.object()
                        .property(
                                "servers",
                                Schemas.list(Schemas.object()
                                        .property("host", Schemas.string().minLength(1))
                                        .property("port", Schemas.integer().range(1, 65535))
                                        .property(
                                                "tls",
                                                Schemas.object()
                                                        .property("minVersion", Schemas.enumOf("TLSv1.2", "TLSv1.3")))))
                        .property(
                                "settings",
                                Schemas.object()
                                        .property("ratio", Schemas.number().multipleOf(0.5))
                                        .property("when", Schemas.string().format(StringFormat.DATE))
                                        .property("code", Schemas.string().pattern("^[a-z]+$")))
                        .property("limits", Schemas.map(Schemas.integer()).maxEntries(1))
                        .property("tags", Schemas.set(Schemas.any()))
                        .property("retries", Schemas.integer())
                        .property("loop", Schemas.ref("Loop")))
                .build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        final Map<String, Object> data = new LinkedHashMap<>();
        data.put(
                "servers",
                List.of(
                        mapOf("port", null, "prot", 1),
                        mapOf("host", "a", "port", "abc"),
                        mapOf("host", "a", "port", 70000, "tls", mapOf("minVersion", "TLSv1.0")),
                        mapOf("host", "", "port", 1)));
        data.put("settings", mapOf("ratio", 1.3, "when", "2026-13-01", "code", "AB"));
        data.put("limits", mapOf("a", 1, "b", 2));
        data.put("tags", List.of(1, 1.0));
        data.put("retries", 2.0);
        data.put("loop", cyclic);

        final ValidationReport report = validate(document, data);

        assertEquals(
                List.of(
                        "$.servers[0].port missing-value",
                        "$.servers[0].prot unknown-key",
                        "$.servers[1].port wrong-type",
                        "$.servers[2].port out-of-range",
                        "$.servers[2].tls.minVersion not-in-enum",
                        "$.servers[3].host invalid-length",
                        "$.settings.ratio not-multiple-of",
                        "$.settings.when invalid-format",
                        "$.settings.code pattern-mismatch",
                        "$.limits invalid-size",
                        "$.tags[1] duplicate",
                        "$.retries decimal-for-integer",
                        "$.loop[0] cyclic-value"),
                positions(report),
                "one anomaly of each of the thirteen core categories, at various depths, in the order of the data");
        assertEquals(12, report.errors().size());
        assertEquals(1, report.warnings().size(), "decimal-for-integer is the only warning");
    }

    @Test
    void reportsTheSizeOfAList() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.list(Schemas.integer()).minItems(2).maxItems(3).build());

        final ValidationReport empty = validate(document, List.of());
        assertEquals(1, empty.anomalies().size());
        assertEquals(Category.INVALID_SIZE, empty.anomalies().get(0).category());
        assertEquals("size >= 2", empty.anomalies().get(0).expected());
        assertEquals("list (0 items)", empty.anomalies().get(0).found());

        final ValidationReport tooBig = validate(document, List.of(1, 2, 3, 4));
        assertEquals("size <= 3", tooBig.anomalies().get(0).expected());
        assertEquals("list (4 items)", tooBig.anomalies().get(0).found());
        assertTrue(validate(document, List.of(1, 2)).isSuccess());
    }

    @Test
    void rendersTheSizeOfADictionaryAndOfASetAsTheContractStates() {
        final ValidationReport dictionary = validate(
                SchemaDocument.of(Schemas.map(Schemas.integer()).maxEntries(1).build()), mapOf("a", 1, "b", 2));

        assertEquals("size <= 1", dictionary.anomalies().get(0).expected());
        assertEquals("object (2 entries)", dictionary.anomalies().get(0).found());

        final ValidationReport set = validate(
                SchemaDocument.of(Schemas.set(Schemas.integer()).maxItems(1).build()), List.of(1, 2));

        assertEquals("size <= 1", set.anomalies().get(0).expected());
        assertEquals("list (2 items)", set.anomalies().get(0).found(), "a set is a list in the report");
    }

    @Test
    void validatesTheItemsOfAListAfterItsSize() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.list(Schemas.integer()).maxItems(1).build());

        final ValidationReport report = validate(document, List.of("a", "b"));

        assertEquals(List.of("$ invalid-size", "$[0] wrong-type", "$[1] wrong-type"), positions(report));
    }

    @Test
    void checksATupleOfTheWrongSize() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.tuple(Schemas.string().build(), Schemas.integer().build())
                        .build());

        final ValidationReport report = validate(document, List.of("a", 1, 2));

        assertEquals(1, report.anomalies().size(), "the size is the only anomaly");
        assertEquals(Category.INVALID_SIZE, report.anomalies().get(0).category());
        assertEquals("size == 2", report.anomalies().get(0).expected());
        assertEquals("list (3 items)", report.anomalies().get(0).found());
        assertTrue(validate(document, List.of("a", 1)).isSuccess());
        assertEquals(
                Category.WRONG_TYPE,
                validate(document, List.of("a", "b")).anomalies().get(0).category(),
                "the items are still checked");
        assertEquals(
                Path.of(1),
                validate(document, List.of("a", "b")).anomalies().get(0).path());

        final ValidationReport notAList = validate(document, "a");
        assertEquals(1, notAList.anomalies().size());
        assertEquals(Category.WRONG_TYPE, notAList.anomalies().get(0).category());
        assertEquals("list of 2 items", notAList.anomalies().get(0).expected());
        assertEquals("\"a\"", notAList.anomalies().get(0).found());
    }

    @Test
    void reportsADuplicateOnTheSecondItemWithJsonEquality() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.set(Schemas.integer()).build());

        final ValidationReport report = validate(document, List.of(1, 2, 1.0, 2));

        assertEquals(
                List.of("$[2] duplicate", "$[3] duplicate", "$[2] decimal-for-integer"),
                positions(report),
                "the duplicates come before the items, and 1.0 still warns");
        assertEquals("unique items", report.anomalies().get(0).expected());
        assertEquals("1.0", report.anomalies().get(0).found(), "reported on the second item");
        assertTrue(validate(document, List.of(1, 2)).isSuccess());
        assertTrue(
                validate(SchemaDocument.of(Schemas.list(Schemas.integer()).build()), List.of(1, 1))
                        .isSuccess(),
                "a list is not a set");
    }

    @Test
    void ignoresTheValuesOutsideTheModelWhenLookingForADuplicate() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.set(Schemas.number()).build());

        final ValidationReport report = validate(document, List.of(Double.NaN, Double.NaN));

        assertEquals(List.of("$[0] wrong-type", "$[1] wrong-type"), positions(report));
    }

    @Test
    void comparesTheContainersOfASetAndIgnoresTheValuesOutsideTheModel() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> data = new ArrayList<>();
        data.add(mapOf("a", 1));
        data.add(List.of(1, 2));
        data.add(mapOf("a", 1));
        data.add(List.of(1, 2));
        data.add(LocalDate.of(2026, 1, 1));
        data.add(null);
        data.add(1);
        data.add(null);

        final ValidationReport report = validate(document, data);

        assertEquals(
                List.of("$[2] duplicate", "$[3] duplicate", "$[7] duplicate"),
                positions(report),
                "an object and a list are compared by their content, a null with a null, and a value "
                        + "outside the model is never a duplicate");
        assertEquals("object (1 entries)", report.anomalies().get(0).found());
        assertEquals("list (2 items)", report.anomalies().get(1).found());
        assertEquals("null", report.anomalies().get(2).found());
        assertEquals("unique items", report.anomalies().get(0).expected());
    }

    @Test
    void saysOneItemForATupleOfOneShape() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.tuple(Schemas.string().build()).build());

        final ValidationReport report = validate(document, "a");

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().get(0).category());
        assertEquals("list of 1 item", report.anomalies().get(0).expected());
        assertEquals("\"a\"", report.anomalies().get(0).found());
    }

    @Test
    void validatesADictionary() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.map(Schemas.integer()).minEntries(1).maxEntries(2).build());

        final ValidationReport report = validate(document, mapOf("a", 1, "b", "abc", "c", 3));

        assertEquals(List.of("$ invalid-size", "$.b wrong-type"), positions(report));
        assertEquals("size <= 2", report.anomalies().get(0).expected());
        assertTrue(validate(document, mapOf("a", 1)).isSuccess());
        assertEquals(
                Category.WRONG_TYPE,
                validate(document, List.of()).anomalies().get(0).category(),
                "a dictionary is not a list");
    }

    @Test
    void reportsANonTextKeyAtThePathOfTheDictionary() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.map(Schemas.integer()).build());
        final Map<Object, Object> data = new LinkedHashMap<>();
        data.put("a", 1);
        data.put(2, 2);

        final ValidationReport report = validate(document, data);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Path.root(), anomaly.path(), "the dictionary holds no segment for it");
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("text key", anomaly.expected());
        assertEquals("2", anomaly.found());
    }

    @Test
    void reportsANonTextKeyAtThePathOfAnObject() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("a", Schemas.integer()).build());
        final Map<Object, Object> data = new LinkedHashMap<>();
        data.put("a", 1);
        data.put(2, 2);

        final ValidationReport report = validate(document, data);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().get(0);
        assertEquals(Path.root(), anomaly.path(), "the object holds no segment for it");
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("text key", anomaly.expected());
        assertEquals("2", anomaly.found());
    }

    @Test
    void validatesEachItemAgainstTheDefinitionOfAReference() {
        final SchemaDocument document = SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1))
                                .property("port", Schemas.integer().range(1, 65535)))
                .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server"))))
                .build();
        final Map<String, Object> data =
                mapOf("servers", List.of(mapOf("host", "", "port", 70000), mapOf("host", "b", "port", 25565)));

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$.servers[0].host invalid-length", "$.servers[0].port out-of-range"), positions(report));
    }

    @Test
    void refusesNullAtANonNullableReferenceToANullableDefinition() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Anything", Schemas.string().nullable(true))
                .root(Schemas.object().property("a", Schemas.ref("Anything")))
                .build();

        final ValidationReport report = validate(document, mapOf("a", null));

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.of("a"), report.anomalies().get(0).path());
        assertEquals(Category.MISSING_VALUE, report.anomalies().get(0).category());
        assertEquals("text", report.anomalies().get(0).expected());
        assertTrue(validate(document, mapOf("a", "x")).isSuccess());
    }

    @Test
    void refusesNullAtANonNullableReferenceToAFreeShape() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Anything", Schemas.any())
                .root(Schemas.object().property("a", Schemas.ref("Anything")))
                .build();

        final ValidationReport report = validate(document, mapOf("a", null));

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.MISSING_VALUE, report.anomalies().get(0).category());
        assertEquals("any value", report.anomalies().get(0).expected());
        assertTrue(validate(document, mapOf("a", List.of(1))).isSuccess(), "the free shape accepts anything else");
    }

    @Test
    void acceptsNullAtANullableReference() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Port", Schemas.integer())
                .root(Schemas.object().property("port", Schemas.ref("Port").nullable(true)))
                .build();

        assertTrue(validate(document, mapOf("port", null)).isSuccess());
        assertEquals(
                Category.WRONG_TYPE,
                validate(document, mapOf("port", "abc")).anomalies().get(0).category(),
                "the definition still checks the other values");
    }

    @Test
    void validatesARootThatIsAReference() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Port", Schemas.integer().range(1, 65535))
                .root(Schemas.ref("Port"))
                .build();

        final ValidationReport report = validate(document, 70000);

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.root(), report.anomalies().get(0).path());
        assertEquals(Category.OUT_OF_RANGE, report.anomalies().get(0).category());
    }

    @Test
    void validatesARecursiveModel() {
        final SchemaDocument document = SchemaDocument.builder()
                .define(
                        "Node",
                        Schemas.object()
                                .property("value", Schemas.integer())
                                .property("children", Schemas.list(Schemas.ref("Node"))))
                .root(Schemas.ref("Node"))
                .build();
        final Map<String, Object> data = mapOf(
                "value",
                1,
                "children",
                List.of(mapOf("value", "abc", "children", List.of(mapOf("value", 3, "children", List.of())))));

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$.children[0].value wrong-type"), positions(report));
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
