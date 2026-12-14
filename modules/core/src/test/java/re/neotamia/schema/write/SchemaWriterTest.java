package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.internal.JsonText;
import re.neotamia.schema.testing.Golden;

/**
 * The writing of a model in draft-07: every case against its golden file, the determinism of the text, the
 * generic tree and the dialect.
 */
class SchemaWriterTest {

    /** The cases that have a golden file, in the order of {@link SampleModels#all()}. */
    static final List<String> GOLDEN_CASES =
            List.of("example", "all-shapes", "metadata", "numbers", "escaping", "local-formats", "ref-neighbors");

    @Test
    void writesEachCaseAsItsGolden() {
        for (String name : GOLDEN_CASES) {
            final SchemaDocument document = SampleModels.all().get(name);
            Golden.assertMatches(SchemaWriter.draft07().toJson(document), name + ".draft-07.json");
        }
    }

    @Test
    void writesTheSameTextTwice() {
        final SchemaDocument document = SampleModels.all().get("all-shapes");

        final String first = SchemaWriter.draft07().toJson(document);
        final String second = SchemaWriter.draft07().toJson(document);

        assertEquals(first, second, "two writings of the same model are identical");
        assertEquals(
                first,
                SchemaWriter.draft07().toJson(SampleModels.allShapes()),
                "two models built the same way give the same text");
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

    @Test
    void producesAGenericTreeThatWritesBackToTheSameText() {
        for (String name : GOLDEN_CASES) {
            final SchemaDocument document = SampleModels.all().get(name);
            final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

            assertEquals(
                    SchemaWriter.draft07().toJson(document),
                    JsonText.write(tree),
                    "the tree of " + name + " gives back the text");

            assertThrows(
                    UnsupportedOperationException.class,
                    () -> tree.put("x", 1),
                    "the tree of " + name + " is unmodifiable");
        }
    }

    @Test
    void keepsTheOrderOfTheContractInTheTree() {
        final Map<String, Object> tree =
                SchemaWriter.draft07().toTree(SampleModels.all().get("all-shapes"));
        assertEquals(
                List.of("$schema", "type", "properties", "additionalProperties", "definitions"),
                new ArrayList<>(tree.keySet()),
                "the keywords of the root");

        final Map<?, ?> properties = assertInstanceOf(Map.class, tree.get("properties"));
        final Map<?, ?> count = assertInstanceOf(Map.class, properties.get("count"));
        assertEquals(
                List.of("type", "minimum", "exclusiveMinimum", "maximum", "exclusiveMaximum", "multipleOf"),
                new ArrayList<>(count.keySet()),
                "the keywords of an integer with bounds");

        final Map<?, ?> definition = assertInstanceOf(
                Map.class, assertInstanceOf(Map.class, tree.get("definitions")).get("Server"));
        assertEquals(
                List.of("type", "properties", "additionalProperties"),
                new ArrayList<>(definition.keySet()),
                "the keywords of a closed object");
    }

    @Test
    void writesTheNumbersAsLongBigIntegerOrBigDecimal() {
        final Map<?, ?> properties = assertInstanceOf(
                Map.class,
                SchemaWriter.draft07().toTree(SampleModels.all().get("numbers")).get("properties"));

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
        final Map<String, Object> withId =
                SchemaWriter.draft07().toTree(SampleModels.all().get("metadata"));
        assertEquals(List.of("$schema", "$id"), new ArrayList<>(withId.keySet()).subList(0, 2));

        final Map<String, Object> withoutId =
                SchemaWriter.draft07().toTree(SampleModels.all().get("example"));
        assertFalse(withoutId.containsKey("$id"), "no `$id` when the document has no identifier");
    }

    @Test
    void knowsItsDialect() {
        assertEquals(Dialect.DRAFT_07, SchemaWriter.draft07().dialect());
        assertEquals(Dialect.DRAFT_07, SchemaWriter.of(Dialect.DRAFT_07).dialect());
        assertEquals(Dialect.DRAFT_07, Dialect.defaultDialect(), "draft-07 is the default");
        assertEquals("http://json-schema.org/draft-07/schema#", Dialect.DRAFT_07.metaSchemaUri());
        assertEquals("https://json-schema.org/draft/2020-12/schema", Dialect.DRAFT_2020_12.metaSchemaUri());
    }

    @Test
    void normalisesTheNumbersOfAnEnumeration() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("level", Schemas.enumOf(1, 2.5f, "a")).build());
        final Map<?, ?> properties = assertInstanceOf(
                Map.class, SchemaWriter.draft07().toTree(document).get("properties"));
        final Map<?, ?> level = assertInstanceOf(Map.class, properties.get("level"));

        assertEquals(
                List.of(1L, new BigDecimal("2.5"), "a"),
                level.get("enum"),
                "the values are normalised like every other number of the tree");
        assertTrue(
                SchemaWriter.draft07()
                        .toJson(document)
                        .contains("\"enum\": [\n        1,\n        2.5,\n        \"a\"\n      ]"),
                "and written in digits");
    }

    @Test
    void writesANullableBooleanAsATypeArray() {
        final SchemaDocument document =
                SchemaDocument.of(Schemas.bool().nullable(true).build());

        assertEquals(
                List.of("boolean", "null"),
                SchemaWriter.draft07().toTree(document).get("type"),
                "a nullable boolean accepts null like every other shape");
    }

    @Test
    void writesAnIsolatedSurrogateOfADescriptionAsAnEscape() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.string().description("an isolated \ud800 surrogate").build());

        assertTrue(
                SchemaWriter.draft07().toJson(document).contains("\"description\": \"an isolated \\ud800 surrogate\""),
                "the isolated surrogate is written as an escape, not as a raw code unit");
    }

    @Test
    void walksTheWholeTreeOfEveryCase() {
        for (Map.Entry<String, SchemaDocument> entry : SampleModels.all().entrySet()) {
            final Map<String, Object> tree = SchemaWriter.draft07().toTree(entry.getValue());
            walk(entry.getKey(), tree);
        }
    }

    @SuppressWarnings("unchecked")
    private static void walk(String name, Object value) {
        if (value instanceof Map<?, ?> map) {
            assertThrows(
                    UnsupportedOperationException.class,
                    () -> ((Map<String, Object>) map).put("added", 1),
                    name + ": a map of the tree is unmodifiable");
            map.forEach((key, element) -> {
                assertInstanceOf(String.class, key, name + ": the keys are texts");
                walk(name, element);
            });
            return;
        }
        if (value instanceof List<?> list) {
            assertThrows(
                    UnsupportedOperationException.class,
                    () -> ((List<Object>) list).add("added"),
                    name + ": a list of the tree is unmodifiable");
            list.forEach(element -> walk(name, element));
            return;
        }
        assertTrue(
                value == null || value instanceof String || value instanceof Boolean || isNumber(value),
                name + ": a leaf is a text, a boolean, null or a number, not "
                        + (value == null ? "null" : value.getClass().getName()));
    }

    private static boolean isNumber(Object value) {
        return value instanceof Long || value instanceof BigInteger || value instanceof BigDecimal;
    }

    @Test
    void writesARootReferenceWithItsNeighboursAsAllOf() {
        final SchemaDocument document = SchemaDocument.builder()
                .id("https://example.com/root.schema.json")
                .define("Node", Schemas.object().property("name", Schemas.string()))
                .root(Schemas.ref("Node"))
                .build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(
                List.of("$schema", "$id", "allOf", "definitions"),
                new ArrayList<>(tree.keySet()),
                "draft-07 ignores the siblings of a `$ref`, `$schema` and `definitions` included");
        assertEquals(
                List.of(Map.of("$ref", "#/definitions/Node")),
                tree.get("allOf"),
                "the reference goes inside `allOf`, its neighbours stay beside it");
    }

    @Test
    void startsWithTheDialectOfTheSchema() {
        for (String name : GOLDEN_CASES) {
            final String text = SchemaWriter.draft07().toJson(SampleModels.all().get(name));
            assertTrue(
                    text.startsWith("{\n  \"$schema\": \"http://json-schema.org/draft-07/schema#\","),
                    "the text of " + name + " starts with its dialect: "
                            + text.lines().findFirst().orElse(""));
        }
    }
}
