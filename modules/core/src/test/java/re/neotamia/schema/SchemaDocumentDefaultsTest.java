package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Rule 3 of data-model.md {@code SchemaDocument}: each default value conforms to its shape when the document
 * is built, with the default severities — a warning is tolerated, an error is refused (data-model.md
 * {@code Metadata.defaultValue}; FR-006).
 */
class SchemaDocumentDefaultsTest {

    @Test
    void refusesATextAsTheDefaultOfAnInteger() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.object()
                        .property("port", Schemas.integer().defaultValue("abc"))
                        .build()));

        assertEquals("properties.port", failure.location());
        assertTrue(failure.getMessage().contains("default"), failure.getMessage());
    }

    @Test
    void acceptsAWholeDecimalAsTheDefaultOfAnInteger() {
        final SchemaDocument document = SchemaDocument.of(
                Schemas.integer().range(1, 65535).defaultValue(25565.0).build());

        assertEquals(25565.0, document.root().metadata().defaultValue(), "the warning is tolerated");
    }

    @Test
    void refusesANullDefaultOnAShapeThatDoesNotAcceptIt() {
        final InvalidSchemaException property = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.object()
                        .property("name", Schemas.string().defaultValue(null))
                        .build()));
        assertEquals("properties.name", property.location());

        final InvalidSchemaException root = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.string().defaultValue(null).build()));
        assertEquals("root", root.location());
    }

    @Test
    void acceptsANullDefaultOnANullableShape() {
        assertDoesNotThrow(() -> SchemaDocument.of(
                Schemas.string().nullable(true).defaultValue(null).build()));
    }

    @Test
    void acceptsADefaultThatConforms() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object()
                .property("port", Schemas.integer().defaultValue(25565))
                .property("host", Schemas.string().defaultValue("localhost"))
                .build());

        assertTrue(document.root() instanceof ObjectSchema);
    }

    @Test
    void checksTheDefaultOfAPropertyAgainstItsDefinition() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("Port", Schemas.integer().range(1, 65535))
                        .root(Schemas.object()
                                .property("port", Schemas.ref("Port").defaultValue("abc")))
                        .build());

        assertEquals("properties.port", failure.location());
        assertDoesNotThrow(() -> SchemaDocument.builder()
                .define("Port", Schemas.integer().range(1, 65535))
                .root(Schemas.object().property("port", Schemas.ref("Port").defaultValue(25565)))
                .build());
    }

    @Test
    void checksTheDefaultOfADefinition() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.builder()
                        .define("Port", Schemas.integer().defaultValue("abc"))
                        .root(Schemas.any())
                        .build());

        assertEquals("definitions.Port", failure.location());
    }

    @Test
    void checksTheDefaultOfAnObjectAgainstItsProperties() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.object()
                        .property(
                                "server",
                                Schemas.object()
                                        .property("port", Schemas.integer())
                                        .defaultValue(Map.of("port", "abc")))
                        .build()));

        assertEquals("properties.server", failure.location(), "the location of the shape, not of the value");
    }

    @Test
    void locatesTheFaultInsideARefusedDefault() {
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.object()
                        .property(
                                "server",
                                Schemas.object()
                                        .property("port", Schemas.integer())
                                        .defaultValue(Map.of("port", "abc")))
                        .build()));

        assertEquals("properties.server", failure.location(), "the location stays the path of the shape");
        assertTrue(
                failure.getMessage().contains("$.port"),
                () -> "the message says where inside the default: " + failure.getMessage());
    }

    @Test
    void checksTheDefaultsOfADocumentCreatedFromAShape() {
        assertThrows(
                InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.list(Schemas.integer())
                        .defaultValue(List.of("a"))
                        .build()));
        assertDoesNotThrow(() -> SchemaDocument.of(
                Schemas.list(Schemas.integer()).defaultValue(List.of(1)).build()));
    }
}
