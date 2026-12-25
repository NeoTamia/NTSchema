package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * The cycles of in-place parts (research.md R5, FR-056, data-model.md {@code SchemaDocument} rule 2): a path through references, logic members and dependent
 * shapes that comes back to its start without descending into the value would make the validation loop, so the document refuses it.
 */
class InPlaceCycleTest {

    @Test
    void refusesACycleThroughTwoCompositions() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> SchemaDocument.builder()
                .define("A", Schemas.any().allOf(Schemas.ref("B"))).define("B", Schemas.any().anyOf(Schemas.ref("A"))).root(Schemas.ref("A")).build());

        assertEquals("definitions.A", failure.location());
        assertEquals("definitions.A: the in-place parts form a cycle that never descends into the value: [B, A] -> B, through definitions.B.anyOf[0], "
                + "definitions.A.allOf[0]", failure.getMessage());
    }

    @Test
    void refusesACycleThroughEachInPlaceKeyword() {
        assertEquals("[A] -> A, through definitions.A.oneOf[1]", cycle(Schemas.any().oneOf(Schemas.string(), Schemas.ref("A"))));
        assertEquals("[A] -> A, through definitions.A.not", cycle(Schemas.string().not(Schemas.ref("A"))));
        assertEquals("[A] -> A, through definitions.A.if", cycle(Schemas.any().when(Schemas.ref("A"))));
        assertEquals("[A] -> A, through definitions.A.then", cycle(Schemas.any().then(Schemas.ref("A"))),
                "a then without if is never evaluated, but the rule counts every in-place part");
        assertEquals("[A] -> A, through definitions.A.else", cycle(Schemas.any().otherwise(Schemas.ref("A"))));
        assertEquals("[A] -> A, through definitions.A.dependentSchemas.x", cycle(Schemas.object().dependentSchema("x", Schemas.ref("A"))));
        assertEquals("[A] -> A, through definitions.A.allOf[0].anyOf[0].not",
                cycle(Schemas.any().allOf(Schemas.any().anyOf(Schemas.any().not(Schemas.ref("A"))))), "through nested parts");
    }

    @Test
    void acceptsARecursionThatDescendsIntoTheValue() {
        assertDoesNotThrow(() -> SchemaDocument.builder().define("A", Schemas.any().anyOf(Schemas.object().property("child", Schemas.ref("A")), Schemas.nul()))
                .root(Schemas.ref("A")).build(), "through properties");
        assertDoesNotThrow(() -> SchemaDocument.builder().define("A", Schemas.any().oneOf(Schemas.list(Schemas.ref("A")), Schemas.string()))
                .root(Schemas.ref("A")).build(), "through items");
        assertDoesNotThrow(() -> SchemaDocument.builder().define("A", Schemas.any().not(Schemas.map(Schemas.ref("A")))).root(Schemas.ref("A")).build(),
                "through the values of a dictionary");
    }

    @Test
    void keepsTheMessageOfACycleOfReferences() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("A", Schemas.ref("B")).define("B", Schemas.ref("A")).root(Schemas.ref("A")).build());

        assertEquals("definitions.A: the references form a cycle without a container: [B, A] -> B", failure.getMessage(), "the message of spec 001");
    }

    /** The cycle part of the message of the refusal of a definition {@code A} at the root. */
    private static String cycle(SchemaBuilder<?, ?> definition) {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("A", definition).root(Schemas.ref("A")).build());
        final String prefix = "definitions.A: the in-place parts form a cycle that never descends into the value: ";
        assertEquals(prefix, failure.getMessage().substring(0, prefix.length()));
        return failure.getMessage().substring(prefix.length());
    }
}
