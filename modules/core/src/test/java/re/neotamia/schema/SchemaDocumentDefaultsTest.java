package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Rule 3 of data-model.md {@code SchemaDocument}: each default value conforms to its shape when the document is built, with the default severities: a warning
 * is tolerated, an error is refused (data-model.md {@code Metadata.defaultValue}; FR-006).
 */
class SchemaDocumentDefaultsTest {

    @Test
    void refusesATextAsTheDefaultOfAnInteger() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.object().property("port", Schemas.integer().defaultValue("abc")).build()));

        assertEquals("properties.port", failure.location());
        assertTrue(failure.getMessage().contains("default"), failure.getMessage());
    }

    @Test
    void refusesANullDefaultAtTheStartOfALongChainOfReferences() {
        final int length = 50_000;
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> {
            final SchemaDocument.Builder builder = SchemaDocument.builder().root(Schemas.ref("D0").defaultValue(null));
            for (int index = 0; index < length; index++) builder.define("D" + index, Schemas.ref("D" + (index + 1)));
            builder.define("D" + length, Schemas.integer()).build();
        }, "the expectation of the missing value is found in a loop, without a StackOverflowError");

        assertEquals("root", failure.location());
        assertTrue(failure.getMessage().contains("Expected integer"), failure.getMessage());
    }

    @Test
    void checksADefaultBesideASharedShapeWithoutWalkingEachOfItsPaths() {
        Schema shape = Schemas.string().build();
        for (int level = 0; level < 40; level++) {
            shape = Schemas.tuple(shape, shape).build();
        }
        final Schema pairs = shape;

        final SchemaDocument document = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> SchemaDocument.of(Schemas.object().property("pairs", pairs).property("port", Schemas.integer().defaultValue(1)).build()),
                "the check of the defaults compiles the patterns of 41 shapes, not of 2^41 paths");
        assertEquals(1, ((ObjectSchema) document.root()).properties().get("port").metadata().defaultValue());
    }

    @Test
    void acceptsAWholeDecimalAsTheDefaultOfAnInteger() {
        final SchemaDocument document = SchemaDocument.of(Schemas.integer().range(1, 65535).defaultValue(25565.0).build());

        assertEquals(25565.0, document.root().metadata().defaultValue(), "the warning is tolerated");
    }

    @Test
    void refusesANullDefaultOnAShapeThatDoesNotAcceptIt() {
        final InvalidSchemaException property = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.object().property("name", Schemas.string().defaultValue(null)).build()));
        assertEquals("properties.name", property.location());

        final InvalidSchemaException root = assertThrows(InvalidSchemaException.class, () -> SchemaDocument.of(Schemas.string().defaultValue(null).build()));
        assertEquals("root", root.location());
    }

    @Test
    void acceptsANullDefaultOnANullableShape() {
        assertDoesNotThrow(() -> SchemaDocument.of(Schemas.string().nullable(true).defaultValue(null).build()));
    }

    @Test
    void acceptsADefaultThatConforms() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.object().property("port", Schemas.integer().defaultValue(25565)).property("host", Schemas.string().defaultValue("localhost")).build());

        assertTrue(document.root() instanceof ObjectSchema);
    }

    @Test
    void checksALongDefaultWithoutOverflowing() {
        final String query = "https://example.com/?q=" + "a".repeat(100_000);
        assertDoesNotThrow(() -> SchemaDocument.of(Schemas.string().format(StringFormat.URI).defaultValue(query).build()));

        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.string().pattern("^(a|b)*$").defaultValue("ab".repeat(500_000)).build()));
        assertEquals("root", failure.location());
        assertTrue(failure.getMessage().contains("too long to decide"), failure.getMessage());
    }

    @Test
    void checksTheDefaultOfAPropertyAgainstItsDefinition() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> SchemaDocument.builder()
                .define("Port", Schemas.integer().range(1, 65535)).root(Schemas.object().property("port", Schemas.ref("Port").defaultValue("abc"))).build());

        assertEquals("properties.port", failure.location());
        assertDoesNotThrow(() -> SchemaDocument.builder().define("Port", Schemas.integer().range(1, 65535))
                .root(Schemas.object().property("port", Schemas.ref("Port").defaultValue(25565))).build());
    }

    @Test
    void checksTheDefaultOfADefinition() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("Port", Schemas.integer().defaultValue("abc")).root(Schemas.any()).build());

        assertEquals("definitions.Port", failure.location());
    }

    @Test
    void checksTheDefaultOfAnObjectAgainstItsProperties() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> SchemaDocument
                .of(Schemas.object().property("server", Schemas.object().property("port", Schemas.integer()).defaultValue(Map.of("port", "abc"))).build()));

        assertEquals("properties.server", failure.location(), "the location of the shape, not of the value");
    }

    @Test
    void locatesTheFaultInsideARefusedDefault() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> SchemaDocument
                .of(Schemas.object().property("server", Schemas.object().property("port", Schemas.integer()).defaultValue(Map.of("port", "abc"))).build()));

        assertEquals("properties.server", failure.location(), "the location stays the path of the shape");
        assertTrue(failure.getMessage().contains("$.port"), () -> "the message says where inside the default: " + failure.getMessage());
    }

    @Test
    void checksTheDefaultsOfADocumentCreatedFromAShape() {
        assertThrows(InvalidSchemaException.class, () -> SchemaDocument.of(Schemas.list(Schemas.integer()).defaultValue(List.of("a")).build()));
        assertDoesNotThrow(() -> SchemaDocument.of(Schemas.list(Schemas.integer()).defaultValue(List.of(1)).build()));
    }

    @Test
    void refusesADefaultHoldingOneTextUnderTwoKeys() {
        final Map<String, Object> twice = new IdentityHashMap<>();
        twice.put(new String("port"), 1);
        twice.put(new String("port"), 2);

        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.list(Schemas.object().property("port", Schemas.integer())).defaultValue(List.of(twice)).build()),
                "the copy of the default would keep one of the two values without a word");
        assertEquals("defaultValue[]", failure.location(), "the location of the map inside the value");
        assertTrue(failure.getMessage().contains("\"port\""), () -> "the message names the text: " + failure.getMessage());

        assertThrows(InvalidSchemaException.class, () -> Schemas.any().examples(twice).build(), "and so are the examples");
        assertThrows(InvalidSchemaException.class, () -> Schemas.any().extension("x-vendor", twice).build(), "and the extensions");
        assertThrows(InvalidSchemaException.class, () -> Schemas.enumOf(twice).build(), "an enumeration holds scalars only, so never such a map");
    }
}
