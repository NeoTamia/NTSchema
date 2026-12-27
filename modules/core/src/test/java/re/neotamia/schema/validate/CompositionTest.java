package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.InvalidSchemaException;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaBuilder;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The validation of the logic (US2 scenarios 1 to 6 and 9; FR-051 to FR-053, FR-056; report-format "Order of one validation", "Identical anomalies", "Not
 * reported"): what is reported, what is held, in which order, and what is never reported.
 */
class CompositionTest {

    @Test
    void holdsEachAlternativeWhenNoneMatches() {
        final ValidationReport report = validate(CoverageModels.composition(), map("icon", 42));

        assertEquals(1, report.anomalies().size(), report.format());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Category.NO_ALTERNATIVE_MATCHES, anomaly.category());
        assertEquals("$.icon", anomaly.path().toString());
        assertEquals("any of 2 alternatives", anomaly.expected());
        assertEquals("42", anomaly.found());
        assertEquals(Severity.ERROR, anomaly.severity());
        assertEquals("""
                ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
                  anyOf alternative 0:
                    ERROR $.icon [wrong-type] Expected text, found 42.
                  anyOf alternative 1:
                    ERROR $.icon [wrong-type] Expected object, found 42.
                """, report.format(), "each alternative holds what a validation against it alone gives, with full paths");
    }

    @Test
    void namesTheAlternativesOfOneOfThatMatchTogether() {
        final ValidationReport report = validate(CoverageModels.composition(), map("id", "ab"));

        assertEquals("""
                ERROR $.id [several-alternatives-match] Several alternatives match: 0 and 1.
                  oneOf alternative 0:
                  oneOf alternative 1:
                """, report.format());
        assertEquals("exactly one of 2 alternatives", report.anomalies().getFirst().expected());
        assertEquals("\"ab\"", report.anomalies().getFirst().found());
        assertEquals("""
                ERROR $.id [no-alternative-matches] No alternative matches: 2 tried.
                  oneOf alternative 0:
                    ERROR $.id [invalid-length] Expected length <= 4, found "ABCDEFG".
                  oneOf alternative 1:
                    ERROR $.id [pattern-mismatch] Expected match for ^[a-z]+$, found "ABCDEFG".
                """, validate(CoverageModels.composition(), map("id", "ABCDEFG")).format());
        assertEquals("exactly one of 2 alternatives", validate(CoverageModels.composition(), map("id", "ABCDEFG")).anomalies().getFirst().expected());
        assertTrue(validate(CoverageModels.composition(), map("id", "abcdef")).isSuccess(), "exactly one matches");
        final SchemaDocument three = SchemaDocument.of(Schemas.any().oneOf(Schemas.integer(), Schemas.number(), Schemas.integer().minimum(0)).build());
        assertEquals("Several alternatives match: 0, 1 and 2.", validate(three, 5).anomalies().getFirst().message());
    }

    @Test
    void reportsTheMembersOfAllOfAtTheirPathsInDataOrder() {
        final Map<String, Object> limits = new LinkedHashMap<>();
        limits.put("max", 200);
        limits.put("min", -1);
        final ValidationReport report = validate(CoverageModels.composition(), map("limits", limits));

        assertEquals(List.of("$.limits.max out-of-range <= 100", "$.limits.min out-of-range >= 0"), lines(report),
                "as if they were one shape: the data order, not the order of the members");
    }

    @Test
    void keepsAnIdenticalAnomalyOfTwoPartsOnce() {
        final ValidationReport report = validate(CoverageModels.composition(), map("limits", map("min", "x")));

        assertEquals(List.of("$.limits.min wrong-type integer"), lines(report), "the own property and the first member refuse the same value the same way");
    }

    @Test
    void keepsOnceTwoIdenticalCompositionAnomaliesOfDistinctShapes() {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.any().allOf(Schemas.any().anyOf(Schemas.string(), Schemas.object().property("a", Schemas.list(Schemas.integer()))),
                        Schemas.any().anyOf(Schemas.string(), Schemas.object().property("a", Schemas.list(Schemas.integer())))).build());

        final ValidationReport report = validate(document, map("a", List.of("x", "y")));

        assertEquals(1, report.anomalies().size(), "the two members hold equal alternatives through distinct frames: one fact about the value");
        assertEquals(List.of("$.a[0]", "$.a[1]"),
                report.anomalies().getFirst().alternatives().get(1).anomalies().stream().map(a -> a.path().toString()).toList());
        final SchemaDocument different = SchemaDocument
                .of(Schemas.any().allOf(Schemas.any().anyOf(Schemas.string(), Schemas.object().property("a", Schemas.list(Schemas.integer()))),
                        Schemas.any().anyOf(Schemas.string(), Schemas.object().property("a", Schemas.list(Schemas.bool())))).build());
        assertEquals(2, validate(different, map("a", List.of("x", "y"))).anomalies().size(), "other held anomalies are another anomaly");
    }

    @Test
    void evaluatesTheOwnKeywordsBeforeTheParts() {
        final SchemaDocument document = SchemaDocument.of(Schemas.integer().minimum(10).allOf(Schemas.integer().maximum(5)).build());

        assertEquals(List.of("$ out-of-range >= 10", "$ out-of-range <= 5"), lines(validate(document, 7)));
        final SchemaDocument object = SchemaDocument.of(Schemas.object().open().property("a", Schemas.integer()).property("c", Schemas.integer())
                .allOf(Schemas.object().open().property("b", Schemas.integer())).build());
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("a", "x");
        value.put("b", "y");
        value.put("c", "z");
        assertEquals(List.of("$.a wrong-type integer", "$.b wrong-type integer", "$.c wrong-type integer"), lines(validate(object, value)),
                "the children of the own keywords and of the members interleave in data order");
    }

    @Test
    void aClosedObjectInAllOfRefusesTheKeysOfTheOtherMembers() {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.any().allOf(Schemas.object().property("a", Schemas.any()), Schemas.object().property("b", Schemas.any())).build());
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("a", 1);
        value.put("b", 2);

        assertEquals(List.of("$.a unknown-key one of: b", "$.b unknown-key one of: a"), lines(validate(document, value)),
                "each member is evaluated alone, as in JSON Schema");
    }

    @Test
    void reportsAValueThatMatchesTheForbiddenShape() {
        final ValidationReport report = validate(CoverageModels.not(), map("role", "admin"));

        assertEquals(1, report.anomalies().size(), report.format());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(Category.FORBIDDEN_SHAPE, anomaly.category());
        assertEquals("$.role", anomaly.path().toString());
        assertEquals("no match for the forbidden shape", anomaly.expected());
        assertEquals("\"admin\"", anomaly.found());
        assertEquals("Expected no match for the forbidden shape, found \"admin\".", anomaly.message());
        assertTrue(validate(CoverageModels.not(), map("role", "user")).isSuccess(), "the anomalies of the shape of not are never reported");
        assertEquals(List.of("$.tag forbidden-shape no match for the forbidden shape"), lines(validate(CoverageModels.not(), map("tag", true))));
        assertTrue(validate(CoverageModels.not(), map("tag", "x")).isSuccess());
    }

    @Test
    void reportsOnlyTheBranchThatApplies() {
        assertEquals(List.of("$ missing-key volume"), lines(validate(CoverageModels.conditional(), map("type", "sound"))),
                "then applies, and nothing of else or of the condition");
        assertEquals(List.of("$ missing-key item"), lines(validate(CoverageModels.conditional(), map("type", "message"))), "else applies");
        assertEquals(List.of("$ missing-key item"), lines(validate(CoverageModels.conditional(), Map.of())),
                "the condition requires type, which is never reported: else applies");
        assertTrue(validate(CoverageModels.conditional(), map("type", "sound", "volume", 1)).isSuccess());
    }

    @Test
    void aConditionAloneAndABranchWithoutConditionChangeNothing() {
        assertTrue(validate(CoverageModels.conditional(), map("type", "x", "item", "y", "legacy", "a", "note", "abcdef")).isSuccess(),
                "legacy has then without if, note has if alone");
        assertTrue(validate(SchemaDocument.of(Schemas.any().otherwise(Schemas.nul()).build()), 1).isSuccess(), "else without if");
    }

    @Test
    void anAlternativeWithWarningsOnlyMatches() {
        final ValidationReport report = validate(SchemaDocument.of(Schemas.any().anyOf(Schemas.integer(), Schemas.string()).build()), 25565.0);

        assertTrue(report.isSuccess(), report.format());
        assertEquals(List.of("$ decimal-for-integer integer"), lines(report), "the anomalies of a matching alternative are reported");
        final ValidationReport twice = validate(SchemaDocument.of(Schemas.any().anyOf(Schemas.integer(), Schemas.integer().minimum(0)).build()), 25565.0);
        assertEquals(List.of("$ decimal-for-integer integer"), lines(twice), "two matching alternatives that warn about the same value: once");
        final ValidationReport one = validate(SchemaDocument.of(Schemas.any().oneOf(Schemas.integer(), Schemas.string()).build()), 25565.0);
        assertEquals(List.of("$ decimal-for-integer integer"), lines(one), "the matching alternative of oneOf too");
    }

    @Test
    void decidesAMatchWithTheDefaultSeverities() {
        final SchemaDocument document = SchemaDocument.of(Schemas.any().anyOf(Schemas.object().property("a", Schemas.any()), Schemas.integer()).build());
        final ValidationOptions lenient = ValidationOptions.builder().severity(Category.UNKNOWN_KEY, Severity.WARNING).build();

        final ValidationReport report = Validator.of(document, lenient).validate(map("a", 1, "b", 2));

        assertEquals("""
                ERROR $ [no-alternative-matches] No alternative matches: 2 tried.
                  anyOf alternative 0:
                    WARNING $.b [unknown-key] Unknown key "b".
                  anyOf alternative 1:
                    ERROR $ [wrong-type] Expected integer, found object (2 entries).
                """, report.format(), "an unknown key is an error by default: the alternative fails, whatever the options say of its severity");
        final ValidationOptions soft = ValidationOptions.builder().severity(Category.NO_ALTERNATIVE_MATCHES, Severity.WARNING).build();
        assertTrue(Validator.of(document, soft).validate("x").isSuccess(), "the reported severity is the one of the options");
        final SchemaDocument nested = SchemaDocument.of(Schemas.any().anyOf(Schemas.any().anyOf(Schemas.integer()), Schemas.string().minLength(5)).build());
        assertEquals(Category.NO_ALTERNATIVE_MATCHES, Validator.of(nested, soft).validate("x").anomalies().getFirst().category(),
                "a held composition anomaly lowered to a warning still fails its alternative");
    }

    @Test
    void reportsNothingElseAfterTheTypeOfTheValue() {
        assertEquals(List.of("$ wrong-type text"), lines(validate(SchemaDocument.of(Schemas.string().allOf(Schemas.string().minLength(3)).build()), 42)),
                "no cascade: the logic of a value of another type is not evaluated");
        assertEquals(List.of("$ missing-value text"), lines(validate(SchemaDocument.of(Schemas.string().not(Schemas.string()).build()), null)));
        assertEquals(List.of("$ forbidden-shape no match for the forbidden shape"),
                lines(validate(SchemaDocument.of(Schemas.string().nullable(true).not(Schemas.nul()).build()), null)), "an accepted null still meets the logic");
        assertTrue(validate(SchemaDocument.of(Schemas.any().allOf(Schemas.any()).build()), null).isSuccess());
    }

    @Test
    void replaysTheCheckOfAChildThatTwoMembersShare() {
        final Schema child = Schemas.object().property("v", Schemas.integer()).build();
        final SchemaDocument document = SchemaDocument.of(Schemas.any()
                .allOf(Schemas.object().open().property("c", child), Schemas.object().open().property("c", child).property("w", Schemas.integer())).build());

        assertEquals(List.of("$.c.v wrong-type integer", "$.w wrong-type integer"), lines(validate(document, map("c", map("v", "x"), "w", "y"))),
                "the second member replays the finished check of the child, and the merge keeps it once");
    }

    @Test
    void checksTheOwnKeywordsOfAListOrATupleWithLogic() {
        final SchemaDocument list = SchemaDocument.of(Schemas.list(Schemas.string()).allOf(Schemas.list(Schemas.any()).maxItems(1)).build());
        assertEquals(List.of("$ invalid-size size <= 1", "$[1] wrong-type text"), lines(validate(list, List.of("a", 2))));
        final SchemaDocument tuple = SchemaDocument
                .of(Schemas.tuple(Schemas.string().build()).anyOf(Schemas.tuple(Schemas.string().minLength(2).build())).build());
        assertTrue(validate(tuple, List.of("ab")).isSuccess());
        assertEquals(Category.NO_ALTERNATIVE_MATCHES, validate(tuple, List.of("a")).anomalies().getFirst().category());
        final SchemaDocument dictionary = SchemaDocument.of(Schemas.map(Schemas.integer()).not(Schemas.map(Schemas.integer()).maxEntries(0)).build());
        assertEquals(List.of("$.a wrong-type integer"), lines(validate(dictionary, map("a", "x"))));
    }

    @Test
    void remembersACleanContainerMetTwice() {
        final List<Object> shared = List.of("a");
        final SchemaDocument lists = SchemaDocument.of(Schemas.map(Schemas.list(Schemas.string()).allOf(Schemas.list(Schemas.any()))).build());
        assertTrue(validate(lists, map("x", shared, "y", shared)).isSuccess());
        final SchemaDocument tuples = SchemaDocument.of(Schemas.map(Schemas.tuple(Schemas.string().build())).build());
        assertTrue(validate(tuples, map("x", shared, "y", shared)).isSuccess());
        final SchemaDocument plain = SchemaDocument.of(Schemas.map(Schemas.list(Schemas.string())).build());
        assertTrue(validate(plain, map("x", shared, "y", shared)).isSuccess());
        assertEquals(List.of("$.x[0] wrong-type integer", "$.y[0] wrong-type integer"),
                lines(validate(SchemaDocument.of(Schemas.map(Schemas.tuple(Schemas.integer().build()).allOf(Schemas.list(Schemas.any()))).build()),
                        map("x", shared, "y", shared))),
                "a container with anomalies is checked again on each path");
    }

    @Test
    void reportsACyclicValueOnceThroughTheParts() {
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        final SchemaDocument document = SchemaDocument.builder().define("L", Schemas.list(Schemas.ref("L")).allOf(Schemas.list(Schemas.any())))
                .root(Schemas.ref("L")).build();

        assertEquals(List.of("$[0] cyclic-value acyclic value"), lines(validate(document, cyclic)), "the cycle stops the value, its logic included");
    }

    @Test
    void terminatesOnRecursiveLogicWithFullPaths() {
        final SchemaDocument document = SchemaDocument.builder().define("Node",
                Schemas.any().allOf(Schemas.object().open().property("next", Schemas.ref("Node")), Schemas.object().open().property("v", Schemas.integer())))
                .root(Schemas.ref("Node")).build();
        Object data = map("v", "bad");
        for (int level = 0; level < 50; level++) {
            data = map("v", "bad", "next", data);
        }

        final ValidationReport report = validate(document, data);

        assertEquals(51, report.anomalies().size());
        assertEquals("$.v", report.anomalies().getFirst().path().toString());
        assertEquals("$" + ".next".repeat(50) + ".v", report.anomalies().getLast().path().toString());

        final SchemaDocument tree = SchemaDocument.builder()
                .define("Tree", Schemas.any().anyOf(Schemas.string().minLength(1), Schemas.object().property("left", Schemas.ref("Tree"))))
                .root(Schemas.ref("Tree")).build();
        Object deep = "";
        for (int level = 0; level < 50; level++) {
            deep = map("left", deep);
        }
        Anomaly held = validate(tree, deep).anomalies().getFirst();
        int depth = 0;
        while (held.category().equals(Category.NO_ALTERNATIVE_MATCHES)) {
            held = held.alternatives().get(1).anomalies().getFirst();
            depth++;
        }
        assertEquals(51, depth, "the nesting of the report follows the nesting of the model");
        assertEquals("$" + ".left".repeat(50), held.path().toString(), "a held anomaly carries its full path");
    }

    @Test
    void validatesTheDefaultOfAShapeWithItsLogic() {
        final SchemaBuilder<?, ?> invalid = Schemas.string().allOf(Schemas.string().minLength(3)).defaultValue("ab");

        assertEquals("root", assertThrows(InvalidSchemaException.class, () -> SchemaDocument.builder().root(invalid).build()).location(),
                "a default must conform to the logic of its shape too");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheRecursiveLogicGolden(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.recursiveLogic()),
                "recursive-logic." + (dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12") + ".json");
    }

    @Test
    void namesTheKeywordOfEachCompositionThatFailsAtOnePath() {
        final SchemaDocument document = SchemaDocument.builder().define("Tag", Schemas.any().anyOf(Schemas.string(), Schemas.integer()))
                .root(Schemas.any().anyOf(Schemas.object().open().property("tag", Schemas.ref("Tag")), Schemas.string())
                        .oneOf(Schemas.object().open().property("tag", Schemas.ref("Tag")), Schemas.bool()))
                .build();

        final ValidationReport report = validate(document, map("tag", true));

        assertEquals("""
                ERROR $ [no-alternative-matches] No alternative matches: 2 tried.
                  anyOf alternative 0:
                    ERROR $.tag [no-alternative-matches] No alternative matches: 2 tried.
                      anyOf alternative 0:
                        ERROR $.tag [wrong-type] Expected text, found true.
                      anyOf alternative 1:
                        ERROR $.tag [wrong-type] Expected integer, found true.
                  anyOf alternative 1:
                    ERROR $ [wrong-type] Expected text, found object (1 entry).
                ERROR $ [no-alternative-matches] No alternative matches: 2 tried.
                  oneOf alternative 0:
                    ERROR $.tag [no-alternative-matches] No alternative matches: 2 tried.
                      anyOf alternative 0:
                        ERROR $.tag [wrong-type] Expected text, found true.
                      anyOf alternative 1:
                        ERROR $.tag [wrong-type] Expected integer, found true.
                  oneOf alternative 1:
                    ERROR $ [wrong-type] Expected boolean, found object (1 entry).
                """, report.format(), "each header names the keyword of its composition");
        assertEquals(Optional.of("anyOf"), report.anomalies().getFirst().keyword());
        assertEquals(Optional.of("oneOf"), report.anomalies().get(1).keyword());
    }

    private static ValidationReport validate(SchemaDocument document, Object value) {
        return Validator.of(document).validate(value);
    }

    private static Map<String, Object> map(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }

    private static List<String> lines(ValidationReport report) {
        final List<String> lines = new ArrayList<>();
        report.anomalies().forEach(anomaly -> lines.add(anomaly.path() + " " + anomaly.category().code() + " " + anomaly.expected()));
        return lines;
    }
}
