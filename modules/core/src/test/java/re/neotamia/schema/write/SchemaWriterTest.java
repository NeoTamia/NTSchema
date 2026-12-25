package re.neotamia.schema.write;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.FieldSource;
import re.neotamia.schema.ReadmeExampleTest;
import re.neotamia.schema.RefSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.internal.JsonText;
import re.neotamia.schema.testing.Golden;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The writing of a model in draft-07: every case against its golden file, the determinism of the text, the generic tree and the dialect.
 */
class SchemaWriterTest {

    /**
     * The cases that have a golden file, in the order of {@link SampleModels#all()}.
     */
    static final List<String> GOLDEN_CASES = List.of("example", "all-shapes", "metadata", "numbers", "escaping", "local-formats", "ref-neighbors");

    /**
     * One test per case, so that a mismatch names its case and never hides the cases after it.
     *
     * @param name the case, a key of {@link SampleModels#all()}
     */
    @ParameterizedTest(name = "{0}")
    @FieldSource("GOLDEN_CASES")
    void writesEachCaseAsItsGolden(String name) {
        final SchemaDocument document = SampleModels.all().get(name);
        Golden.assertMatches(SchemaWriter.draft07().toJson(document), name + ".draft-07.json");
    }

    @Test
    void writesTheSameTextTwice() {
        final SchemaDocument document = SampleModels.all().get("all-shapes");

        for (Dialect dialect : Dialect.values()) {
            final SchemaWriter writer = SchemaWriter.of(dialect);
            final String first = writer.toJson(document);

            assertEquals(first, writer.toJson(document), dialect + ": two writings of the same model");
            assertEquals(first, writer.toJson(SampleModels.allShapes()), dialect + ": two models built the same way give the same text");
        }
    }

    @Test
    void writesIntoAnAppendable() {
        final SchemaDocument document = SampleModels.all().get("metadata");
        final StringBuilder out = new StringBuilder();
        try {
            SchemaWriter.draft07().writeJson(document, out);
        } catch (IOException e) {
            throw new AssertionError("A StringBuilder does not fail on append.", e);
        }

        assertEquals(SchemaWriter.draft07().toJson(document), out.toString());
    }

    @ParameterizedTest(name = "{0}")
    @FieldSource("GOLDEN_CASES")
    void producesAGenericTreeThatWritesBackToTheSameText(String name) {
        final SchemaDocument document = SampleModels.all().get(name);
        for (Dialect dialect : Dialect.values()) {
            final SchemaWriter writer = SchemaWriter.of(dialect);
            final Map<String, Object> tree = writer.toTree(document);

            assertEquals(writer.toJson(document), JsonText.write(tree), dialect + ": the tree of " + name + " gives back the text");

            assertThrows(UnsupportedOperationException.class, () -> tree.put("x", 1), dialect + ": the tree of " + name + " is unmodifiable");
        }
    }

    @Test
    void keepsTheOrderOfTheContractInTheTree() {
        for (Dialect dialect : Dialect.values()) {
            final String definitions = dialect == Dialect.DRAFT_07 ? "definitions" : "$defs";
            final Map<String, Object> tree = SchemaWriter.of(dialect).toTree(SampleModels.all().get("all-shapes"));

            assertEquals(List.of("$schema", "type", "properties", "additionalProperties", definitions), new ArrayList<>(tree.keySet()),
                    dialect + ": the keywords of the root");

            final Map<?, ?> properties = assertInstanceOf(Map.class, tree.get("properties"));
            final Map<?, ?> count = assertInstanceOf(Map.class, properties.get("count"));
            assertEquals(List.of("type", "minimum", "exclusiveMinimum", "maximum", "exclusiveMaximum", "multipleOf"), new ArrayList<>(count.keySet()),
                    dialect + ": the keywords of an integer with bounds");

            final Map<?, ?> definition = assertInstanceOf(Map.class, assertInstanceOf(Map.class, tree.get(definitions)).get("Server"));
            assertEquals(List.of("type", "properties", "additionalProperties"), new ArrayList<>(definition.keySet()),
                    dialect + ": the keywords of a closed object");
        }
    }

    @Test
    void writesTheNumbersAsLongBigIntegerOrBigDecimal() {
        final Map<?, ?> properties = assertInstanceOf(Map.class, SchemaWriter.draft07().toTree(SampleModels.all().get("numbers")).get("properties"));

        final Map<?, ?> max = assertInstanceOf(Map.class, properties.get("max"));
        assertInstanceOf(Long.class, max.get("maximum"), "a bound that fits a long");
        assertEquals(Long.MAX_VALUE, max.get("maximum"));

        final Map<?, ?> beyond = assertInstanceOf(Map.class, properties.get("beyond"));
        assertInstanceOf(BigInteger.class, beyond.get("minimum"), "a bound beyond 64 bits");

        final Map<?, ?> port = assertInstanceOf(Map.class, properties.get("port"));
        assertEquals(25565L, port.get("default"), "a whole default value is a Long");

        final Map<?, ?> min = assertInstanceOf(Map.class, properties.get("min"));
        assertInstanceOf(BigDecimal.class, min.get("minimum"), "a decimal bound");
    }

    @Test
    void writesTheIdentifierRightAfterTheDialectAndOnlyWhenItIsPresent() {
        final Map<String, Object> withId = SchemaWriter.draft07().toTree(SampleModels.all().get("metadata"));
        assertEquals(List.of("$schema", "$id"), new ArrayList<>(withId.keySet()).subList(0, 2));

        final Map<String, Object> withoutId = SchemaWriter.draft07().toTree(SampleModels.all().get("example"));
        assertFalse(withoutId.containsKey("$id"), "no `$id` when the document has no identifier");
    }

    /**
     * The json-schema-output contract, "Depth of the model": the writer recurses once per level, and a model of a few hundred levels is written with the
     * default stack.
     */
    @Test
    void writesAModelOfAFewHundredLevelsInBothDialects() {
        final int depth = 300;
        Schema schema = Schemas.string().build();
        for (int level = 0; level < depth; level++) {
            schema = Schemas.object().property("next", schema).build();
        }
        final SchemaDocument document = SchemaDocument.of(schema);

        for (Dialect dialect : Dialect.values()) {
            final SchemaWriter writer = SchemaWriter.of(dialect);

            Object node = writer.toTree(document);
            for (int level = 0; level < depth; level++) {
                node = assertInstanceOf(Map.class, assertInstanceOf(Map.class, ((Map<?, ?>) node).get("properties")).get("next"));
            }
            assertEquals("string", ((Map<?, ?>) node).get("type"), dialect + ": the tree holds every level");

            final String text = writer.toJson(document);
            assertEquals(depth, text.split("\"next\"", -1).length - 1, dialect + ": the text holds every level");
        }
    }

    @Test
    void knowsItsDialect() {
        assertEquals(Dialect.DRAFT_07, SchemaWriter.draft07().dialect());
        assertEquals(Dialect.DRAFT_07, SchemaWriter.of(Dialect.DRAFT_07).dialect());
        assertEquals(Dialect.DRAFT_2020_12, SchemaWriter.of(Dialect.DRAFT_2020_12).dialect(), "a writer of 2020-12 knows it");
        assertEquals(Dialect.DRAFT_07, Dialect.defaultDialect(), "draft-07 is the default");
        assertEquals("http://json-schema.org/draft-07/schema#", Dialect.DRAFT_07.metaSchemaUri());
        assertEquals("https://json-schema.org/draft/2020-12/schema", Dialect.DRAFT_2020_12.metaSchemaUri());
    }

    @Test
    void normalisesTheNumbersOfAnEnumeration() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object().property("level", Schemas.enumOf(1, 2.5f, "a")).build());
        final Map<?, ?> properties = assertInstanceOf(Map.class, SchemaWriter.draft07().toTree(document).get("properties"));
        final Map<?, ?> level = assertInstanceOf(Map.class, properties.get("level"));

        assertEquals(List.of(1L, new BigDecimal("2.5"), "a"), level.get("enum"), "the values are normalised like every other number of the tree");
        assertTrue(SchemaWriter.draft07().toJson(document).contains("\"enum\": [\n        1,\n        2.5,\n        \"a\"\n      ]"), "and written in digits");
    }

    @Test
    void writesANullableBooleanAsATypeArray() {
        final SchemaDocument document = SchemaDocument.of(Schemas.bool().nullable(true).build());

        assertEquals(List.of("boolean", "null"), SchemaWriter.draft07().toTree(document).get("type"), "a nullable boolean accepts null like every other shape");
    }

    @Test
    void writesAnIsolatedSurrogateOfADescriptionAsAnEscape() {
        final SchemaDocument document = SchemaDocument.of(Schemas.string().description("an isolated \ud800 surrogate").build());

        assertTrue(SchemaWriter.draft07().toJson(document).contains("\"description\": \"an isolated \\ud800 surrogate\""),
                "the isolated surrogate is written as an escape, not as a raw code unit");
    }

    @Test
    void walksTheWholeTreeOfEveryCase() {
        for (Dialect dialect : Dialect.values()) {
            for (Map.Entry<String, SchemaDocument> entry : SampleModels.all().entrySet()) {
                final Map<String, Object> tree = SchemaWriter.of(dialect).toTree(entry.getValue());
                walk(dialect + "/" + entry.getKey(), tree);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void walk(String name, Object value) {
        if (value instanceof Map<?, ?> map) {
            assertThrows(UnsupportedOperationException.class, () -> ((Map<String, Object>) map).put("added", 1), name + ": a map of the tree is unmodifiable");
            map.forEach((key, element) -> {
                assertInstanceOf(String.class, key, name + ": the keys are texts");
                walk(name, element);
            });
            return;
        }
        if (value instanceof List<?> list) {
            assertThrows(UnsupportedOperationException.class, () -> ((List<Object>) list).add("added"), name + ": a list of the tree is unmodifiable");
            list.forEach(element -> walk(name, element));
            return;
        }
        assertTrue(value == null || value instanceof String || value instanceof Boolean || isNumber(value),
                name + ": a leaf is a text, a boolean, null or a number, not " + (value == null ? "null" : value.getClass().getName()));
    }

    private static boolean isNumber(Object value) {
        return value instanceof Long || value instanceof BigInteger || value instanceof BigDecimal;
    }

    @Test
    void writesARootReferenceWithItsNeighboursAsAllOf() {
        final SchemaDocument document = SchemaDocument.builder().id("https://example.com/root.schema.json")
                .define("Node", Schemas.object().property("name", Schemas.string())).root(Schemas.ref("Node")).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("$schema", "$id", "allOf", "definitions"), new ArrayList<>(tree.keySet()),
                "draft-07 ignores the siblings of a `$ref`, `$schema` and `definitions` included");
        assertEquals(List.of(Map.of("$ref", "#/definitions/Node")), tree.get("allOf"), "the reference goes inside `allOf`, its neighbours stay beside it");
    }

    @Test
    void writesAReferenceAloneAsItsRefAndWithANeighbourInsideAllOf() {
        assertEquals(Map.of("$ref", "#/definitions/Target"), referenceTree(Schemas.ref("Target").build(), Schemas.string().build()), "a reference alone");

        for (Map.Entry<String, RefSchema> neighbour : referenceNeighbours().entrySet()) {
            final Map<?, ?> tree = referenceTree(neighbour.getValue(), Schemas.string().build());
            assertTrue(tree.containsKey("allOf"), "a `$ref` with the neighbour " + neighbour.getKey() + " goes inside `allOf`: " + tree);
            assertEquals(List.of(Map.of("$ref", "#/definitions/Target")), tree.get("allOf"), "and the reference is its first entry, " + neighbour.getKey());
        }
    }

    @Test
    void excludesTheNullThatTheTargetOfAReferenceAccepts() {
        for (Map.Entry<String, Schema> target : Map.of("a free shape", (Schema) Schemas.any().build(), "a null shape", Schemas.nul().build(), "a nullable text",
                Schemas.string().nullable(true).build()).entrySet()) {
            final Map<?, ?> tree = referenceTree(Schemas.ref("Target").build(), target.getValue());
            assertEquals(List.of(Map.of("$ref", "#/definitions/Target"), Map.of("not", Map.of("type", "null"))), tree.get("allOf"),
                    "a target that accepts null is excluded through `not`, " + target.getKey());
        }

        final Map<?, ?> nullable = referenceTree(Schemas.ref("Target").nullable(true).build(), Schemas.string().build());
        assertEquals(List.of(Map.of("$ref", "#/definitions/Target"), Map.of("type", "null")), nullable.get("anyOf"),
                "a nullable reference lists the reference and `null`");
    }

    /**
     * One neighbour per metadata that {@code hasNeighbours} looks at, in the order it looks at them.
     */
    private static Map<String, RefSchema> referenceNeighbours() {
        final var neighbours = new LinkedHashMap<String, RefSchema>();
        neighbours.put("a title", Schemas.ref("Target").title("t").build());
        neighbours.put("a description", Schemas.ref("Target").description("d").build());
        neighbours.put("a markdown description", Schemas.ref("Target").markdownDescription("**d**").build());
        neighbours.put("a deprecation", Schemas.ref("Target").deprecated().build());
        neighbours.put("a default value", Schemas.ref("Target").defaultValue("v").build());
        neighbours.put("examples", Schemas.ref("Target").examples("e").build());
        neighbours.put("an extension", Schemas.ref("Target").extension("x-vendor", 1).build());
        return neighbours;
    }

    /**
     * The tree of a reference written under {@code properties.value}, next to its {@code Target}.
     */
    private static Map<?, ?> referenceTree(RefSchema reference, Schema target) {
        final SchemaDocument document = SchemaDocument.builder().define("Target", target).root(Schemas.object().property("value", reference)).build();
        final Map<?, ?> properties = assertInstanceOf(Map.class, SchemaWriter.draft07().toTree(document).get("properties"));
        return assertInstanceOf(Map.class, properties.get("value"));
    }

    @Test
    void writesAnObjectWithoutPropertiesWithoutAPropertiesKeyword() {
        final Map<String, Object> tree = SchemaWriter.draft07().toTree(SchemaDocument.of(Schemas.object().build()));

        assertEquals(List.of("$schema", "type", "additionalProperties"), new ArrayList<>(tree.keySet()),
                "an object with no property and no extra name writes no `properties`");
    }

    @Test
    void writesTheExtraNamesOfAnObjectThatDeclaresNoProperty() {
        final Map<String, Object> tree = SchemaWriter.draft07().toTree(SchemaDocument.of(Schemas.object().allowExtra("$schema").build()));

        assertEquals(Map.of("$schema", true), tree.get("properties"), "an object of extra names alone still writes them, as `true`");
    }

    @Test
    void writesEveryBoundOfADecimalShape() {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.number().minimum(0.5d).exclusiveMinimum(0.0d).maximum(10.0d).exclusiveMaximum(11.0d).multipleOf(0.5d).build());

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);
        assertEquals(List.of("$schema", "type", "minimum", "exclusiveMinimum", "maximum", "exclusiveMaximum", "multipleOf"), new ArrayList<>(tree.keySet()),
                "the keywords of a decimal with bounds");
        assertEquals(new BigDecimal("0.5"), tree.get("minimum"), "an inclusive lower bound");
        assertEquals(0L, tree.get("exclusiveMinimum"), "a whole decimal bound is a Long in the tree");
        assertEquals(10L, tree.get("maximum"), "and so is a whole upper bound");
        assertEquals(11L, tree.get("exclusiveMaximum"), "as well as a whole exclusive one");
        assertEquals(new BigDecimal("0.5"), tree.get("multipleOf"), "the multiple");
    }

    @ParameterizedTest(name = "{0}")
    @FieldSource("GOLDEN_CASES")
    void startsWithTheDialectOfTheSchema(String name) {
        for (Dialect dialect : Dialect.values()) {
            final String text = SchemaWriter.of(dialect).toJson(SampleModels.all().get(name));
            assertTrue(text.startsWith("{\n  \"$schema\": \"" + dialect.metaSchemaUri() + "\","),
                    dialect + ": the text of " + name + " starts with its dialect: " + text.lines().findFirst().orElse(""));
        }
    }

    @Test
    void hasACaseForEveryGoldenFile() {
        // The golden of the README example is compared by ReadmeExampleTest, from the code of the README.
        // The goldens of spec 002 are compared by the test of their construct (RequiredKeysTest, DependenciesTest…).
        final List<String> expected = Stream
                .of(GOLDEN_CASES.stream(), DefinitionsTest.CASES.stream(), Stream.of(ReadmeExampleTest.GOLDEN_CASE), CoverageModels.all().keySet().stream())
                .flatMap(cases -> cases).flatMap(name -> Stream.of(name + ".draft-07.json", name + ".2020-12.json")).sorted().toList();

        assertEquals(expected, MetaSchemaConformanceTest.goldenFileNames(), "a golden file without a case would never be compared");
    }
}
