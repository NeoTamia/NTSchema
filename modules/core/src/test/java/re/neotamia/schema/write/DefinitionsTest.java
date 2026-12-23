package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.InvalidSchemaException;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.Golden;

/**
 * User Story 4: the named definitions are always written and referenced, one same anonymous instance met twice is extracted under a deterministic name, and two
 * distinct but equal instances stay inline (FR-015; json-schema-output contract "Definitions"; research.md R9).
 *
 * <p>
 * The five cases of {@code SampleModels} are compared with their golden in both dialects. The rest of the class pins the rules the golden files only show: the
 * count of the definitions and of the references, the names the extraction generates, the determinism of those names, and the cycle of references that no
 * container interrupts, which stays refused at the {@code build()} of the document.
 */
class DefinitionsTest {

    /** The cases of {@code SampleModels} that describe the definitions and the recursion. */
    static final List<String> CASES = List.of("definitions-named", "definitions-extracted", "extraction-scope", "extraction-segments", "recursive");

    @Test
    void writesEachCaseAsItsGoldenInBothDialects() {
        for (String name : CASES) {
            final SchemaDocument document = SampleModels.all().get(name);
            for (Dialect dialect : Dialect.values()) {
                Golden.assertMatches(SchemaWriter.of(dialect).toJson(document), goldenOf(name, dialect));
            }
        }
    }

    @Test
    void writesAReusedDefinitionOnceAndReferencesItEverywhere() {
        final SchemaDocument document = SchemaDocument
                .builder().define("Server", Schemas.object().property("host", Schemas.string())).root(Schemas.object()
                        .property("primary", Schemas.ref("Server")).property("secondary", Schemas.ref("Server")).property("backup", Schemas.ref("Server")))
                .build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("Server"), List.copyOf(definitions(tree).keySet()), "one definition");
        assertEquals(List.of("#/definitions/Server", "#/definitions/Server", "#/definitions/Server"), references(tree),
                "three references, in the order of the model");
    }

    @Test
    void generatesTheNameFromTheFirstOccurrenceAndAvoidsTheExplicitNames() {
        final Map<String, Object> tree = SchemaWriter.draft07().toTree(SampleModels.all().get("definitions-extracted"));

        assertEquals(List.of("servers.items", "Server", "Alias", "servers.items-2", "my_key", "Server.tags"), List.copyOf(definitions(tree).keySet()),
                "the named definitions in declaration order, then the extracted ones in order of first "
                        + "encounter; `servers.items` is taken, so the generated name takes the suffix `-2`");

        final Map<?, ?> server = assertInstanceOf(Map.class, definitions(tree).get("Server"));
        final Map<?, ?> properties = assertInstanceOf(Map.class, server.get("properties"));
        assertEquals(Map.of("$ref", "#/definitions/Server.tags"), properties.get("tags"), "an instance first met inside a definition is named after it");
    }

    @Test
    void suffixesTheGeneratedNameUntilItIsFree() {
        final Schema shared = Schemas.string().build();
        final SchemaDocument document = SchemaDocument.builder().define("x", Schemas.integer())
                .define("x-2", Schemas.object().property("value", Schemas.string())).root(Schemas.object().property("x", shared).property("y", shared)).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("x", "x-2", "x-3"), List.copyOf(definitions(tree).keySet()),
                "`x` and `x-2` are taken, so the generated name goes on to the next suffix");

        final Map<?, ?> properties = assertInstanceOf(Map.class, tree.get("properties"));
        assertEquals(Map.of("$ref", "#/definitions/x-3"), properties.get("x"));
        assertEquals(Map.of("$ref", "#/definitions/x-3"), properties.get("y"), "both uses of the extracted instance reference the same name");
    }

    @Test
    void keepsTwoDistinctButEqualInstancesInline() {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.object().property("first", Schemas.string().minLength(1)).property("second", Schemas.string().minLength(1)).build());

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertFalse(tree.containsKey("definitions"), "two equal instances are not one shared instance");
        assertTrue(references(tree).isEmpty(), "each one is written inline");
    }

    @Test
    void neverExtractsAReference() {
        final Map<String, Object> tree = SchemaWriter.draft07().toTree(SampleModels.all().get("extraction-scope"));

        assertEquals(List.of("Server", "first", "level-a"), List.copyOf(definitions(tree).keySet()),
                "the `RefSchema` used twice is not extracted, the string and the enumeration are");
        assertEquals(List.of("#/definitions/first", "#/definitions/first", "#/definitions/level-a", "#/definitions/level-a", "#/definitions/Server",
                "#/definitions/Server"), references(tree), "each use of the reference stays a reference to its definition");
    }

    @Test
    void namesTheSegmentsOfATupleADictionaryAndTheTypedKeys() {
        final Map<String, Object> tree = SchemaWriter.draft07().toTree(SampleModels.all().get("extraction-segments"));

        assertEquals(List.of("t.items.1", "m.values", "o.additionalProperties"), List.copyOf(definitions(tree).keySet()),
                "`items.N` for the N-th item of a tuple, `values` for a dictionary, `additionalProperties` for " + "the typed keys of an object");
        assertEquals(
                List.of("#/definitions/t.items.1", "#/definitions/m.values", "#/definitions/o.additionalProperties", "#/definitions/t.items.1",
                        "#/definitions/m.values", "#/definitions/o.additionalProperties"),
                references(tree), "the first occurrences and the second tuple reference the extracted definitions");
    }

    @Test
    void generatesTheSameNamesForTheSameModel() {
        final String first = SchemaWriter.draft07().toJson(SampleModels.definitionsExtracted());
        final String second = SchemaWriter.draft07().toJson(SampleModels.definitionsExtracted());

        assertEquals(first, second, "the same model gives the same names and the same text (FR-015)");
    }

    @Test
    void keepsACycleOfReferencesWithoutAContainerRefused() {
        final SchemaDocument.Builder cycle = SchemaDocument.builder().define("A", Schemas.ref("B")).define("B", Schemas.ref("A")).root(Schemas.ref("A"));
        final SchemaDocument.Builder selfCycle = SchemaDocument.builder().define("A", Schemas.ref("A")).root(Schemas.ref("A"));

        assertThrows(InvalidSchemaException.class, cycle::build, "a cycle of references that crosses no container is refused (SchemaDocumentTest)");
        assertThrows(InvalidSchemaException.class, selfCycle::build);
    }

    @Test
    void writesTheRootAsAReferenceWhenItIsTheShapeOfANamedDefinition() {
        final Schema shared = Schemas.object().property("name", Schemas.string()).build();
        final SchemaDocument document = SchemaDocument.builder().define("Root", shared).root(shared).build();

        final Map<String, Object> draft07 = SchemaWriter.draft07().toTree(document);
        assertEquals(List.of("$schema", "allOf", "definitions"), List.copyOf(draft07.keySet()), "the root is the definition, written once and referenced");
        assertEquals(List.of(Map.of("$ref", "#/definitions/Root")), draft07.get("allOf"));

        final Map<String, Object> draft202012 = SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(document);
        assertEquals(List.of("$schema", "$ref", "$defs"), List.copyOf(draft202012.keySet()), "2020-12 keeps the root reference direct");
        assertEquals("#/$defs/Root", draft202012.get("$ref"));
    }

    @Test
    void namesAnInstanceFromItsFirstWrittenOccurrence() {
        final Schema tags = Schemas.string().minLength(1).build();
        final Schema server = Schemas.object().property("tags", tags).build();
        final SchemaDocument document = SchemaDocument.builder().define("S", server)
                .root(Schemas.object().property("a", server).property("b", Schemas.list(tags))).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("S", "b.items"), List.copyOf(definitions(tree).keySet()),
                "`a` is a reference to `S`, which holds the shape: the walk does not descend into the "
                        + "definition from the root, so the name is the first occurrence written inline");

        final Map<?, ?> root = assertInstanceOf(Map.class, tree.get("properties"));
        assertEquals(Map.of("$ref", "#/definitions/S"), root.get("a"));
        final Map<?, ?> list = assertInstanceOf(Map.class, root.get("b"));
        assertEquals("array", list.get("type"));
        assertEquals(Map.of("$ref", "#/definitions/b.items"), list.get("items"), "the use of the extracted shape is a reference");

        final Map<?, ?> definition = assertInstanceOf(Map.class, definitions(tree).get("S"));
        final Map<?, ?> properties = assertInstanceOf(Map.class, definition.get("properties"));
        assertEquals(Map.of("$ref", "#/definitions/b.items"), properties.get("tags"), "so is the use inside the named definition");
    }

    @Test
    void namesAChildAfterTheFinalNameOfItsExtractedParent() {
        final Schema inner = Schemas.string().minLength(1).build();
        final Schema outer = Schemas.object().property("c", inner).build();
        final SchemaDocument document = SchemaDocument.builder().define("a", Schemas.integer())
                .root(Schemas.object().property("a", outer).property("b", outer).property("z", inner)).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("a", "a-2", "a-2.c"), List.copyOf(definitions(tree).keySet()),
                "`a` is taken, so the parent is `a-2`, and its child is written inside `a-2`: the name of the "
                        + "child follows the written place, not the path `a.c` of the model");
        final Map<?, ?> parent = assertInstanceOf(Map.class, definitions(tree).get("a-2"));
        final Map<?, ?> properties = assertInstanceOf(Map.class, parent.get("properties"));
        assertEquals(Map.of("$ref", "#/definitions/a-2.c"), properties.get("c"));
        assertEquals(Map.of("$ref", "#/definitions/a-2.c"), assertInstanceOf(Map.class, tree.get("properties")).get("z"));
    }

    @Test
    void namesAChildThroughTheInlineContainersUnderItsExtractedParent() {
        final Schema inner = Schemas.string().minLength(1).build();
        final Schema outer = Schemas.object().property("mid", Schemas.list(Schemas.tuple(Schemas.bool().build(), inner))).build();
        final SchemaDocument document = SchemaDocument.builder().define("a", Schemas.integer())
                .root(Schemas.object().property("a", outer).property("b", outer).property("z", inner)).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("a", "a-2", "a-2.mid.items.items.1"), List.copyOf(definitions(tree).keySet()),
                "the list and the tuple between `a-2` and the shared child stay inline: the name of the child extends "
                        + "the written path of each of them, which starts from the final name `a-2`");
        assertEquals(Map.of("$ref", "#/definitions/a-2.mid.items.items.1"), assertInstanceOf(Map.class, tree.get("properties")).get("z"));
    }

    @Test
    void namesAChildOfAnExtractedRootAfterTheRoot() {
        final Schema inner = Schemas.string().build();
        final Schema shared = Schemas.object().property("p", inner).build();
        final SchemaDocument document = SchemaDocument.builder().root(shared).define("X", Schemas.object().property("a", shared).property("b", inner)).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("X", "root", "root.p"), List.copyOf(definitions(tree).keySet()),
                "the root is written in the definition `root`, so is the first occurrence of its child");
    }

    @Test
    void namesAnInstanceUnderAnEmptyPropertyNameWithAnUnderscore() {
        final Schema shared = Schemas.string().build();
        final SchemaDocument document = SchemaDocument.of(Schemas.object().property("", shared).property("other", shared).build());

        assertEquals(List.of("_"), List.copyOf(definitions(SchemaWriter.draft07().toTree(document)).keySet()),
                "an empty segment becomes `_`, `root` being reserved for the empty path");
    }

    @Test
    void namesAnExtractedRootRoot() {
        final Schema shared = Schemas.string().build();
        final SchemaDocument document = SchemaDocument.builder().root(shared).define("X", Schemas.object().property("a", shared)).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("X", "root"), List.copyOf(definitions(tree).keySet()), "the root is `root`");
        assertEquals(List.of(Map.of("$ref", "#/definitions/root")), tree.get("allOf"));
    }

    @Test
    void writesAnInstanceDefinedTwiceAsAReferenceToItsFirstDefinition() {
        final Schema shared = Schemas.object().property("a", Schemas.string()).build();
        final SchemaDocument document = SchemaDocument.builder().define("A", shared).define("B", shared).root(Schemas.object().property("x", shared)).build();

        final Map<String, Object> tree = SchemaWriter.draft07().toTree(document);

        assertEquals(List.of("A", "B"), List.copyOf(definitions(tree).keySet()), "both names are kept");
        assertEquals(Map.of("$ref", "#/definitions/A"), definitions(tree).get("B"), "the second name of the same instance is a reference to the first");
        assertEquals(Map.of("$ref", "#/definitions/A"), assertInstanceOf(Map.class, tree.get("properties")).get("x"));
    }

    private static String goldenOf(String name, Dialect dialect) {
        return name + (dialect == Dialect.DRAFT_07 ? ".draft-07.json" : ".2020-12.json");
    }

    private static Map<?, ?> definitions(Map<String, Object> tree) {
        final Object definitions = tree.getOrDefault("definitions", tree.get("$defs"));
        return assertInstanceOf(Map.class, definitions, "the tree has a definitions container");
    }

    /** Every {@code $ref} of the tree, in the order of its traversal. */
    private static List<String> references(Object value) {
        final List<String> found = new ArrayList<>();
        collect(value, found);
        return found;
    }

    private static void collect(Object value, List<String> found) {
        if (value instanceof Map<?, ?> map) {
            map.forEach((key, element) -> {
                if ("$ref".equals(key)) found.add((String) element);
                else collect(element, found);
            });
            return;
        }
        if (value instanceof List<?> list) {
            list.forEach(element -> collect(element, found));
        }
    }
}
