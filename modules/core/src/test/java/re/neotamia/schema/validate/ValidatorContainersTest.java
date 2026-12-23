package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The validator against the containers and the references: lists, sets, tuples, dictionaries and the shapes a document names (FR-020, FR-028; edge cases of the
 * spec; research.md R11).
 */
class ValidatorContainersTest {

    @Test
    void reportsAnItemOfAListWithItsFullPath() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("servers", Schemas.list(Schemas.object().property("host", Schemas.string()).property("port", Schemas.integer()))).build());
        final Map<String, Object> data = mapOf("servers",
                List.of(mapOf("host", "a", "port", 25565), mapOf("host", "b", "port", 25566), mapOf("host", "c", "port", "abc")));

        final ValidationReport report = validate(document, data);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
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
        final SchemaDocument document = SchemaDocument.builder().define("Loop", Schemas.list(Schemas.ref("Loop")))
                .root(Schemas.object().property("servers",
                        Schemas.list(Schemas.object().property("host", Schemas.string().minLength(1)).property("port", Schemas.integer().range(1, 65535))
                                .property("tls", Schemas.object().property("minVersion", Schemas.enumOf("TLSv1.2", "TLSv1.3")))))
                        .property("settings",
                                Schemas.object().property("ratio", Schemas.number().multipleOf(0.5))
                                        .property("when", Schemas.string().format(StringFormat.DATE)).property("code", Schemas.string().pattern("^[a-z]+$")))
                        .property("limits", Schemas.map(Schemas.integer()).maxEntries(1)).property("tags", Schemas.set(Schemas.any()))
                        .property("retries", Schemas.integer()).property("loop", Schemas.ref("Loop")))
                .build();
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        final Map<String, Object> data = new LinkedHashMap<>();
        data.put("servers", List.of(mapOf("port", null, "prot", 1), mapOf("host", "a", "port", "abc"),
                mapOf("host", "a", "port", 70000, "tls", mapOf("minVersion", "TLSv1.0")), mapOf("host", "", "port", 1)));
        data.put("settings", mapOf("ratio", 1.3, "when", "2026-13-01", "code", "AB"));
        data.put("limits", mapOf("a", 1, "b", 2));
        data.put("tags", List.of(1, 1.0));
        data.put("retries", 2.0);
        data.put("loop", cyclic);

        final ValidationReport report = validate(document, data);

        assertEquals(
                List.of("$.servers[0].port missing-value", "$.servers[0].prot unknown-key", "$.servers[1].port wrong-type", "$.servers[2].port out-of-range",
                        "$.servers[2].tls.minVersion not-in-enum", "$.servers[3].host invalid-length", "$.settings.ratio not-multiple-of",
                        "$.settings.when invalid-format", "$.settings.code pattern-mismatch", "$.limits invalid-size", "$.tags[1] duplicate",
                        "$.retries decimal-for-integer", "$.loop[0] cyclic-value"),
                positions(report), "one anomaly of each of the thirteen core categories, at various depths, in the order of the data");
        assertEquals(12, report.errors().size());
        assertEquals(1, report.warnings().size(), "decimal-for-integer is the only warning");
    }

    @Test
    void reportsTheSizeOfAList() {
        final SchemaDocument document = SchemaDocument.of(Schemas.list(Schemas.integer()).minItems(2).maxItems(3).build());

        final ValidationReport empty = validate(document, List.of());
        assertEquals(1, empty.anomalies().size());
        assertEquals(Category.INVALID_SIZE, empty.anomalies().getFirst().category());
        assertEquals("size >= 2", empty.anomalies().getFirst().expected());
        assertEquals("list (0 items)", empty.anomalies().getFirst().found());

        final ValidationReport tooBig = validate(document, List.of(1, 2, 3, 4));
        assertEquals("size <= 3", tooBig.anomalies().getFirst().expected());
        assertEquals("list (4 items)", tooBig.anomalies().getFirst().found());
        assertTrue(validate(document, List.of(1, 2)).isSuccess());
    }

    @Test
    void rendersTheSizeOfADictionaryAndOfASetAsTheContractStates() {
        final ValidationReport dictionary = validate(SchemaDocument.of(Schemas.map(Schemas.integer()).maxEntries(1).build()), mapOf("a", 1, "b", 2));

        assertEquals("size <= 1", dictionary.anomalies().getFirst().expected());
        assertEquals("object (2 entries)", dictionary.anomalies().getFirst().found());

        final ValidationReport set = validate(SchemaDocument.of(Schemas.set(Schemas.integer()).maxItems(1).build()), List.of(1, 2));

        assertEquals("size <= 1", set.anomalies().getFirst().expected());
        assertEquals("list (2 items)", set.anomalies().getFirst().found(), "a set is a list in the report");
    }

    @Test
    void validatesTheItemsOfAListAfterItsSize() {
        final SchemaDocument document = SchemaDocument.of(Schemas.list(Schemas.integer()).maxItems(1).build());

        final ValidationReport report = validate(document, List.of("a", "b"));

        assertEquals(List.of("$ invalid-size", "$[0] wrong-type", "$[1] wrong-type"), positions(report));
    }

    @Test
    void checksATupleOfTheWrongSize() {
        final SchemaDocument document = SchemaDocument.of(Schemas.tuple(Schemas.string().build(), Schemas.integer().build()).build());

        final ValidationReport report = validate(document, List.of("a", 1, 2));

        assertEquals(1, report.anomalies().size(), "the size is the only anomaly");
        assertEquals(Category.INVALID_SIZE, report.anomalies().getFirst().category());
        assertEquals("size == 2", report.anomalies().getFirst().expected());
        assertEquals("list (3 items)", report.anomalies().getFirst().found());
        assertTrue(validate(document, List.of("a", 1)).isSuccess());
        assertEquals(Category.WRONG_TYPE, validate(document, List.of("a", "b")).anomalies().getFirst().category(), "the items are still checked");
        assertEquals(Path.of(1), validate(document, List.of("a", "b")).anomalies().getFirst().path());

        final ValidationReport notAList = validate(document, "a");
        assertEquals(1, notAList.anomalies().size());
        assertEquals(Category.WRONG_TYPE, notAList.anomalies().getFirst().category());
        assertEquals("list of 2 items", notAList.anomalies().getFirst().expected());
        assertEquals("\"a\"", notAList.anomalies().getFirst().found());
    }

    @Test
    void reportsADuplicateOnTheSecondItemWithJsonEquality() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.integer()).build());

        final ValidationReport report = validate(document, List.of(1, 2, 1.0, 2));

        assertEquals(List.of("$[2] duplicate", "$[3] duplicate", "$[2] decimal-for-integer"), positions(report),
                "the duplicates come before the items, and 1.0 still warns");
        assertEquals("unique items", report.anomalies().getFirst().expected());
        assertEquals("1.0", report.anomalies().getFirst().found(), "reported on the second item");
        assertTrue(validate(document, List.of(1, 2)).isSuccess());
        assertTrue(validate(SchemaDocument.of(Schemas.list(Schemas.integer()).build()), List.of(1, 1)).isSuccess(), "a list is not a set");
    }

    @Test
    void ignoresTheValuesOutsideTheModelWhenLookingForADuplicate() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.number()).build());

        final ValidationReport report = validate(document, List.of(Double.NaN, Double.NaN));

        assertEquals(List.of("$[0] wrong-type", "$[1] wrong-type"), positions(report));
    }

    @Test
    void comparesTheContainersOfASetAndIgnoresTheValuesOutsideTheModel() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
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

        assertEquals(List.of("$[2] duplicate", "$[3] duplicate", "$[7] duplicate", "$[4] wrong-type"), positions(report),
                "an object and a list are compared by their content, a null with a null, and a value outside the model is never a duplicate, but a "
                        + "wrong-type of its own");
        assertEquals("object (1 entry)", report.anomalies().getFirst().found());
        assertEquals("list (2 items)", report.anomalies().get(1).found());
        assertEquals("null", report.anomalies().get(2).found());
        assertEquals("unique items", report.anomalies().getFirst().expected());
    }

    @Test
    void findsTwoObjectsOfASetEqualWhateverTheIdentityOfTheirKeys() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final Map<String, Object> first = new IdentityHashMap<>();
        first.put(new String("a"), 1);
        final Map<String, Object> second = new IdentityHashMap<>();
        second.put(new String("a"), 1);

        assertEquals(List.of("$[1] duplicate"), positions(validate(document, List.of(first, second))),
                "an identity map looks its keys up by identity, the JSON equality by their text");
    }

    @Test
    void reportsTheNonTextKeysOfTheItemsOfASetInsteadOfComparingThem() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final Map<Object, Object> nullKey = new HashMap<>();
        nullKey.put(null, 1);
        final Map<Object, Object> integerKey = new HashMap<>();
        integerKey.put(1, 1);

        final ValidationReport nullReport = validate(document, List.of(nullKey, Map.of("a", 1)));
        assertEquals(List.of("$[0] wrong-type"), positions(nullReport), "a null key is no NullPointerException of the immutable map");
        assertEquals("text key", nullReport.anomalies().getFirst().expected());
        assertEquals("null", nullReport.anomalies().getFirst().found());

        final ValidationReport integerReport = validate(document, List.of(integerKey, new TreeMap<>(Map.of("a", 1))));
        assertEquals(List.of("$[0] wrong-type"), positions(integerReport), "an integer key is no ClassCastException of the sorted map");
        assertEquals("1", integerReport.anomalies().getFirst().found());

        assertEquals(List.of("$[0] wrong-type", "$[1] wrong-type"), positions(validate(document, List.of(integerKey, new HashMap<>(integerKey)))),
                "two maps outside the model are never duplicates");
        assertEquals(List.of("$[0] wrong-type", "$[1] wrong-type"), positions(validate(document, List.of(integerKey, integerKey))),
                "nor is the same map outside the model twice");
        final List<Object> holder = List.of(integerKey);
        assertEquals(List.of("$[1] duplicate", "$[0][0] wrong-type", "$[1][0] wrong-type"), positions(validate(document, List.of(holder, holder))),
                "a list is equal to itself whatever it holds: only a map with a key that is not a text is never a duplicate");
    }

    /**
     * Tagged {@code performance}: it bounds a time, so it runs in {@code performanceTest}, outside JaCoCo, and {@code check} runs that task.
     */
    @Test
    @Tag("performance")
    void findsTheDuplicatesOfTwoHundredThousandItemsWithoutComparingEveryPair() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> data = new ArrayList<>(200_004);
        for (int index = 0; index < 50_000; index++) {
            data.add(index);
            data.add("item " + index);
            data.add(mapOf("id", index));
            data.add(List.of(index));
        }

        assertTrue(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, data)).isSuccess(),
                "200,000 distinct items, far below the time of a comparison of every pair");

        data.add(7L);
        data.add("item 7");
        data.add(mapOf("id", 7.0));
        data.add(List.of(new BigDecimal("7.00")));
        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, data));

        assertEquals(List.of("$[200000] duplicate", "$[200001] duplicate", "$[200002] duplicate", "$[200003] duplicate"), positions(report));
    }

    @Test
    @Tag("performance")
    void hashesTheWholeOfEachItemOfASet() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> prefix = new ArrayList<>();
        for (int index = 0; index < 299; index++) {
            prefix.add(List.of(index));
        }
        final List<Object> wide = new ArrayList<>();
        final List<Object> deep = new ArrayList<>();
        final List<Object> longs = new ArrayList<>();
        for (int index = 0; index < 8_000; index++) {
            final List<Object> item = new ArrayList<>(prefix);
            item.add(List.of(index));
            wide.add(item);
            deep.add(mapOf("a", mapOf("a", mapOf("a", mapOf("a", index)))));
            longs.add(BigInteger.TEN.pow(30).add(BigInteger.valueOf(index)));
        }
        wide.add(new ArrayList<>((List<?>) wide.get(7)));
        deep.add(mapOf("a", mapOf("a", mapOf("a", mapOf("a", 7.0)))));
        longs.add(new BigDecimal(BigInteger.TEN.pow(30).add(BigInteger.valueOf(7))).setScale(2));

        assertEquals(List.of("$[8000] duplicate"), positions(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, wide))),
                "300 lists of one item, which differ in the last one");
        assertEquals(List.of("$[8000] duplicate"), positions(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, deep))),
                "objects nested over four levels, which differ in the leaf");
        assertEquals(List.of("$[8000] duplicate"), positions(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, longs))),
                "numbers of thirty-one digits, which differ in the last ones");
    }

    @Test
    @Tag("performance")
    void hashesTheTextsOfASetWithASecretKey() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.string()).build());
        final List<Object> texts = new ArrayList<>(1 << 17);
        for (int bits = 0; bits < 1 << 17; bits++) {
            final StringBuilder text = new StringBuilder();
            for (int block = 0; block < 17; block++) {
                text.append((bits >> block & 1) == 0 ? "Aa" : "BB");
            }
            texts.add(text.toString());
        }
        assertEquals(1, texts.stream().map(Object::hashCode).distinct().count(), "131,072 texts of one String.hashCode");
        texts.add(texts.get(7));

        assertEquals(List.of("$[131072] duplicate"), positions(assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, texts))));
    }

    @Test
    void findsTheDuplicatesOfTheValuesThatShareAHash() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> wide = new ArrayList<>();
        final List<Object> other = new ArrayList<>();
        for (int index = 0; index < 300; index++) {
            wide.add(index);
            other.add(index == 299 ? 300 : index);
        }
        final List<Object> data = new ArrayList<>();
        data.add(new BigDecimal("10E+2147483648"));
        data.add(new BigDecimal("1E+2147483648"));
        data.add(new BigDecimal("100E+2147483647"));
        data.add(new BigInteger("1234567890123456789012345"));
        data.add(new BigInteger("1234567890123456789012346"));
        data.add(new BigDecimal("1234567890123456789012345.0"));
        data.add(List.of(List.of(List.of(List.of(1)))));
        data.add(List.of(List.of(List.of(List.of(2)))));
        data.add(List.of(List.of(List.of(List.of(1.0)))));
        data.add(wide);
        data.add(other);
        data.add(new ArrayList<>(wide));

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$[2] duplicate", "$[5] duplicate", "$[8] duplicate", "$[11] duplicate"), positions(report),
                "a hash shared by different values only leads to a comparison");
    }

    @Test
    void saysOneItemForATupleOfOneShape() {
        final SchemaDocument document = SchemaDocument.of(Schemas.tuple(Schemas.string().build()).build());

        final ValidationReport report = validate(document, "a");

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.WRONG_TYPE, report.anomalies().getFirst().category());
        assertEquals("list of 1 item", report.anomalies().getFirst().expected());
        assertEquals("\"a\"", report.anomalies().getFirst().found());
    }

    @Test
    void validatesADictionary() {
        final SchemaDocument document = SchemaDocument.of(Schemas.map(Schemas.integer()).minEntries(1).maxEntries(2).build());

        final ValidationReport report = validate(document, mapOf("a", 1, "b", "abc", "c", 3));

        assertEquals(List.of("$ invalid-size", "$.b wrong-type"), positions(report));
        assertEquals("size <= 2", report.anomalies().getFirst().expected());
        assertTrue(validate(document, mapOf("a", 1)).isSuccess());
        assertEquals(Category.WRONG_TYPE, validate(document, List.of()).anomalies().getFirst().category(), "a dictionary is not a list");
    }

    @Test
    void reportsANonTextKeyAtThePathOfTheDictionary() {
        final SchemaDocument document = SchemaDocument.of(Schemas.map(Schemas.integer()).build());
        final Map<Object, Object> data = new LinkedHashMap<>();
        data.put("a", 1);
        data.put(2, 2);

        final ValidationReport report = validate(document, data);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Path.root(), anomaly.path(), "the dictionary holds no segment for it");
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("text key", anomaly.expected());
        assertEquals("2", anomaly.found());
    }

    @Test
    void reportsANonTextKeyAtThePathOfAnObject() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object().property("a", Schemas.integer()).build());
        final Map<Object, Object> data = new LinkedHashMap<>();
        data.put("a", 1);
        data.put(2, 2);

        final ValidationReport report = validate(document, data);

        assertEquals(1, report.anomalies().size());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Path.root(), anomaly.path(), "the object holds no segment for it");
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("text key", anomaly.expected());
        assertEquals("2", anomaly.found());
    }

    @Test
    void reportsTwoKeysOfTheSameTextInAFreeShape() {
        final SchemaDocument document = SchemaDocument.of(Schemas.any().build());
        final Map<String, Object> data = new IdentityHashMap<>();
        data.put(new String("a"), 1);
        data.put(new String("a"), 2);
        data.put(new String("a"), 3);
        data.put("b", 4);

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$ wrong-type"), positions(report), "once per text, whatever the times the map holds it");
        assertFalse(report.isSuccess());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("unique key", anomaly.expected());
        assertEquals("\"a\"", anomaly.found());
    }

    @Test
    void reportsTwoKeysOfTheSameTextAtThePathOfAnObject() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object().property("a", Schemas.integer()).property("b", Schemas.integer()).build());
        final Map<String, Object> data = new IdentityHashMap<>();
        data.put(new String("a"), "x");
        data.put(new String("a"), "y");
        data.put(new String("b"), 1);
        data.put(new String("b"), 2);

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$ wrong-type", "$ wrong-type", "$.a wrong-type"), positions(report).stream().sorted().toList(),
                "the first entry of a text is checked, the next ones give the anomaly in their place");
        assertEquals(List.of("\"a\"", "\"b\""),
                report.anomalies().stream().filter(anomaly -> "unique key".equals(anomaly.expected())).map(Anomaly::found).sorted().toList());
    }

    @Test
    void reportsTwoKeysOfTheSameTextAtThePathOfTheDictionary() {
        final SchemaDocument document = SchemaDocument.of(Schemas.map(Schemas.integer()).build());
        final Map<String, Object> data = new IdentityHashMap<>();
        data.put(new String("a"), "x");
        data.put(new String("a"), "y");

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$ wrong-type", "$.a wrong-type"), positions(report).stream().sorted().toList(),
                "the first entry of the text is checked, the next one gives the anomaly in its place");
        final Anomaly anomaly = report.anomalies().stream().filter(found -> found.path().equals(Path.root())).findFirst().orElseThrow();
        assertEquals("unique key", anomaly.expected());
        assertEquals("\"a\"", anomaly.found());
        assertTrue(validate(document, new IdentityHashMap<>(Map.of("a", 1, "b", 2))).isSuccess(), "an identity map of distinct texts is an object");
    }

    @Test
    void neverReportsAMapHoldingOneTextTwiceAsADuplicate() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final Map<String, Object> twice = new IdentityHashMap<>();
        twice.put(new String("a"), 1);
        twice.put(new String("a"), 1);

        assertEquals(List.of("$[0] wrong-type", "$[1] wrong-type"), positions(validate(document, List.of(twice, twice))),
                "a map that is no object is reported on its own, even as the same instance twice");
    }

    @Test
    @Tag("performance")
    void hashesTheMapsHoldingOneTextTwiceByTheirIdentity() {
        final SchemaDocument document = SchemaDocument.of(Schemas.set(Schemas.any()).build());
        final List<Object> data = new ArrayList<>(20_000);
        for (int index = 0; index < 20_000; index++) {
            final Map<String, Object> twice = new IdentityHashMap<>();
            twice.put(new String("a"), 1);
            twice.put(new String("a"), 1);
            data.add(List.of(twice));
        }

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> validate(document, data),
                "20,000 lists of distinct maps of the same content, none equal to another: they must not share a bucket");
        assertEquals(20_000, report.anomalies().size(), "one unique-key anomaly per map, no duplicate");
    }

    @Test
    void validatesEachItemAgainstTheDefinitionOfAReference() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Server", Schemas.object().property("host", Schemas.string().minLength(1)).property("port", Schemas.integer().range(1, 65535)))
                .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server")))).build();
        final Map<String, Object> data = mapOf("servers", List.of(mapOf("host", "", "port", 70000), mapOf("host", "b", "port", 25565)));

        final ValidationReport report = validate(document, data);

        assertEquals(List.of("$.servers[0].host invalid-length", "$.servers[0].port out-of-range"), positions(report));
    }

    @Test
    void refusesNullAtANonNullableReferenceToANullableDefinition() {
        final SchemaDocument document = SchemaDocument.builder().define("Anything", Schemas.string().nullable(true))
                .root(Schemas.object().property("a", Schemas.ref("Anything"))).build();

        final ValidationReport report = validate(document, mapOf("a", null));

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.of("a"), report.anomalies().getFirst().path());
        assertEquals(Category.MISSING_VALUE, report.anomalies().getFirst().category());
        assertEquals("text", report.anomalies().getFirst().expected());
        assertTrue(validate(document, mapOf("a", "x")).isSuccess());
    }

    @Test
    void refusesNullAtANonNullableReferenceToAFreeShape() {
        final SchemaDocument document = SchemaDocument.builder().define("Anything", Schemas.any()).root(Schemas.object().property("a", Schemas.ref("Anything")))
                .build();

        final ValidationReport report = validate(document, mapOf("a", null));

        assertEquals(1, report.anomalies().size());
        assertEquals(Category.MISSING_VALUE, report.anomalies().getFirst().category());
        assertEquals("any value", report.anomalies().getFirst().expected());
        assertTrue(validate(document, mapOf("a", List.of(1))).isSuccess(), "the free shape accepts anything else");
    }

    @Test
    void acceptsNullAtANullableReference() {
        final SchemaDocument document = SchemaDocument.builder().define("Port", Schemas.integer())
                .root(Schemas.object().property("port", Schemas.ref("Port").nullable(true))).build();

        assertTrue(validate(document, mapOf("port", null)).isSuccess());
        assertEquals(Category.WRONG_TYPE, validate(document, mapOf("port", "abc")).anomalies().getFirst().category(),
                "the definition still checks the other values");
    }

    @Test
    void validatesARootThatIsAReference() {
        final SchemaDocument document = SchemaDocument.builder().define("Port", Schemas.integer().range(1, 65535)).root(Schemas.ref("Port")).build();

        final ValidationReport report = validate(document, 70000);

        assertEquals(1, report.anomalies().size());
        assertEquals(Path.root(), report.anomalies().getFirst().path());
        assertEquals(Category.OUT_OF_RANGE, report.anomalies().getFirst().category());
    }

    @Test
    void validatesARecursiveModel() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Node", Schemas.object().property("value", Schemas.integer()).property("children", Schemas.list(Schemas.ref("Node"))))
                .root(Schemas.ref("Node")).build();
        final Map<String, Object> data = mapOf("value", 1, "children",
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
