package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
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
import re.neotamia.schema.validate.Severity;
import re.neotamia.schema.validate.ValidationReport;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * Required keys (US1 scenarios 1 and 2, FR-001; data-model.md {@code ObjectSchema.required}; report-format {@code missing-key}).
 */
class RequiredKeysTest {

    private static ObjectSchema server() {
        return Schemas.object().property("host", Schemas.string()).property("port", Schemas.integer()).required("host", "port").build();
    }

    @Test
    void reportsAMissingRequiredKeyAtTheObject() {
        final ValidationReport report = Validator.of(SchemaDocument.of(server())).validate(Map.of("host", "a"));

        assertEquals(1, report.anomalies().size(), report.format());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Category.MISSING_KEY, anomaly.category());
        assertEquals("$", anomaly.path().toString());
        assertEquals("port", anomaly.expected());
        assertEquals("object (1 entry)", anomaly.found());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("Missing key \"port\".", anomaly.message());
        assertEquals("missing-key", Category.MISSING_KEY.code());
        assertEquals(Severity.ERROR, Category.MISSING_KEY.defaultSeverity());
    }

    @Test
    void anEmptyObjectPassesWithoutARequiredKey() {
        final SchemaDocument document = SchemaDocument.of(Schemas.object().property("host", Schemas.string()).build());

        assertTrue(Validator.of(document).validate(Map.of()).isSuccess(), "as in spec 001");
    }

    @Test
    void aPresentNullIsAMissingValueNeverAMissingKey() {
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("host", "a");
        value.put("port", null);
        final ValidationReport report = Validator.of(SchemaDocument.of(server())).validate(value);

        assertEquals(List.of("$.port missing-value"), render(report));
    }

    @Test
    void reportsTheMissingKeysInTheOrderOfRequiredBeforeTheChildren() {
        final ObjectSchema schema = Schemas.object().property("a", Schemas.string()).property("b", Schemas.string()).property("c", Schemas.integer())
                .required("c", "a").required("b").build();
        final ValidationReport report = Validator.of(SchemaDocument.of(schema)).validate(Map.of("x", 1));

        assertEquals(List.of("$ missing-key c", "$ missing-key a", "$ missing-key b", "$.x unknown-key one of: a, b, c"), renderExpected(report),
                "the missing keys in the order of required, own keywords of the object, then its children");
    }

    @Test
    void requiresAnUndeclaredKeyOfAnOpenOrTypedObject() {
        final ObjectSchema open = Schemas.object().open().required("mode").build();
        final ObjectSchema typed = Schemas.object().additional(Schemas.integer().build()).required("mode").build();

        assertEquals(List.of("$ missing-key"), render(Validator.of(SchemaDocument.of(open)).validate(Map.of())));
        assertTrue(Validator.of(SchemaDocument.of(open)).validate(Map.of("mode", "x")).isSuccess());
        assertEquals(List.of("$.mode wrong-type"), render(Validator.of(SchemaDocument.of(typed)).validate(Map.of("mode", "x"))));
    }

    @Test
    void ignoresAValueThatIsNotAnObject() {
        assertEquals(List.of("$ wrong-type"), render(Validator.of(SchemaDocument.of(server())).validate(List.of())), "no cascade after wrong-type");
    }

    @Test
    void findsTheRequiredKeysAmongTheTextKeysOfAnyMap() {
        final Map<Object, Object> value = new LinkedHashMap<>();
        value.put(1, "host");
        value.put("host", "a");
        final ValidationReport report = Validator.of(SchemaDocument.of(server())).validate(value);

        assertEquals(List.of("$ missing-key", "$ wrong-type"), render(report), "a non-text key is not a key of JSON, and keeps the place of its entry");
    }

    @Test
    void findsARequiredKeyHeldByAnotherInstanceOfItsText() {
        // An IdentityHashMap finds a key by its instance: a lookup of "host" would miss the key new String("host").
        final Map<Object, Object> value = new IdentityHashMap<>();
        value.put(new String("host"), "a");
        value.put(new String("port"), 1);

        assertTrue(Validator.of(SchemaDocument.of(server())).validate(value).isSuccess(), "every required key is present");
        value.remove(value.keySet().stream().filter("port"::equals).findFirst().orElseThrow());
        assertEquals(List.of("$ missing-key"), render(Validator.of(SchemaDocument.of(server())).validate(value)));
    }

    @Test
    void aRequiredPropertyIsAPropertyThatIsRequired() {
        final ObjectSchema shortcut = Schemas.object().requiredProperty("host", Schemas.string()).requiredProperty("port", Schemas.integer()).build();
        final ObjectSchema longhand = Schemas.object().property("host", Schemas.string()).property("port", Schemas.integer()).required("host", "port").build();

        assertEquals(longhand, shortcut);
        assertEquals(longhand.hashCode(), shortcut.hashCode());
        assertEquals(List.of("host", "port"), List.copyOf(shortcut.required()));
        assertEquals(shortcut, shortcut.toBuilder().build(), "toBuilder keeps the required keys");
        assertNotEquals(longhand, Schemas.object().property("host", Schemas.string()).property("port", Schemas.integer()).required("port", "host").build(),
                "the order of required is part of the model: it is written");
        assertNotEquals(longhand, Schemas.object().property("host", Schemas.string()).property("port", Schemas.integer()).build());
        assertTrue(shortcut.toString().contains("required=[host, port]"), shortcut.toString());
        assertThrows(UnsupportedOperationException.class, () -> shortcut.required().add("x"), "unmodifiable");
        assertEquals(List.of(), List.copyOf(Schemas.object().build().required()), "no required key by default");
        assertEquals(shortcut, Schemas.object().requiredProperty("host", Schemas.string().build()).requiredProperty("port", Schemas.integer().build()).build(),
                "a built shape or its builder");
    }

    @Test
    void buildsARequiredPropertyFromABuilderWithItsLocation() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().requiredProperty("name", Schemas.string().minLength(-1)).build());

        assertEquals("properties.name.minLength", failure.location());
        assertEquals(List.of("name"), List.copyOf(Schemas.object().requiredProperty("name", Schemas.string()).build().required()));
    }

    @Test
    void refusesAKeyRequiredTwice() {
        final InvalidSchemaException twice = assertThrows(InvalidSchemaException.class, () -> Schemas.object().open().required("a").required("b", "a").build());

        assertEquals("required", twice.location());
        assertTrue(twice.getMessage().contains("`a`"), twice.getMessage());
        assertThrows(InvalidSchemaException.class, () -> Schemas.object().requiredProperty("a", Schemas.string()).required("a").build(),
                "a required property and the same key in required");
        assertThrows(InvalidSchemaException.class, () -> Schemas.object().open().required("a", "a").build());
    }

    @Test
    void refusesARequiredKeyThatAClosedObjectForbids() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().property("host", Schemas.string()).required("host", "port").build());

        assertEquals("required", failure.location());
        assertTrue(failure.getMessage().contains("`port`"), failure.getMessage());
        final InvalidSchemaException nested = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("Server", Schemas.object().required("port")).root(Schemas.ref("Server")).build());
        assertEquals("definitions.Server.required", nested.location(), "located in the model");
        final InvalidSchemaException inProperty = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().open().property("inner", Schemas.object().required("x")).build());
        assertEquals("properties.inner.required", inProperty.location());

        assertDoesNotThrow(() -> Schemas.object().allowExtra("$schema").required("$schema").build(), "an extra name may be required");
        assertDoesNotThrow(() -> Schemas.object().open().required("port").build(), "an open object may require any key");
        assertDoesNotThrow(() -> Schemas.object().additional(Schemas.string().build()).required("port").build(), "and so may a typed one");
    }

    @Test
    void refusesANullName() {
        assertThrows(NullPointerException.class, () -> Schemas.object().required((String[]) null));
        assertThrows(NullPointerException.class, () -> Schemas.object().required("a", null));
        assertThrows(NullPointerException.class, () -> Schemas.object().requiredProperty(null, Schemas.string()));
        assertThrows(NullPointerException.class, () -> Schemas.object().requiredProperty("a", (Schema) null));
        assertThrows(NullPointerException.class, () -> Schemas.object().requiredProperty("a", (SchemaBuilder<?, ?>) null));
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheRequiredKeysAsTheirGolden(Dialect dialect) {
        final String suffix = dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12";

        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.requiredKeys()), "required-keys." + suffix + ".json");
    }

    private static List<String> render(ValidationReport report) {
        final List<String> rendered = new ArrayList<>();
        report.anomalies().forEach(anomaly -> rendered.add(anomaly.path() + " " + anomaly.category().code()));
        return rendered;
    }

    private static List<String> renderExpected(ValidationReport report) {
        final List<String> rendered = new ArrayList<>();
        report.anomalies().forEach(anomaly -> rendered.add(anomaly.path() + " " + anomaly.category().code() + " " + anomaly.expected()));
        return rendered;
    }
}
