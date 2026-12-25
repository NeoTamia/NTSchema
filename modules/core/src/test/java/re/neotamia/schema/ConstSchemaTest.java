package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.ValidationReport;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The constant shape (research.md R3; data-model.md {@code ConstSchema.value}; US4 scenario 6 shares it): one JSON value, compared with the JSON equality.
 */
class ConstSchemaTest {

    @Test
    void reportsAnotherValueAsNotInTheEnumeration() {
        final ValidationReport report = validate(Schemas.constant("v2"), "v3");

        assertEquals(1, report.anomalies().size(), report.format());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Category.NOT_IN_ENUM, anomaly.category());
        assertEquals("$", anomaly.path().toString());
        assertEquals("\"v2\"", anomaly.expected());
        assertEquals("\"v3\"", anomaly.found());
        assertEquals("Expected \"v2\", found \"v3\".", anomaly.message(), "no suggestion: the constant is the only value");
        assertTrue(validate(Schemas.constant("v2"), "v2").isSuccess());
    }

    @Test
    void comparesNumbersByValue() {
        assertTrue(validate(Schemas.constant(1), 1.0).isSuccess(), "1 equals 1.0");
        assertTrue(validate(Schemas.constant(1.0), 1L).isSuccess());
        assertTrue(validate(Schemas.constant(new BigDecimal("2.50")), 2.5).isSuccess());
        assertEquals("1", validate(Schemas.constant(1), 2).anomalies().getFirst().expected());
    }

    @Test
    void comparesAContainerByJsonEquality() {
        final Map<String, Object> point = new LinkedHashMap<>();
        point.put("x", 1);
        point.put("y", List.of(true, "a"));
        final Map<String, Object> reordered = new LinkedHashMap<>();
        reordered.put("y", List.of(true, "a"));
        reordered.put("x", 1.0);

        assertTrue(validate(Schemas.constant(point), reordered).isSuccess(), "whatever the order of the keys");
        final Anomaly anomaly = validate(Schemas.constant(point), Map.of("x", 1)).anomalies().getFirst();
        assertEquals(Category.NOT_IN_ENUM, anomaly.category());
        assertEquals("object (2 entries)", anomaly.expected());
        assertEquals("object (1 entry)", anomaly.found());
        assertEquals(Category.NOT_IN_ENUM, validate(Schemas.constant("v2"), List.of("v2")).anomalies().getFirst().category(),
                "a container against a scalar constant is another value, not another type");
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        assertEquals(Category.NOT_IN_ENUM, validate(Schemas.constant(List.of(List.of())), cyclic).anomalies().getFirst().category(),
                "a cyclic value terminates the comparison");
    }

    @Test
    void reportsNullAsAMissingValue() {
        final Anomaly anomaly = validate(Schemas.constant("v2"), null).anomalies().getFirst();

        assertEquals(Category.MISSING_VALUE, anomaly.category());
        assertEquals("\"v2\"", anomaly.expected());
    }

    @Test
    void refusesNullAndANullableConstant() {
        final InvalidSchemaException none = assertThrows(InvalidSchemaException.class, () -> Schemas.constant(null).build());
        assertEquals("const", none.location());
        assertEquals("const: a constant is a JSON value other than null: nul() is the shape of null", none.getMessage());

        final InvalidSchemaException nullable = assertThrows(InvalidSchemaException.class, () -> Schemas.constant("v2").nullable(true).build());
        assertEquals("nullable", nullable.location());
        assertEquals("nullable: a constant does not accept null: enumOf(value).nullable(true) accepts the value and null", nullable.getMessage());

        assertEquals("const", assertThrows(InvalidSchemaException.class, () -> Schemas.constant(new Object()).build()).location(),
                "a value outside the generic model");
    }

    @Test
    void keepsADeepCopyOfTheValue() {
        final List<Object> value = new ArrayList<>(List.of("a"));
        final ConstSchema schema = Schemas.constant(value).build();
        value.add("b");

        assertEquals(List.of("a"), schema.value(), "the value is copied when the shape is built");
        assertThrows(UnsupportedOperationException.class, () -> ((List<?>) schema.value()).clear(), "and unmodifiable");
        assertTrue(schema.equals(schema));
        assertEquals(schema, schema.toBuilder().build());
        assertEquals(schema.hashCode(), Schemas.constant(List.of("a")).build().hashCode());
        assertNotEquals(schema, Schemas.constant(List.of("b")).build());
        assertNotEquals(schema, Schemas.constant(List.of("a")).title("A").build());
        assertNotEquals(schema, Schemas.constant(List.of("a")).not(Schemas.nul()).build());
        assertEquals(Schemas.constant(1).build(), Schemas.constant(1L).build(), "the equality of the model: 1 and 1L are written the same way");
        assertNotEquals(schema, (Object) "a");
        assertTrue(schema.toString().startsWith("ConstSchema{"), schema.toString());
        assertEquals(false, schema.nullable());
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheConstGolden(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.constant()),
                "const." + (dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12") + ".json");
    }

    private static ValidationReport validate(ConstSchema.Builder schema, Object value) {
        return Validator.of(SchemaDocument.of(schema.build())).validate(value);
    }
}
