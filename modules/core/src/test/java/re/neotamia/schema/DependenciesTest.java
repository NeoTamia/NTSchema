package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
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
 * Dependencies between keys (US1 scenarios 3, 4 and 6, FR-002; data-model.md {@code ObjectSchema.dependentRequired}, {@code ObjectSchema.dependentSchemas}):
 * the keys a key requires, and the shape of the whole object a key requires, evaluated in its own frame and merged in data order (research.md R9).
 */
class DependenciesTest {

    @Test
    void reportsAKeyRequiredByAnother() {
        final ObjectSchema schema = Schemas.object().property("ssl", Schemas.bool()).property("certificate", Schemas.string())
                .dependentRequired("ssl", "certificate").build();
        final ValidationReport report = Validator.of(SchemaDocument.of(schema)).validate(Map.of("ssl", true));

        assertEquals(1, report.anomalies().size(), report.format());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Category.MISSING_KEY, anomaly.category());
        assertEquals("$", anomaly.path().toString());
        assertEquals("certificate (required by ssl)", anomaly.expected());
        assertEquals("object (1 entry)", anomaly.found());
        assertEquals("Missing key \"certificate\", required by \"ssl\".", anomaly.message());
        assertTrue(Validator.of(SchemaDocument.of(schema)).validate(Map.of("certificate", "c")).isSuccess(), "no trigger, no requirement");
        assertTrue(Validator.of(SchemaDocument.of(schema)).validate(Map.of()).isSuccess());
    }

    @Test
    void namesTheEmptyKeyThatRequiresAnother() {
        final ValidationReport report = Validator.of(SchemaDocument.of(Schemas.object().open().dependentRequired("", "x").build())).validate(Map.of("", 1));

        assertEquals(1, report.anomalies().size(), report.format());
        assertEquals("x (required by )", report.anomalies().getFirst().expected(), "the empty key is a key of JSON, and a trigger like any other");
        assertEquals("Missing key \"x\", required by \"\".", report.anomalies().getFirst().message());
        assertEquals("Missing key \"x\".",
                Validator.of(SchemaDocument.of(Schemas.object().open().required("x").build())).validate(Map.of()).anomalies().getFirst().message(),
                "a key the object requires itself names no trigger");
    }

    @Test
    void reportsTheMissingKeysOfTheDependenciesInDeclarationOrderAfterRequired() {
        final ObjectSchema schema = Schemas.object().open().required("id").dependentRequired("b", "y", "x").dependentRequired("a", "z").build();
        final ValidationReport report = Validator.of(SchemaDocument.of(schema)).validate(Map.of("a", 1, "b", 2));

        assertEquals(List.of("$ missing-key id", "$ missing-key y (required by b)", "$ missing-key x (required by b)", "$ missing-key z (required by a)"),
                renderExpected(report));
    }

    @Test
    void reportsTheAnomaliesOfADependentShapeAtTheirPaths() {
        final ObjectSchema schema = Schemas.object().property("port", Schemas.integer()).property("proxy", Schemas.string())
                .dependentSchema("proxy", Schemas.object().open().property("port", Schemas.integer().minimum(1024)).required("port")).build();
        final Validator validator = Validator.of(SchemaDocument.of(schema));

        assertEquals(List.of("$.port out-of-range"), render(validator.validate(Map.of("proxy", "p", "port", 80))));
        assertEquals(List.of("$ missing-key"), render(validator.validate(Map.of("proxy", "p"))));
        assertTrue(validator.validate(Map.of("port", 80)).isSuccess(), "the shape applies only when its key is present");
    }

    @Test
    void mergesTheOwnKeywordsAndTheDependentShapesInDataOrderWithoutDuplicates() {
        final ObjectSchema schema = Schemas.object().property("a", Schemas.integer()).property("b", Schemas.string()).dependentRequired("a", "c")
                .allowExtra("c")
                .dependentSchema("a",
                        Schemas.object().open().property("a", Schemas.integer().minimum(10)).property("b", Schemas.string().minLength(3)).required("d"))
                .build();
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("a", 5);
        value.put("b", 1);
        final ValidationReport report = Validator.of(SchemaDocument.of(schema)).validate(value);

        assertEquals(List.of("$ missing-key c (required by a)", "$ missing-key d", "$.a out-of-range >= 10", "$.b wrong-type text"), renderExpected(report),
                "the value before its children, own keywords before the part at one place, and the wrong-type both shapes give at $.b once");
    }

    @Test
    void appliesBothKindsOfOneKey() {
        final ObjectSchema schema = Schemas.object().open().dependentRequired("proxy", "port")
                .dependentSchema("proxy", Schemas.object().open().property("proxy", Schemas.string().minLength(2))).build();

        assertEquals(List.of("$ missing-key", "$.proxy invalid-length"), render(Validator.of(SchemaDocument.of(schema)).validate(Map.of("proxy", "p"))));
    }

    @Test
    void evaluatesNestedDependentShapesInDataOrder() {
        final ObjectSchema inner = Schemas.object().open().property("b", Schemas.integer())
                .dependentSchema("b", Schemas.object().open().property("a", Schemas.string().minLength(2))).build();
        final ObjectSchema schema = Schemas.object().open().property("a", Schemas.string()).dependentSchema("a", inner).build();
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("a", "x");
        value.put("b", "y");
        final ValidationReport report = Validator.of(SchemaDocument.of(Schemas.list(schema).build())).validate(List.of(value));

        assertEquals(List.of("$[0].a invalid-length", "$[0].b wrong-type"), render(report),
                "the anomaly of the nested part at $.a comes before the one of its object at $.b: the data order, whatever the depth of the part");
        final Map<String, Object> reversed = new LinkedHashMap<>();
        reversed.put("b", "y");
        reversed.put("a", "x");
        assertEquals(List.of("$[0].b wrong-type", "$[0].a invalid-length"),
                render(Validator.of(SchemaDocument.of(Schemas.list(schema).build())).validate(List.of(reversed))),
                "the order of the data, not the order of the model");
    }

    @Test
    void reportsEachOccurrenceOfASharedContainerWhoseDependentShapeFails() {
        final ObjectSchema schema = Schemas.object().open().dependentSchema("a", Schemas.object().open().required("b")).build();
        final Map<String, Object> shared = Map.of("a", 1);
        final Validator validator = Validator.of(SchemaDocument.of(Schemas.list(schema).build()));

        assertEquals(List.of("$[0] missing-key", "$[1] missing-key"), render(validator.validate(List.of(shared, shared))),
                "a container is remembered clean only once its parts pass");
        final Map<String, Object> clean = Map.of("a", 1, "b", 2);
        assertTrue(validator.validate(List.of(clean, clean, clean)).isSuccess());
    }

    @Test
    void validatesARecursiveModelWithOneBadLeafInLinearTime() {
        // Each level checks its child against A twice, through the property of the object and through the property of the
        // dependent shape: only clean results are cached, so without the memo of the finished checks one bad leaf forty
        // levels down costs 2^40 checks.
        final SchemaDocument document = SchemaDocument.builder()
                .define("A", Schemas.object().property("c", Schemas.ref("A")).dependentSchema("c", Schemas.object().open().property("c", Schemas.ref("A"))))
                .root(Schemas.ref("A")).build();
        Object value = 1;
        final StringBuilder path = new StringBuilder("$");
        for (int level = 0; level < 40; level++) {
            value = Map.of("c", value);
            path.append(".c");
        }
        final Object data = value;

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> Validator.of(document).validate(data));
        assertEquals(List.of(path + " wrong-type"), render(report), "the leaf once, as the merge keeps identical anomalies once");
    }

    @Test
    void validatesDeepDataUnderAJoinAsFastAsWithoutIt() {
        // Every failing list under the Join is remembered for a replay: an entry must cost a constant, never the depth
        // of the anomaly below it, and a replay must not recurse once per level.
        final Schema shape = Schemas.object().open().property("c", Schemas.ref("N")).build();
        final SchemaDocument joined = SchemaDocument.builder().define("N", Schemas.list(Schemas.ref("N")))
                .root(Schemas.object().open().property("c", Schemas.ref("N")).dependentSchema("c", shape)).build();
        final SchemaDocument alone = SchemaDocument.builder().define("N", Schemas.list(Schemas.ref("N")))
                .root(Schemas.object().open().property("c", Schemas.ref("N"))).build();
        Object leaf = "x";
        for (int level = 0; level < 100_000; level++) {
            leaf = List.of(leaf);
        }
        final Map<String, Object> data = Map.of("c", leaf);

        final ValidationReport expected = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> Validator.of(alone).validate(data));
        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> Validator.of(joined).validate(data),
                "under a Join, deep data costs what it costs without it: 100,000 levels took minutes when each entry copied its positions");
        assertEquals(1, report.anomalies().size());
        assertEquals(expected.anomalies().getFirst().path(), report.anomalies().getFirst().path(), "the bad leaf, once");
        assertEquals(100_001, report.anomalies().getFirst().path().segments().size());
    }

    @Test
    void replaysAFinishedCheckInItsPlaceInTheData() {
        final SchemaDocument withPart = SchemaDocument.builder().define("A", Schemas.object().open().property("c", Schemas.ref("A"))
                .property("d", Schemas.integer()).dependentSchema("c", Schemas.object().open().property("c", Schemas.ref("A")))).root(Schemas.ref("A")).build();
        final SchemaDocument alone = SchemaDocument.builder()
                .define("A", Schemas.object().open().property("c", Schemas.ref("A")).property("d", Schemas.integer())).root(Schemas.ref("A")).build();
        Object value = 1;
        for (int level = 0; level < 4; level++) {
            final Map<String, Object> object = new LinkedHashMap<>();
            object.put("c", value);
            object.put("d", "x");
            value = object;
        }

        final ValidationReport expected = Validator.of(alone).validate(value);
        assertEquals(List.of("$.c.c.c.c wrong-type", "$.c.c.c.d wrong-type", "$.c.c.d wrong-type", "$.c.d wrong-type", "$.d wrong-type"), render(expected));
        assertEquals(render(expected), render(Validator.of(withPart).validate(value)),
                "the replayed anomalies keep their place among the others: the report of the model without the dependent shape");
    }

    @Test
    void replaysTheFinishedCheckOfEveryKindOfContainer() {
        final Schema list = Schemas.list(Schemas.integer()).build();
        final Schema tuple = Schemas.tuple(Schemas.integer().build()).build();
        final Schema map = Schemas.map(Schemas.integer()).build();
        final ObjectSchema shared = Schemas.object().open().property("l", list).property("t", tuple).property("m", map).build();
        final ObjectSchema schema = Schemas.object().open().property("l", list).property("t", tuple).property("m", map).dependentSchema("l", shared).build();
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("l", List.of("x"));
        value.put("t", List.of("y"));
        value.put("m", Map.of("k", "z"));
        value.put("g", Map.of("k", List.of(LocalDate.EPOCH)));
        value.put("h", List.of(LocalDate.EPOCH));

        assertEquals(List.of("$.l[0] wrong-type", "$.t[0] wrong-type", "$.m.k wrong-type", "$.g.k[0] wrong-type", "$.h[0] wrong-type"),
                render(Validator.of(SchemaDocument.of(schema)).validate(value)),
                "each container is checked by the object, then replayed for its dependent shape: once each, in data order");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesAChainOfDependentShapesInLinearTime(Dialect dialect) {
        // Each shape is used once, so none is extracted; writing the shape of a key that has both kinds twice would make
        // a chain of forty levels cost 2^40 writes in draft-07.
        Schema next = Schemas.object().open().build();
        for (int level = 0; level < 40; level++) {
            next = Schemas.object().open().dependentRequired("k", "z").dependentSchema("k", next).build();
        }
        final SchemaDocument document = SchemaDocument.of(next);

        final String written = assertTimeoutPreemptively(Duration.ofSeconds(5), () -> SchemaWriter.of(dialect).toJson(document));
        assertEquals(40, written.split(dialect == Dialect.DRAFT_07 ? "\"dependencies\"" : "\"dependentSchemas\"", -1).length - 1, "one dependency per level");
    }

    @Test
    void mergesTheFramesOfManyDependentShapesInLinearTime() {
        final ObjectSchema.Builder builder = Schemas.object().open();
        final Map<String, Object> value = new LinkedHashMap<>();
        for (int index = 0; index < 5_000; index++) {
            builder.dependentSchema("k" + index, Schemas.string());
            value.put("k" + index, index);
        }
        final SchemaDocument document = SchemaDocument.of(builder.build());

        final ValidationReport report = assertTimeoutPreemptively(Duration.ofSeconds(2), () -> Validator.of(document).validate(value));
        assertEquals(List.of("$ wrong-type"), render(report), "five thousand parts refuse the object in one way: once");
    }

    @Test
    void reportsACycleOfTheDataThroughADependentShapeOnce() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("A",
                        Schemas.object().open().property("x", Schemas.ref("A")).dependentSchema("x", Schemas.object().open().property("x", Schemas.ref("A"))))
                .root(Schemas.ref("A")).build();
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("x", value);

        final ValidationReport report = Validator.of(document).validate(value);
        assertEquals(List.of("$.x cyclic-value"), render(report), "the object and its dependent shape meet the cycle at the same place: one anomaly (FR-056)");
    }

    @Test
    void reachesADependentShapeThroughAReference() {
        final SchemaDocument document = SchemaDocument.builder().define("Port", Schemas.object().open().property("port", Schemas.integer().minimum(1024)))
                .root(Schemas.object().open().dependentSchema("proxy", Schemas.ref("Port"))).build();

        assertEquals(List.of("$.port out-of-range"), render(Validator.of(document).validate(Map.of("proxy", "p", "port", 80))));
    }

    @Test
    void evaluatesNothingOfAValueThatIsNotAnObject() {
        final ObjectSchema schema = Schemas.object().open().dependentSchema("a", Schemas.object().open().required("b")).build();

        assertEquals(List.of("$ wrong-type"), render(Validator.of(SchemaDocument.of(schema)).validate("text")), "no cascade after wrong-type");
    }

    @Test
    void refusesAKeyRequiredByADependencyThatAClosedObjectForbids() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().property("ssl", Schemas.bool()).dependentRequired("ssl", "certificate").build());

        assertEquals("dependentRequired.ssl", failure.location());
        assertTrue(failure.getMessage().contains("`certificate`"), failure.getMessage());
        Schemas.object().property("ssl", Schemas.bool()).allowExtra("certificate").dependentRequired("ssl", "certificate").build();
        Schemas.object().property("ssl", Schemas.bool()).property("certificate", Schemas.string()).dependentRequired("ssl", "certificate").build();
        Schemas.object().open().dependentRequired("ssl", "certificate").build();
        Schemas.object().additional(Schemas.string().build()).dependentRequired("ssl", "certificate").build();
        Schemas.object().dependentRequired("ssl", "certificate").allowExtra("certificate").build();
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesAKeyThatRequiresNoKeyButAShapeAsItsShapeInDraft07(Dialect dialect) {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.object().open().dependentRequired("a").dependentSchema("a", Schemas.object().open().required("b")).build());
        final Map<String, Object> tree = SchemaWriter.of(dialect).toTree(document);

        if (dialect == Dialect.DRAFT_07) {
            assertEquals(Map.of("a", Map.of("type", "object", "required", List.of("b"))), tree.get("dependencies"), "no allOf around an empty required list");
        } else {
            assertEquals(Map.of("a", List.of()), tree.get("dependentRequired"));
            assertEquals(Map.of("a", Map.of("type", "object", "required", List.of("b"))), tree.get("dependentSchemas"));
        }
    }

    @Test
    void refusesAKeyListedTwiceInOneDependency() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().open().dependentRequired("ssl", "certificate").dependentRequired("ssl", "key", "certificate").build());

        assertEquals("dependentRequired.ssl", failure.location());
        assertTrue(failure.getMessage().contains("`certificate`"), failure.getMessage());
    }

    @Test
    void refusesTwoDependentShapesForOneKey() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> Schemas.object().open()
                .dependentSchema("ssl", Schemas.object().open()).dependentSchema("ssl", Schemas.object().open().required("x")).build());

        assertEquals("dependentSchemas.ssl", failure.location());
    }

    @Test
    void locatesTheErrorOfADependentShapeBuiltNow() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().open().dependentSchema("ssl", Schemas.object().required("x")).build());

        assertEquals("dependentSchemas.ssl.required", failure.location());
    }

    @Test
    void refusesACycleThroughADependentShape() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("A", Schemas.object().open().dependentSchema("x", Schemas.ref("A"))).root(Schemas.ref("A")).build(),
                "a dependent shape is evaluated on the same value: a cycle through it never descends into the value");

        assertEquals("definitions.A", failure.location());
        assertEquals("definitions.A: the in-place parts form a cycle that never descends into the value: [A] -> A, through definitions.A.dependentSchemas.x",
                failure.getMessage(), "the message names the in-place parts of the cycle");
        final InvalidSchemaException two = assertThrows(InvalidSchemaException.class, () -> SchemaDocument.builder()
                .define("A", Schemas.object().open().dependentSchema("x", Schemas.ref("B"))).define("B", Schemas.ref("A")).root(Schemas.ref("A")).build(),
                "through two definitions, one of them a plain reference");
        assertEquals("definitions.A: the in-place parts form a cycle that never descends into the value: [B, A] -> B, through definitions.B, "
                + "definitions.A.dependentSchemas.x", two.getMessage());
        final InvalidSchemaException second = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("C", Schemas.string())
                        .define("A", Schemas.object().open().dependentSchema("p", Schemas.ref("C")).dependentSchema("q", Schemas.ref("A")))
                        .root(Schemas.ref("A")).build());
        assertTrue(second.getMessage().endsWith("[A] -> A, through definitions.A.dependentSchemas.q"), "the edge the cycle follows: " + second.getMessage());
        final InvalidSchemaException references = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.builder().define("A", Schemas.ref("B")).define("B", Schemas.ref("A")).root(Schemas.ref("A")).build());
        assertEquals("definitions.A: the references form a cycle without a container: [B, A] -> B", references.getMessage(),
                "a cycle of references alone keeps the message of spec 001");
        SchemaDocument.builder().define("A", Schemas.object().open().property("x", Schemas.ref("A")).dependentSchema("x", Schemas.object().open()))
                .root(Schemas.ref("A")).build();
    }

    @Test
    void keepsTheDependenciesInTheModel() {
        final ObjectSchema schema = Schemas.object().open().dependentRequired("ssl", "certificate", "key").dependentRequired("empty")
                .dependentSchema("proxy", Schemas.object().open().required("port")).build();

        assertEquals(List.of("ssl", "empty"), List.copyOf(schema.dependentRequired().keySet()));
        assertEquals(List.of("certificate", "key"), List.copyOf(schema.dependentRequired().get("ssl")));
        assertEquals(List.of(), List.copyOf(schema.dependentRequired().get("empty")), "a key may require nothing, as the suite tests");
        assertEquals(List.of("proxy"), List.copyOf(schema.dependentSchemas().keySet()));
        assertEquals(schema, schema.toBuilder().build());
        assertEquals(schema.hashCode(), schema.toBuilder().build().hashCode());
        assertNotEquals(schema, Schemas.object().open().dependentRequired("ssl", "key", "certificate").dependentRequired("empty")
                .dependentSchema("proxy", Schemas.object().open().required("port")).build(), "the order of the required keys is written");
        assertNotEquals(schema, Schemas.object().open().dependentRequired("ssl", "certificate", "key").dependentRequired("empty").build());
        assertNotEquals(schema, Schemas.object().open().dependentRequired("tls", "certificate", "key").dependentRequired("empty")
                .dependentSchema("proxy", Schemas.object().open().required("port")).build(), "another key");
        assertTrue(schema.toString().contains("dependentRequired={ssl=[certificate, key], empty=[]}"), schema.toString());
        assertTrue(schema.toString().contains("dependentSchemas=[proxy]"), schema.toString());
        assertThrows(UnsupportedOperationException.class, () -> schema.dependentRequired().get("ssl").add("x"));
        assertThrows(UnsupportedOperationException.class, () -> schema.dependentSchemas().clear());
        assertThrows(NullPointerException.class, () -> Schemas.object().dependentRequired(null, "a"));
        assertThrows(NullPointerException.class, () -> Schemas.object().dependentRequired("a", (String[]) null));
        assertThrows(NullPointerException.class, () -> Schemas.object().dependentRequired("a", "b", null));
        assertThrows(NullPointerException.class, () -> Schemas.object().dependentSchema(null, Schemas.object().build()));
        assertThrows(NullPointerException.class, () -> Schemas.object().dependentSchema("a", (Schema) null));
        assertThrows(NullPointerException.class, () -> Schemas.object().dependentSchema("a", (SchemaBuilder<?, ?>) null));
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheTranslationOfItsDialect(Dialect dialect) {
        final String suffix = dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12";

        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.dependencies()), "dependencies." + suffix + ".json");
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
