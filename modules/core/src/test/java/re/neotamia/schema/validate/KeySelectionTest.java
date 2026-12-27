package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.testing.JsonFixtures;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.testing.ReferenceValidator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The alternatives selected by a key (US2 scenarios 7 and 8; FR-057; SC-011; research.md R14; report-format "Key selection"): when every alternative is an
 * object that requires one key and fixes it to its own constants, the report of a failing value follows that key.
 */
class KeySelectionTest {

    private static final ReferenceValidator NETWORKNT = new NetworkntReferenceValidator();

    private static final List<String> TYPES = List.of("sound", "message", "command", "title", "particle", "teleport", "give", "effect", "kick", "broadcast");

    /** Ten actions, each an object that requires {@code type} and fixes it to its own constant, through references; the first one is the sound. */
    private static SchemaDocument actions() {
        final SchemaDocument.Builder builder = SchemaDocument.builder();
        final List<Schema> alternatives = new ArrayList<>();
        for (String type : TYPES) {
            final String name = Character.toUpperCase(type.charAt(0)) + type.substring(1);
            final var action = Schemas.object().requiredProperty("type", Schemas.constant(type));
            if (type.equals("sound")) action.requiredProperty("volume", Schemas.number().minimum(0));
            else action.requiredProperty("value", Schemas.integer());
            builder.define(name, action);
            alternatives.add(Schemas.ref(name).build());
        }
        return builder.root(Schemas.list(Schemas.any().oneOf(alternatives.toArray(Schema[]::new)))).build();
    }

    @Test
    void holdsOnlyTheAlternativeTheKeySelects() {
        final ValidationReport report = Validator.of(actions()).validate(List.of(map("type", "sound", "volum", 2)));

        assertEquals("""
                ERROR $[0] [no-alternative-matches] No alternative matches: the alternative 0 selected by "type" fails.
                  oneOf alternative 0 (selected by "type"):
                    ERROR $[0] [missing-key] Missing key "volume".
                    ERROR $[0].volum [unknown-key] Unknown key "volum"; did you mean "volume"?
                """, report.format(), "nothing of the nine other alternatives");
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals("exactly one of 10 alternatives", anomaly.expected());
        assertEquals("object (2 entries)", anomaly.found());
        assertEquals("type", anomaly.selection().orElseThrow().key());
        assertEquals(OptionalInt.of(0), anomaly.selection().orElseThrow().alternative());
        assertEquals(List.of(), anomaly.selection().orElseThrow().anomalies());
        assertEquals(1, anomaly.alternatives().size());
    }

    @Test
    void holdsTheAnomalyOfAKeyThatSelectsNone() {
        final ValidationReport report = Validator.of(actions()).validate(List.of(map("type", "sond")));

        assertEquals("""
                ERROR $[0] [no-alternative-matches] No alternative matches: "type" selects none.
                  oneOf key "type":
                    ERROR $[0].type [not-in-enum] Expected one of: "sound", "message", "command", "title", "particle", "teleport", "give", "effect", "kick", \
                "broadcast", found "sond"; did you mean "sound"?
                """, report.format());
        final Anomaly anomaly = report.anomalies().getFirst();
        assertEquals(List.of(), anomaly.alternatives(), "no alternative is held");
        assertEquals(OptionalInt.empty(), anomaly.selection().orElseThrow().alternative());
        assertEquals("one of: \"sound\", \"message\", \"command\", \"title\", \"particle\", \"teleport\", \"give\", \"effect\", \"kick\", \"broadcast\"",
                anomaly.selection().orElseThrow().anomalies().getFirst().expected(), "every value of every alternative, in alternative order");
    }

    @Test
    void holdsTheMissingKey() {
        final ValidationReport report = Validator.of(actions()).validate(List.of(map("volume", 1)));

        assertEquals("""
                ERROR $[0] [no-alternative-matches] No alternative matches: "type" is missing.
                  oneOf key "type":
                    ERROR $[0] [missing-key] Missing key "type".
                """, report.format());
        assertEquals("type", report.anomalies().getFirst().selection().orElseThrow().anomalies().getFirst().expected());
    }

    @Test
    void holdsTheMissingValueOfANullKey() {
        final ValidationReport report = Validator.of(actions()).validate(List.of(map("type", null)));

        assertEquals("""
                ERROR $[0] [no-alternative-matches] No alternative matches: "type" is null.
                  oneOf key "type":
                    ERROR $[0].type [missing-value] Expected one of: "sound", "message", "command", "title", "particle", "teleport", "give", "effect", "kick", \
                "broadcast", found null.
                """, report.format(), "no alternative accepts null for the key");
        final Anomaly key = report.anomalies().getFirst().selection().orElseThrow().anomalies().getFirst();
        assertEquals(Category.MISSING_VALUE, key.category());
        assertEquals("null", key.found());
    }

    @Test
    void selectsTheAlternativeWhoseNullableReferenceAcceptsANullKey() {
        final SchemaDocument document = SchemaDocument.builder().define("A", Schemas.constant("a")).define("B", Schemas.constant("b"))
                .root(Schemas.any().oneOf(Schemas.object().requiredProperty("type", Schemas.ref("A").nullable(true)).requiredProperty("x", Schemas.integer()),
                        Schemas.object().requiredProperty("type", Schemas.ref("B")).requiredProperty("y", Schemas.integer())))
                .build();

        assertTrue(Validator.of(document).validate(map("type", null, "x", 1)).isSuccess(), "the nullable reference of alternative 0 accepts null");
        final Anomaly selected = Validator.of(document).validate(map("type", null)).anomalies().getFirst();
        assertEquals(OptionalInt.of(0), selected.selection().orElseThrow().alternative(), "null is a value of alternative 0, which it selects");
        assertEquals("one of: \"a\", null, \"b\"",
                Validator.of(document).validate(map("type", "c")).anomalies().getFirst().selection().orElseThrow().anomalies().getFirst().expected());
        for (Dialect dialect : Dialect.values()) {
            final String written = SchemaWriter.of(dialect).toJson(document);
            assertTrue(NETWORKNT.validate(written, "{\"type\": null, \"x\": 1}").isEmpty(), dialect::toString);
        }

        final SchemaDocument twice = SchemaDocument.builder().define("A", Schemas.constant("a")).define("B", Schemas.constant("b"))
                .root(Schemas.any().oneOf(Schemas.object().requiredProperty("type", Schemas.ref("A").nullable(true)),
                        Schemas.object().requiredProperty("type", Schemas.ref("B").nullable(true))))
                .build();
        assertEquals(Category.SEVERAL_ALTERNATIVES_MATCH, Validator.of(twice).validate(map("type", null)).anomalies().getFirst().category(),
                "two alternatives accept null for the key: no selection, and both match");
    }

    @Test
    void selectsByTheFirstEntryOfAKeyAnIdentityMapHoldsTwice() {
        final Map<String, Object> twice = new IdentityHashMap<>();
        twice.put(new String("type"), "kick");
        twice.put(new String("type"), "give");
        final String first = (String) twice.values().iterator().next();

        final Anomaly anomaly = Validator.of(actions()).validate(List.of(twice)).anomalies().stream()
                .filter(each -> each.category().equals(Category.NO_ALTERNATIVE_MATCHES)).findFirst().orElseThrow();

        assertEquals(OptionalInt.of(TYPES.indexOf(first)), anomaly.selection().orElseThrow().alternative(),
                "the first entry in the iteration order of the map");
    }

    @Test
    void givesThePlainReportToANullValue() {
        final SchemaDocument document = SchemaDocument.of(Schemas.any().oneOf(Schemas.object().nullable(true).requiredProperty("type", Schemas.constant("a")),
                Schemas.object().nullable(true).requiredProperty("type", Schemas.constant("b"))).build());

        final Anomaly anomaly = Validator.of(document).validate(null).anomalies().getFirst();

        assertEquals(Category.SEVERAL_ALTERNATIVES_MATCH, anomaly.category(), "null is not an object: no selection, and both alternatives accept it");
        assertTrue(anomaly.selection().isEmpty());
        assertEquals(2, anomaly.alternatives().size());
    }

    @Test
    void reportsTheSelectedAlternativeOfASuccess() {
        assertTrue(Validator.of(actions()).validate(List.of(map("type", "sound", "volume", 1), map("type", "kick", "value", 3))).isSuccess());
        final ValidationReport warned = Validator.of(actions()).validate(List.of(map("type", "kick", "value", 3.0)));
        assertTrue(warned.isSuccess());
        assertEquals("WARNING $[0].value [decimal-for-integer] Expected integer, found 3.0.\n", warned.format(), "its warnings are reported");
    }

    @Test
    void selectsThroughAnEnumerationAndItsNull() {
        final SchemaDocument document = SchemaDocument.builder()
                .root(Schemas.any().anyOf(
                        Schemas.object().requiredProperty("kind", Schemas.enumOf("a", "b").nullable(true)).requiredProperty("x", Schemas.integer()),
                        Schemas.object().requiredProperty("kind", Schemas.enumOf("c")).requiredProperty("y", Schemas.integer())))
                .build();

        final Anomaly selected = Validator.of(document).validate(map("kind", null)).anomalies().getFirst();
        assertEquals(OptionalInt.of(0), selected.selection().orElseThrow().alternative(), "null selects the enumeration that accepts it");
        assertEquals("No alternative matches: the alternative 0 selected by \"kind\" fails.", selected.message());
        assertEquals("any of 2 alternatives", selected.expected());
        assertEquals(OptionalInt.of(1), Validator.of(document).validate(map("kind", "c")).anomalies().getFirst().selection().orElseThrow().alternative());
        assertEquals("one of: \"a\", \"b\", null, \"c\"",
                Validator.of(document).validate(map("kind", "d")).anomalies().getFirst().selection().orElseThrow().anomalies().getFirst().expected());
        assertTrue(Validator.of(document).validate(map("kind", "b", "x", 1)).isSuccess());
    }

    @Test
    void takesTheFirstRequiredKeyThatSelects() {
        final SchemaDocument document = SchemaDocument
                .of(Schemas.any().oneOf(Schemas.object().requiredProperty("name", Schemas.string()).requiredProperty("type", Schemas.constant("a")),
                        Schemas.object().requiredProperty("name", Schemas.string()).requiredProperty("type", Schemas.constant("b"))).build());

        assertEquals("type", Validator.of(document).validate(map("type", "c")).anomalies().getFirst().selection().orElseThrow().key(),
                "name is required first, but fixes no constant");
    }

    @Test
    void selectsNothingWhenTheConditionsDoNotHold() {
        final SchemaDocument shared = SchemaDocument.of(Schemas.any().oneOf(Schemas.object().requiredProperty("v", Schemas.constant(1)),
                Schemas.object().requiredProperty("v", Schemas.constant(1.0)).requiredProperty("w", Schemas.any())).build());
        assertTrue(Validator.of(shared).validate(map("v", 2)).anomalies().getFirst().selection().isEmpty(), "1 and 1.0 are one value of two alternatives");
        assertEquals(2, Validator.of(shared).validate(map("v", 2)).anomalies().getFirst().alternatives().size(), "the full report");

        final SchemaDocument mixed = SchemaDocument
                .of(Schemas.any().oneOf(Schemas.object().requiredProperty("type", Schemas.constant("a")), Schemas.string()).build());
        assertTrue(Validator.of(mixed).validate(map("type", "b")).anomalies().getFirst().selection().isEmpty(), "an alternative is not an object");

        final SchemaDocument unrequired = SchemaDocument.of(Schemas.any()
                .oneOf(Schemas.object().requiredProperty("type", Schemas.constant("a")), Schemas.object().property("type", Schemas.constant("b"))).build());
        assertTrue(Validator.of(unrequired).validate(map("type", "c")).anomalies().getFirst().selection().isEmpty(),
                "a later alternative does not require the key");
        final SchemaDocument undeclared = SchemaDocument
                .of(Schemas.any().oneOf(Schemas.object().requiredProperty("type", Schemas.constant("a")), Schemas.object().open().required("type")).build());
        assertTrue(Validator.of(undeclared).validate(map("x", 1)).anomalies().getFirst().selection().isEmpty(),
                "an alternative requires the key without declaring its shape");
        final SchemaDocument free = SchemaDocument.of(Schemas.any()
                .oneOf(Schemas.object().requiredProperty("type", Schemas.constant("a")), Schemas.object().requiredProperty("type", Schemas.string())).build());
        assertTrue(Validator.of(free).validate(map("type", 1)).anomalies().getFirst().selection().isEmpty(), "an alternative fixes no value of the key");

        final SchemaDocument optional = SchemaDocument.of(Schemas.any()
                .oneOf(Schemas.object().property("type", Schemas.constant("a")), Schemas.object().requiredProperty("type", Schemas.constant("b"))).build());
        assertTrue(Validator.of(optional).validate(map("type", "c")).anomalies().getFirst().selection().isEmpty(), "an alternative does not require the key");

        final Anomaly scalar = Validator.of(actions()).validate(List.of(42)).anomalies().getFirst();
        assertTrue(scalar.selection().isEmpty(), "a value that is not an object gets the full report");
        assertEquals(10, scalar.alternatives().size());
    }

    @Test
    void givesTheVerdictOfTheReferenceValidator() {
        final SchemaDocument document = actions();
        final List<Object> values = List.of(List.of(map("type", "sound", "volum", 2)), List.of(map("type", "sond")), List.of(map("volume", 1)),
                List.of(map("type", "sound", "volume", 1)), List.of(map("type", "give", "value", 1.5)), List.of(42));
        for (Dialect dialect : Dialect.values()) {
            final String written = SchemaWriter.of(dialect).toJson(document);
            for (Object value : values) {
                final String json = JsonFixtures.write(value);
                assertEquals(NETWORKNT.validate(written, json).isEmpty(), Validator.of(document).validate(value).isSuccess(), () -> dialect + " " + json);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheExampleOfTheContract(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.keySelection()),
                "key-selection." + (dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12") + ".json");
    }

    private static Map<String, Object> map(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }
}
