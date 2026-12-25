package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.internal.DialectChecks;

/**
 * The draft-07 refusals of FR-041 (research.md R7): a construct draft-07 cannot express makes the writing fail with a {@link DialectException} listing every
 * such construct with its location, before anything is written.
 *
 * <p>
 * Phase 1 brings the framework with an empty list of refused constructs: the refusals are registered here through the test hook of {@code DialectCheck}, and
 * each later phase adds the cases of the constructs it introduces. The golden case {@code readme-example} has no model in {@link SampleModels}: its own test
 * writes it in both dialects.
 */
class DialectRefusalTest {

    static List<Arguments> models() {
        final List<Arguments> models = new ArrayList<>();
        SampleModels.all().forEach((name, document) -> {
            for (Dialect dialect : Dialect.values()) {
                models.add(Arguments.of(name, document, dialect));
            }
        });
        return models;
    }

    @ParameterizedTest(name = "{0} in {2}")
    @MethodSource("models")
    void writesEveryModelOfSpec001InBothDialects(String name, SchemaDocument document, Dialect dialect) {
        final SchemaWriter writer = SchemaWriter.of(dialect);

        assertDoesNotThrow(() -> writer.toJson(document), name);
        assertDoesNotThrow(() -> writer.toTree(document), name);
        assertDoesNotThrow(() -> writer.writeJson(document, new StringBuilder()), name);
    }

    @Test
    void refusesEveryConstructBeforeWritingAnything() {
        final Schema marked = Schemas.string().title("marked").build();
        final Schema other = Schemas.integer().title("marked").build();
        final SchemaDocument document = SchemaDocument.builder().define("Later", Schemas.object().property("deep", other))
                .root(Schemas.object().property("first", marked).property("second", Schemas.list(other))).build();
        DialectChecks.refuse((schema, dialect) -> dialect == Dialect.DRAFT_07 && schema.metadata().title().isPresent()
                ? List.of(Map.entry("title", "title: " + schema.metadata().title().get()), Map.entry("", "the whole shape"))
                : List.of(), () -> {
                    final SchemaWriter writer = SchemaWriter.draft07();
                    final List<Function<SchemaDocument, Object>> writings = List.of(writer::toJson, writer::toTree, doc -> {
                        final StringBuilder out = new StringBuilder();
                        try {
                            writer.writeJson(doc, out);
                        } catch (IOException e) {
                            throw new AssertionError(e);
                        } finally {
                            assertEquals("", out.toString(), "writeJson appends nothing");
                        }
                        return out;
                    });
                    for (Function<SchemaDocument, Object> writing : writings) {
                        final DialectException failure = assertThrows(DialectException.class, () -> writing.apply(document));

                        assertEquals(Dialect.DRAFT_07, failure.dialect());
                        assertEquals(
                                List.of("properties.first.title title: marked", "properties.first the whole shape",
                                        "properties.second.items.title title: marked", "properties.second.items the whole shape"),
                                render(failure.refusals()), "every refusal in writing order, a shared instance once, at its first written place");
                        assertTrue(failure.getMessage().contains("draft-07"), failure.getMessage());
                        for (DialectException.Refusal refusal : failure.refusals()) {
                            assertTrue(failure.getMessage().contains(refusal.construct() + " at " + refusal.location()), failure.getMessage());
                        }
                    }
                    assertDoesNotThrow(() -> SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document), "the same model is written in 2020-12");
                });
        assertDoesNotThrow(() -> SchemaWriter.draft07().toJson(document), "the hook is withdrawn");
    }

    @Test
    void locatesARefusalOfTheRootAndOfADefinition() {
        final Schema root = Schemas.object().property("a", Schemas.ref("Item")).title("root").build();
        final SchemaDocument document = SchemaDocument.builder().define("Item", Schemas.string().title("item")).root(root).build();
        DialectChecks.refuse(
                (schema, dialect) -> schema.metadata().title().isPresent() ? List.of(Map.entry("", "shape " + schema.metadata().title().get())) : List.of(),
                () -> {
                    final DialectException failure = assertThrows(DialectException.class, () -> SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document));

                    assertEquals(Dialect.DRAFT_2020_12, failure.dialect());
                    assertEquals(List.of("root shape root", "definitions.Item shape item"), render(failure.refusals()),
                            "the root first, then the definitions; the empty location of the root is written root");
                });
    }

    @Test
    void comparesAndSerializesARefusal() throws Exception {
        final DialectException.Refusal refusal = DialectException.Refusal.of("items.minContains", "minContains: 2");

        assertEquals("items.minContains", refusal.location());
        assertEquals("minContains: 2", refusal.construct());
        assertEquals(refusal, DialectException.Refusal.of("items.minContains", "minContains: 2"));
        assertEquals(refusal.hashCode(), DialectException.Refusal.of("items.minContains", "minContains: 2").hashCode());
        assertNotEquals(refusal, DialectException.Refusal.of("items", "minContains: 2"));
        assertNotEquals(refusal, DialectException.Refusal.of("items.minContains", "maxContains: 2"));
        assertNotEquals(refusal, (Object) "items.minContains");
        assertTrue(refusal.equals(refusal), "a refusal equals itself");
        assertEquals("minContains: 2 at items.minContains", refusal.toString());
        assertThrows(NullPointerException.class, () -> DialectException.Refusal.of(null, "x"));
        assertThrows(NullPointerException.class, () -> DialectException.Refusal.of("x", null));

        final DialectException failure = new DialectException(Dialect.DRAFT_07, List.of(refusal));
        assertEquals("draft-07 cannot express this model: minContains: 2 at items.minContains.", failure.getMessage());
        assertEquals(List.of(refusal), failure.refusals());
        assertThrows(UnsupportedOperationException.class, () -> failure.refusals().add(refusal), "the list is unmodifiable");
        assertTrue(failure instanceof IllegalArgumentException, "a programming error, like InvalidSchemaException");
        assertThrows(IllegalArgumentException.class, () -> new DialectException(Dialect.DRAFT_07, List.of()), "at least one refusal");
        assertThrows(NullPointerException.class, () -> new DialectException(null, List.of(refusal)));

        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(failure);
        }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            final DialectException read = (DialectException) in.readObject();
            assertEquals(failure.refusals(), read.refusals(), "the refusals survive a serialization");
            assertEquals(Dialect.DRAFT_07, read.dialect());
        }
    }

    private static List<String> render(List<DialectException.Refusal> refusals) {
        final List<String> rendered = new ArrayList<>();
        refusals.forEach(refusal -> rendered.add(refusal.location() + " " + refusal.construct()));
        return rendered;
    }
}
