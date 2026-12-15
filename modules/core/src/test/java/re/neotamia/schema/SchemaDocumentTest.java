package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The document: a root shape, named definitions and an optional identifier, with the rules of its
 * construction (data-model.md "SchemaDocument", rules 1 and 2; research.md R9).
 */
class SchemaDocumentTest {

    @Test
    void requiresARoot() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class, () -> SchemaDocument.builder().build());

        assertEquals("root", failure.location());
        assertTrue(failure.getMessage().contains("root"), "the message names the missing root");
    }

    @Test
    void keepsTheDefinitionsInDeclarationOrder() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Second", Schemas.string())
                .define("First", Schemas.integer())
                .root(Schemas.any())
                .build();

        assertEquals(
                new ArrayList<>(document.definitions().keySet()),
                new ArrayList<>(java.util.List.of("Second", "First")));
    }

    @Test
    void refusesANameOutsideTheSyntaxOrDeclaredTwice() {
        assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("a/b", Schemas.string())
                        .root(Schemas.any())
                        .build(),
                "a slash");
        assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("", Schemas.string())
                        .root(Schemas.any())
                        .build(),
                "an empty name");
        assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("A", Schemas.string())
                        .define("A", Schemas.integer())
                        .root(Schemas.any())
                        .build(),
                "a name declared twice");
    }

    @Test
    void acceptsADefinitionThatIsNeverReferenced() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Unused", Schemas.string())
                .root(Schemas.any())
                .build();

        assertTrue(document.definitions().containsKey("Unused"));
    }

    @Test
    void refusesAReferenceToAMissingDefinitionAndLocatesItUnderADefinition() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define(
                                "Server",
                                Schemas.object()
                                        .property("host", Schemas.string())
                                        .property("port", Schemas.ref("Missing")))
                        .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server"))))
                        .build());

        assertEquals("definitions.Server.properties.port", failure.location());
    }

    @Test
    void refusesAReferenceToAMissingDefinitionAndLocatesItAtTheRoot() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Missing"))))
                        .build());

        assertEquals("properties.servers.items", failure.location());
    }

    @Test
    void refusesACycleOfReferencesWithoutAContainer() {
        assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("A", Schemas.ref("B"))
                        .define("B", Schemas.ref("A"))
                        .root(Schemas.ref("A"))
                        .build(),
                "a cycle of two references");
        assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("A", Schemas.ref("A"))
                        .root(Schemas.ref("A"))
                        .build(),
                "a reference to itself");
    }

    @Test
    void namesTheReferencesOfACycleInTheOrderItWalkedThem() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("A", Schemas.ref("B"))
                        .define("B", Schemas.ref("A"))
                        .root(Schemas.ref("A"))
                        .build());

        assertTrue(
                failure.getMessage().contains("[B, A] -> B"),
                "the cycle is listed in the order of the walk, not in a hash order: " + failure.getMessage());
    }

    @Test
    void walksASharedShapeOnce() {
        Schema shared = Schemas.string().build();
        for (int level = 0; level < 24; level++) {
            shared = Schemas.object()
                    .property("left", shared)
                    .property("right", shared)
                    .build();
        }
        final Schema root = shared;

        assertTimeout(
                Duration.ofSeconds(5),
                () -> SchemaDocument.of(root),
                "a shared shape is walked once per instance, not once per path");
    }

    @Test
    void acceptsARecursiveShapeThroughAContainer() {
        final SchemaDocument document = SchemaDocument.builder()
                .define(
                        "Node",
                        Schemas.object()
                                .property("name", Schemas.string())
                                .property("children", Schemas.list(Schemas.ref("Node"))))
                .root(Schemas.ref("Node"))
                .build();

        assertEquals(
                Optional.of("Node"),
                document.root() instanceof RefSchema ref ? Optional.of(ref.name()) : Optional.empty());
    }

    @Test
    void carriesAnIdentifier() {
        final SchemaDocument document = SchemaDocument.builder()
                .id("https://example.com/metadata.schema.json")
                .root(Schemas.any())
                .build();

        assertEquals(Optional.of("https://example.com/metadata.schema.json"), document.id());
        assertEquals(Optional.empty(), SchemaDocument.of(Schemas.any().build()).id(), "no identifier by default");
    }

    @Test
    void refusesAnIdentifierThatIsNotAUriReference() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .id("not a uri with spaces")
                        .root(Schemas.any())
                        .build());

        assertEquals("$id", failure.location(), "the location names the keyword of the output");
        assertTrue(failure.getMessage().contains("URI"), "the message says what is expected");

        assertEquals(
                Optional.of("schemas/a.json"),
                SchemaDocument.builder()
                        .id("schemas/a.json")
                        .root(Schemas.any())
                        .build()
                        .id(),
                "a relative reference is a URI reference too");
        assertEquals(
                Optional.of("https://example.com/a.json#anchor"),
                SchemaDocument.builder()
                        .id("https://example.com/a.json#anchor")
                        .root(Schemas.any())
                        .build()
                        .id(),
                "and so is an absolute one with a fragment");
    }

    @Test
    void buildsADocumentWithoutDefinitions() {
        final SchemaDocument document = SchemaDocument.of(Schemas.string().build());

        assertTrue(document.definitions().isEmpty(), "no definitions");
        assertEquals(Schemas.string().build(), document.root());
    }

    @Test
    void resolvesAReferenceToItsDefinition() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Server", Schemas.object().property("host", Schemas.string()))
                .root(Schemas.list(Schemas.ref("Server")))
                .build();

        assertSame(
                document.definitions().get("Server"),
                document.resolve(Schemas.ref("Server").build()));
    }

    @Test
    void locatesTheErrorOfANestedShapeOfADefinition() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define(
                                "Server",
                                Schemas.object()
                                        .property("host", Schemas.string())
                                        .property(
                                                "port",
                                                Schemas.integer().minimum(6).maximum(5)))
                        .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server"))))
                        .build());

        assertEquals("definitions.Server.properties.port.minimum", failure.location());
    }

    @Test
    void locatesTheErrorOfANestedShapeOfTheRoot() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .root(Schemas.object()
                                .property(
                                        "servers",
                                        Schemas.list(
                                                Schemas.string().minLength(5).maxLength(4)))
                                .property(
                                        "labels",
                                        Schemas.map(Schemas.integer().minimum(5).maximum(4)))
                                .property("hidden", Schemas.string().pattern("\\A")))
                        .build());

        assertEquals("properties.servers.items.minLength", failure.location());
    }

    @Test
    void locatesTheErrorOfTheValueOfADictionary() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(
                        Schemas.map(Schemas.integer().minimum(5).maximum(4)).build()));

        assertEquals("values.minimum", failure.location(), "the dictionary of the root");
    }

    @Test
    void refusesToResolveANameThatIsNotADefinition() {
        final SchemaDocument document = SchemaDocument.of(Schemas.string().build());

        final IllegalArgumentException failure = assertThrows(
                IllegalArgumentException.class,
                () -> document.resolve(Schemas.ref("Missing").build()),
                "a reference to a definition this document does not carry");
        assertTrue(failure.getMessage().contains("Missing"), "the message names it: " + failure.getMessage());
        assertThrows(NullPointerException.class, () -> document.resolve(null), "and null is refused");
    }

    @Test
    void comparesTheRootTheDefinitionsAndTheIdentifier() {
        final SchemaDocument document = SchemaDocument.builder()
                .id("https://example.com/x.json")
                .define("Server", Schemas.object().property("host", Schemas.string()))
                .root(Schemas.list(Schemas.ref("Server")))
                .build();

        assertEquals(document, document, "a document is equal to itself");
        assertFalse(document.equals(null), "and to no null");
        assertFalse(document.equals("not a document"), "nor to a value of another type");
        assertTrue(document.toString().contains("Server"), "the rendering names the definitions: " + document);

        assertNotEquals(document, SchemaDocument.of(Schemas.string().build()), "another root, without definitions");
        assertNotEquals(
                document,
                SchemaDocument.builder()
                        .id("https://example.com/x.json")
                        .define("Server", Schemas.object().property("name", Schemas.string()))
                        .root(Schemas.list(Schemas.ref("Server")))
                        .build(),
                "another definition");
        assertNotEquals(
                document,
                SchemaDocument.builder()
                        .id("https://example.com/y.json")
                        .define("Server", Schemas.object().property("host", Schemas.string()))
                        .root(Schemas.list(Schemas.ref("Server")))
                        .build(),
                "another identifier");
    }

    @Test
    void roundTripsThroughToBuilder() {
        final SchemaDocument document = SchemaDocument.builder()
                .id("https://example.com/x.json")
                .define("Server", Schemas.object().property("host", Schemas.string()))
                .root(Schemas.list(Schemas.ref("Server")))
                .build();

        assertEquals(document, document.toBuilder().build());
        assertEquals(document.hashCode(), document.toBuilder().build().hashCode());
    }
}
