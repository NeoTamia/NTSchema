package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.validate.ValidationReport;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The number of properties of an object (US1 scenario 5, FR-002; data-model.md {@code ObjectSchema.minProperties}, {@code ObjectSchema.maxProperties}).
 */
class PropertyCountsTest {

    @Test
    void reportsAnObjectOutOfItsBounds() {
        final Validator validator = Validator.of(SchemaDocument.of(Schemas.object().open().minProperties(1).maxProperties(2).build()));

        assertEquals(List.of("$ invalid-size size >= 1 object (0 entries)"), render(validator.validate(Map.of())));
        assertEquals(List.of("$ invalid-size size <= 2 object (3 entries)"), render(validator.validate(Map.of("a", 1, "b", 2, "c", 3))));
        assertTrue(validator.validate(Map.of("a", 1)).isSuccess());
        assertTrue(validator.validate(Map.of("a", 1, "b", 2)).isSuccess());
    }

    @Test
    void countsTheSizeBeforeTheMissingKeysAndTheChildren() {
        final ObjectSchema schema = Schemas.object().property("a", Schemas.integer()).required("a").minProperties(2).allowExtra("b").build();

        assertEquals(List.of("$ invalid-size size >= 2 object (1 entry)", "$ missing-key a object (1 entry)", "$.b wrong-type text 1"),
                render(Validator.of(SchemaDocument.of(Schemas.object().open().property("b", Schemas.string()).required("a").minProperties(2).build()))
                        .validate(Map.of("b", 1))),
                "the size, then the missing keys: own keywords in the order of report-format, then the children");
        assertTrue(Validator.of(SchemaDocument.of(schema)).validate(Map.of("a", 1, "b", 2)).isSuccess());
    }

    @Test
    void keepsTheBoundsInTheModel() {
        final ObjectSchema schema = Schemas.object().open().minProperties(1).maxProperties(3).build();

        assertEquals(OptionalInt.of(1), schema.minProperties());
        assertEquals(OptionalInt.of(3), schema.maxProperties());
        assertEquals(OptionalInt.empty(), Schemas.object().build().minProperties(), "no bound by default");
        assertEquals(OptionalInt.empty(), Schemas.object().build().maxProperties());
        assertEquals(schema, schema.toBuilder().build());
        assertEquals(schema.hashCode(), schema.toBuilder().build().hashCode());
        assertNotEquals(schema, Schemas.object().open().minProperties(1).build());
        assertNotEquals(schema, Schemas.object().open().minProperties(0).maxProperties(3).build());
        assertTrue(schema.toString().contains("minProperties=OptionalInt[1], maxProperties=OptionalInt[3]"), schema.toString());
        assertEquals(OptionalInt.of(2), Schemas.object().open().minProperties(1).minProperties(2).build().minProperties(), "the last call wins");
    }

    @Test
    void refusesAnEmptyOrNegativeInterval() {
        final InvalidSchemaException empty = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().open().minProperties(3).maxProperties(2).build());

        assertEquals("minProperties", empty.location());
        assertTrue(empty.getMessage().contains("(3)") && empty.getMessage().contains("(2)"), empty.getMessage());
        assertEquals("minProperties", assertThrows(InvalidSchemaException.class, () -> Schemas.object().open().minProperties(-1).build()).location());
        assertEquals("maxProperties", assertThrows(InvalidSchemaException.class, () -> Schemas.object().open().maxProperties(-1).build()).location());
        Schemas.object().open().minProperties(2).maxProperties(2).build();
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheBoundsAsTheirGolden(Dialect dialect) {
        final String suffix = dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12";

        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.propertyCounts()), "property-counts." + suffix + ".json");
    }

    private static List<String> render(ValidationReport report) {
        final List<String> rendered = new ArrayList<>();
        report.anomalies()
                .forEach(anomaly -> rendered.add(anomaly.path() + " " + anomaly.category().code() + " " + anomaly.expected() + " " + anomaly.found()));
        return rendered;
    }
}
