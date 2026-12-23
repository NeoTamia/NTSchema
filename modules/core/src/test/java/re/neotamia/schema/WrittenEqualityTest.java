package re.neotamia.schema;

import org.junit.jupiter.api.Test;
import re.neotamia.schema.write.SchemaWriter;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * The structural equality follows the written JSON: two models are {@code equals}, with the same hash code, exactly when the writer gives them the same text
 * (contracts/java-api.md "Shapes"). Numbers compare by value whatever their Java type or scale, and every ordered collection compares in its order.
 */
class WrittenEqualityTest {

    private static final SchemaWriter WRITER = SchemaWriter.draft07();

    @Test
    void comparesTheDecimalBoundsByValue() {
        assertSameJson(Schemas.number().minimum(1.0).build(), Schemas.number().minimum(BigDecimal.ONE).build(), "1.0 and BigDecimal.ONE");
        assertSameJson(Schemas.number().maximum(new BigDecimal("2.50")).build(), Schemas.number().maximum(2.5).build(), "a trailing zero");
        assertSameJson(Schemas.number().exclusiveMinimum(new BigDecimal("1E+1")).build(), Schemas.number().exclusiveMinimum(10).build(), "an exponent");
        assertSameJson(Schemas.number().exclusiveMaximum(new BigDecimal("0.0")).build(), Schemas.number().exclusiveMaximum(BigDecimal.ZERO).build(), "zero");
        assertSameJson(Schemas.number().multipleOf(new BigDecimal("0.50")).build(), Schemas.number().multipleOf(0.5).build(), "a multiple");

        assertDifferentJson(Schemas.number().minimum(1.0).build(), Schemas.number().minimum(1.5).build(), "another value");
        assertDifferentJson(Schemas.number().multipleOf(1.0).build(), Schemas.number().build(), "a bound against none");
    }

    @Test
    void comparesTheValuesOfTheMetadataByValue() {
        assertSameJson(Schemas.integer().defaultValue(1).build(), Schemas.integer().defaultValue(1L).build(), "an Integer and a Long default");
        assertSameJson(Schemas.any().defaultValue(BigInteger.TWO).build(), Schemas.any().defaultValue(new BigDecimal("2.00")).build(),
                "a BigInteger and a scale");
        assertSameJson(Schemas.any().examples(1, List.of(2.0f)).build(), Schemas.any().examples(1L, List.of(2L)).build(), "examples, nested");
        assertSameJson(Schemas.any().extension("x-size", 3).build(), Schemas.any().extension("x-size", (short) 3).build(), "an extension");
        assertSameJson(Schemas.any().defaultValue(null).build(), Schemas.any().defaultValue(null).build(), "a null default");

        assertDifferentJson(Schemas.any().defaultValue(1).build(), Schemas.any().defaultValue("1").build(), "a number and a text");
        assertDifferentJson(Schemas.any().defaultValue(null).build(), Schemas.any().build(), "a null default and no default");
    }

    @Test
    void comparesTheObjectsOfAValueInTheirOrder() {
        final Map<String, Object> ab = new LinkedHashMap<>();
        ab.put("a", 1);
        ab.put("b", 2);
        final Map<String, Object> ba = new LinkedHashMap<>();
        ba.put("b", 2L);
        ba.put("a", 1L);
        final Map<String, Object> abAgain = new LinkedHashMap<>();
        abAgain.put("a", 1.0);
        abAgain.put("b", BigInteger.TWO);
        final Map<String, Object> ac = new LinkedHashMap<>();
        ac.put("a", 1);
        ac.put("c", 2);

        assertSameJson(Schemas.any().defaultValue(ab).build(), Schemas.any().defaultValue(abAgain).build(), "the same entries in the same order");
        assertDifferentJson(Schemas.any().defaultValue(ab).build(), Schemas.any().defaultValue(ba).build(), "the same entries in another order");
        assertDifferentJson(Schemas.any().defaultValue(ab).build(), Schemas.any().defaultValue(ac).build(), "another key");
        assertDifferentJson(Schemas.any().defaultValue(ab).build(), Schemas.any().defaultValue(Map.of("a", 1)).build(), "another size");
        assertDifferentJson(Schemas.any().examples(List.of(1, 2)).build(), Schemas.any().examples(List.of(1)).build(), "a shorter list");
        assertDifferentJson(Schemas.any().extension("x-a", 1).extension("x-b", 2).build(), Schemas.any().extension("x-b", 2).extension("x-a", 1).build(),
                "the extensions in another order");
    }

    @Test
    void comparesTheValuesOfAnEnumerationByValue() {
        assertSameJson(Schemas.enumOf(1).build(), Schemas.enumOf(1L).build(), "an Integer and a Long");
        assertSameJson(Schemas.enumOf(1.5, "a").build(), Schemas.enumOf(new BigDecimal("1.50"), "a").build(), "a decimal and its scale");

        assertDifferentJson(Schemas.enumOf(1, 2).build(), Schemas.enumOf(2, 1).build(), "the values in another order");
    }

    @Test
    void comparesThePropertiesAndTheExtraNamesInTheirOrder() {
        assertSameJson(Schemas.object().property("a", Schemas.string()).property("b", Schemas.integer()).build(),
                Schemas.object().property("a", Schemas.string()).property("b", Schemas.integer()).build(), "the same properties in the same order");
        assertDifferentJson(Schemas.object().property("a", Schemas.string()).property("b", Schemas.integer()).build(),
                Schemas.object().property("b", Schemas.integer()).property("a", Schemas.string()).build(), "the same properties in another order");
        assertDifferentJson(Schemas.object().property("a", Schemas.string()).build(),
                Schemas.object().property("a", Schemas.string()).property("b", Schemas.integer()).build(), "one property more");
        assertDifferentJson(Schemas.object().allowExtra("$schema", "$id").build(), Schemas.object().allowExtra("$id", "$schema").build(),
                "the extra names in another order");
    }

    @Test
    void comparesTheDefinitionsInTheirOrder() {
        final SchemaDocument first = SchemaDocument.builder().define("A", Schemas.string()).define("B", Schemas.integer()).root(Schemas.any()).build();
        final SchemaDocument same = SchemaDocument.builder().define("A", Schemas.string()).define("B", Schemas.integer()).root(Schemas.any()).build();
        final SchemaDocument reordered = SchemaDocument.builder().define("B", Schemas.integer()).define("A", Schemas.string()).root(Schemas.any()).build();

        assertEquals(WRITER.toJson(first), WRITER.toJson(same));
        assertEquals(first, same, "the same definitions in the same order");
        assertEquals(first.hashCode(), same.hashCode(), "and the same hash code");
        assertNotEquals(WRITER.toJson(first), WRITER.toJson(reordered));
        assertNotEquals(first, reordered, "the same definitions in another order write another document");
    }

    private static void assertSameJson(Schema left, Schema right, String what) {
        assertEquals(WRITER.toJson(SchemaDocument.of(left)), WRITER.toJson(SchemaDocument.of(right)), what + ": the premise, the same JSON");
        assertEquals(left, right, what + ": equal");
        assertEquals(left.hashCode(), right.hashCode(), what + ": with the same hash code");
    }

    private static void assertDifferentJson(Schema left, Schema right, String what) {
        assertNotEquals(WRITER.toJson(SchemaDocument.of(left)), WRITER.toJson(SchemaDocument.of(right)), what + ": the premise, another JSON");
        assertNotEquals(left, right, what + ": not equal");
    }
}
