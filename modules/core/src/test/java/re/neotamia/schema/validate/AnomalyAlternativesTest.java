package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;

/**
 * The anomalies held by an anomaly (FR-054; data-model.md {@code Anomaly.alternatives}, {@code Anomaly.selection}; report-format "Anomalies held by an
 * anomaly", "Line of format()", "Integrators").
 */
class AnomalyAlternativesTest {

    private static final Path ICON = Path.of("icon");

    private static Anomaly wrongType(Path path, String expected) {
        return Anomaly.builder(path, Category.WRONG_TYPE).expected(expected).foundValue(42).build();
    }

    private static Anomaly noMatch(Path path) {
        return Anomaly.builder(path, Category.NO_ALTERNATIVE_MATCHES).expected("any of 2 alternatives").foundValue(42)
                .message("No alternative matches: 2 tried.").alternative(0, List.of(wrongType(path, "text"))).alternative(1, List.of(wrongType(path, "object")))
                .build();
    }

    @Test
    void holdsTheAnomaliesOfEachAlternative() {
        final Anomaly anomaly = noMatch(ICON);

        assertEquals(2, anomaly.alternatives().size());
        assertEquals(0, anomaly.alternatives().getFirst().index());
        assertEquals(1, anomaly.alternatives().get(1).index());
        assertEquals("$.icon [wrong-type] text", line(anomaly.alternatives().getFirst().anomalies().getFirst()));
        assertEquals("$.icon [wrong-type] object", line(anomaly.alternatives().get(1).anomalies().getFirst()));
        assertTrue(anomaly.selection().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> anomaly.alternatives().clear(), "an unmodifiable list");
        assertTrue(wrongType(ICON, "text").alternatives().isEmpty(), "every other anomaly holds none");
        assertTrue(wrongType(ICON, "text").selection().isEmpty());
    }

    @Test
    void refusesIndexesThatDoNotIncrease() {
        final Anomaly.Builder builder = Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).foundValue(42).alternative(1, List.of());

        assertEquals("The indexes of the alternatives strictly increase: 1 then 1.",
                assertThrows(IllegalArgumentException.class, () -> builder.alternative(1, List.of())).getMessage());
        assertThrows(IllegalArgumentException.class, () -> builder.alternative(0, List.of()));
        assertEquals("The index of an alternative is zero or more, found -1.",
                assertThrows(IllegalArgumentException.class, () -> Anomaly.Alternative.of(-1, List.of())).getMessage());
        assertThrows(NullPointerException.class, () -> Anomaly.Alternative.of(0, null));
        final List<Anomaly> withNull = new ArrayList<>();
        withNull.add(null);
        assertThrows(NullPointerException.class, () -> Anomaly.Alternative.of(0, withNull));
        assertEquals(2, builder.alternative(2, List.of()).build().alternatives().getLast().index(), "a greater index is appended");
    }

    @Test
    void copiesTheAnomaliesOfAnAlternative() {
        final List<Anomaly> anomalies = new ArrayList<>(List.of(wrongType(ICON, "text")));
        final Anomaly.Alternative alternative = Anomaly.Alternative.of(3, anomalies);
        anomalies.clear();

        assertEquals(1, alternative.anomalies().size(), "the list is copied");
        assertThrows(UnsupportedOperationException.class, () -> alternative.anomalies().clear());
        assertEquals("Alternative{index=3, anomalies=1}", alternative.toString());
    }

    @Test
    void holdsASelection() {
        final Anomaly.Selection selected = Anomaly.Selection.selected("type", 4);
        assertEquals("type", selected.key());
        assertEquals(OptionalInt.of(4), selected.alternative());
        assertEquals(List.of(), selected.anomalies(), "a key that selects holds no anomaly of its own");

        final Anomaly missing = Anomaly.builder(ICON, Category.MISSING_KEY).expected("type").found("object (1 entry)").message("Missing key \"type\".").build();
        final Anomaly.Selection unselected = Anomaly.Selection.unselected("type", List.of(missing));
        assertEquals(OptionalInt.empty(), unselected.alternative());
        assertSame(missing, unselected.anomalies().getFirst());
        assertEquals("Selection{key=type, alternative=4}", selected.toString());
        assertEquals("Selection{key=type, anomalies=1}", unselected.toString());
        assertThrows(IllegalArgumentException.class, () -> Anomaly.Selection.selected("type", -1));
        assertThrows(IllegalArgumentException.class, () -> Anomaly.Selection.unselected("type", List.of()), "an unselecting key holds its anomaly");
        assertThrows(NullPointerException.class, () -> Anomaly.Selection.selected(null, 0));

        final Anomaly anomaly = Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).foundValue(42).selection(unselected).build();
        assertSame(unselected, anomaly.selection().orElseThrow());
    }

    @Test
    void movesTheHeldAnomaliesWithThePrefix() {
        final Anomaly missing = Anomaly.builder(Path.root(), Category.MISSING_KEY).expected("type").found("object (0 entries)").build();
        final Anomaly anomaly = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(42).alternative(0, List.of(noMatch(ICON)))
                .selection(Anomaly.Selection.unselected("type", List.of(missing))).build();

        final Anomaly moved = anomaly.prefixed(Path.of("actions", 2));

        assertEquals("$.actions[2]", moved.path().toString());
        final Anomaly inner = moved.alternatives().getFirst().anomalies().getFirst();
        assertEquals("$.actions[2].icon", inner.path().toString(), "a held anomaly moves with its holder");
        assertEquals("$.actions[2].icon", inner.alternatives().get(1).anomalies().getFirst().path().toString(), "at every depth");
        assertEquals("$.actions[2]", moved.selection().orElseThrow().anomalies().getFirst().path().toString(), "and so do the anomalies of a selection");
        assertEquals("Expected type, found object (0 entries).", moved.selection().orElseThrow().anomalies().getFirst().message());
        assertEquals(OptionalInt.empty(), moved.selection().orElseThrow().alternative());
        assertEquals(
                Anomaly.Selection.selected("type", 1).toString(), Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(1)
                        .selection(Anomaly.Selection.selected("type", 1)).build().prefixed(ICON).selection().orElseThrow().toString(),
                "a selecting key keeps its index");
    }

    @Test
    void movesAnAnomalyHeldAtTwoPlacesOnce() {
        final Anomaly shared = wrongType(ICON, "text");
        final Anomaly anomaly = Anomaly.builder(ICON, Category.SEVERAL_ALTERNATIVES_MATCH).foundValue(42).alternative(0, List.of(shared))
                .alternative(1, List.of(shared)).build();

        final Anomaly moved = anomaly.prefixed(Path.of("a"));

        assertSame(moved.alternatives().getFirst().anomalies().getFirst(), moved.alternatives().get(1).anomalies().getFirst(), "rebuilt once, shared again");
        assertEquals("$.a.icon", moved.alternatives().get(1).anomalies().getFirst().path().toString());
    }

    @Test
    void headsOnlyTheSelectedAlternative() {
        final Anomaly anomaly = Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).foundValue(42).message("No alternative matches.")
                .alternative(0, List.of()).alternative(1, List.of()).selection(Anomaly.Selection.selected("type", 1)).build();

        assertEquals("""
                ERROR $.icon [no-alternative-matches] No alternative matches.
                  alternative 0:
                  alternative 1 (selected by "type"):
                """, ValidationReport.of(List.of(anomaly)).format(), "an integrator may hold more than the selected alternative");
    }

    @Test
    void changesTheSeverityOfTheAnomalyItselfOnly() {
        final Anomaly anomaly = noMatch(ICON).withSeverity(Severity.WARNING);

        assertEquals(Severity.WARNING, anomaly.severity());
        assertEquals(Severity.ERROR, anomaly.alternatives().getFirst().anomalies().getFirst().severity(), "the held anomalies keep theirs");
        assertEquals(2, anomaly.alternatives().size());
    }

    @Test
    void changesTheSeverityOfACategoryAtEveryDepthOfAReport() {
        final ValidationReport report = ValidationReport.of(List.of(noMatch(ICON), wrongType(Path.of("x"), "text")));

        final ValidationReport lowered = report.withSeverity(Category.WRONG_TYPE, Severity.WARNING);

        assertEquals(Severity.WARNING, lowered.anomalies().get(1).severity());
        assertEquals(Severity.WARNING, lowered.anomalies().getFirst().alternatives().get(1).anomalies().getFirst().severity(), "held ones included");
        assertEquals(Severity.ERROR, lowered.anomalies().getFirst().severity(), "another category keeps its severity");
        final ValidationReport raised = report.withSeverity(Category.NO_ALTERNATIVE_MATCHES, Severity.WARNING);
        assertEquals(Severity.WARNING, raised.anomalies().getFirst().severity());
    }

    @Test
    void readsTheTopLevelOnly() {
        final Anomaly warning = Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).severity(Severity.WARNING).foundValue(42)
                .alternative(0, List.of(wrongType(ICON, "text"))).build();
        final ValidationReport report = ValidationReport.of(List.of(warning));

        assertTrue(report.isSuccess(), "a held error counts through the anomaly that holds it");
        assertEquals(List.of(), report.errors());
        assertEquals(1, report.warnings().size());
        assertFalse(ValidationReport.of(List.of(noMatch(ICON))).isSuccess());
    }

    @Test
    void formatsTheThreeExamplesOfTheContract() {
        final Path action0 = Path.of("actions", 0);
        final Anomaly selected = Anomaly.builder(action0, Category.NO_ALTERNATIVE_MATCHES).expected("exactly one of 10 alternatives")
                .found("object (2 entries)").message("No alternative matches: the alternative 0 selected by \"type\" fails.")
                .alternative(0,
                        List.of(Anomaly.builder(action0, Category.MISSING_KEY).expected("volume").found("object (2 entries)").message("Missing key \"volume\".")
                                .build(),
                                Anomaly.builder(action0.key("volum"), Category.UNKNOWN_KEY).expected("one of: type, volume").found("\"volum\"")
                                        .message("Unknown key \"volum\"; did you mean \"volume\"?").build()))
                .selection(Anomaly.Selection.selected("type", 0)).build();
        final Path action1 = Path.of("actions", 1);
        final Anomaly unselected = Anomaly.builder(action1, Category.NO_ALTERNATIVE_MATCHES).expected("exactly one of 10 alternatives")
                .found("object (1 entry)").message("No alternative matches: \"type\" selects none.")
                .selection(Anomaly.Selection.unselected("type",
                        List.of(Anomaly.builder(action1.key("type"), Category.NOT_IN_ENUM).expected("one of: \"sound\", \"message\"").found("\"sond\"")
                                .message("Expected one of: \"sound\", \"message\", found \"sond\"; did you mean \"sound\"?").build())))
                .build();

        assertEquals("""
                ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
                  alternative 0:
                    ERROR $.icon [wrong-type] Expected text, found 42.
                  alternative 1:
                    ERROR $.icon [wrong-type] Expected object, found 42.
                ERROR $.actions[0] [no-alternative-matches] No alternative matches: the alternative 0 selected by "type" fails.
                  alternative 0 (selected by "type"):
                    ERROR $.actions[0] [missing-key] Missing key "volume".
                    ERROR $.actions[0].volum [unknown-key] Unknown key "volum"; did you mean "volume"?
                ERROR $.actions[1] [no-alternative-matches] No alternative matches: "type" selects none.
                  key "type":
                    ERROR $.actions[1].type [not-in-enum] Expected one of: "sound", "message", found "sond"; did you mean "sound"?
                """, ValidationReport.of(List.of(noMatch(ICON), selected, unselected)).format());
    }

    @Test
    void indentsTheAnomaliesHeldByAHeldAnomaly() {
        final Anomaly outer = Anomaly.builder(Path.root(), Category.SEVERAL_ALTERNATIVES_MATCH).expected("exactly one of 2 alternatives").foundValue(42)
                .message("Several alternatives match: 0 and 1.").alternative(0, List.of(noMatch(Path.root()))).alternative(1, List.of()).build();

        assertEquals("""
                ERROR $ [several-alternatives-match] Several alternatives match: 0 and 1.
                  alternative 0:
                    ERROR $ [no-alternative-matches] No alternative matches: 2 tried.
                      alternative 0:
                        ERROR $ [wrong-type] Expected text, found 42.
                      alternative 1:
                        ERROR $ [wrong-type] Expected object, found 42.
                  alternative 1:
                """, ValidationReport.of(List.of(outer)).format(), "a matching alternative may hold no anomaly");
    }

    @Test
    void movesANestingTenThousandLevelsDeep() {
        final ValidationReport report = ValidationReport.of(List.of(nested(10_000)));

        Anomaly deepest = report.prefixed(ICON).withSeverity(Category.WRONG_TYPE, Severity.WARNING).anomalies().getFirst();
        int levels = 0;
        while (!deepest.alternatives().isEmpty()) {
            deepest = deepest.alternatives().getFirst().anomalies().getFirst();
            levels++;
        }
        assertEquals(10_000, levels, "prefixed and withSeverity are iterative");
        assertEquals("$.icon", deepest.path().toString());
        assertEquals(Severity.WARNING, deepest.severity());
        assertEquals(1_001, ValidationReport.of(List.of(nested(500))).format().split("\n").length, "and so is format, one line per anomaly and header");
    }

    private static Anomaly nested(int levels) {
        Anomaly nested = wrongType(Path.root(), "text");
        for (int level = 0; level < levels; level++) {
            nested = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(42).alternative(0, List.of(nested)).build();
        }
        return nested;
    }

    @Test
    void formatsAHeldAnomalyOnceAndRefersToItAfterwards() {
        final Anomaly shared = noMatch(ICON);
        final Anomaly typo = Anomaly.builder(Path.root(), Category.UNKNOWN_KEY).expected("no key").found("\"nam\"").message("Unknown key \"nam\".").build();
        final Anomaly holder = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(Map.of()).message("No alternative matches: 2 tried.")
                .alternative(0, List.of(shared, typo)).alternative(1, List.of(shared)).selection(Anomaly.Selection.unselected("type", List.of(typo))).build();

        assertEquals("""
                ERROR $ [no-alternative-matches] No alternative matches: 2 tried.
                  alternative 0:
                    ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
                      alternative 0:
                        ERROR $.icon [wrong-type] Expected text, found 42.
                      alternative 1:
                        ERROR $.icon [wrong-type] Expected object, found 42.
                    ERROR $ [unknown-key] Unknown key "nam".
                  alternative 1:
                    (same as alternative 0 at $)
                  key "type":
                    (same as alternative 0 at $)
                ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
                  (same as alternative 0 at $)
                ERROR $ [unknown-key] Unknown key "nam".
                """, ValidationReport.of(List.of(holder, shared, typo)).format(),
                "a held instance is written once; a later occurrence refers to the first, and a top-level anomaly keeps its line");
        assertEquals("""
                ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
                  alternative 0:
                    ERROR $.icon [wrong-type] Expected text, found 42.
                  alternative 1:
                    ERROR $.icon [wrong-type] Expected object, found 42.
                ERROR $ [several-alternatives-match] Several alternatives match: 0 and 1.
                  alternative 0:
                    (same as $.icon above)
                  alternative 1:
                """,
                ValidationReport.of(List.of(shared,
                        Anomaly.builder(Path.root(), Category.SEVERAL_ALTERNATIVES_MATCH).foundValue(42).message("Several alternatives match: 0 and 1.")
                                .alternative(0, List.of(shared)).alternative(1, List.of()).build()))
                        .format(),
                "an anomaly written at the top level is referred to by its path");
    }

    @Test
    void refersAgainToAnAnomalyRepeatedAtTheTopLevel() {
        final Anomaly leaf = wrongType(ICON, "text");
        final Anomaly selecting = Anomaly.builder(Path.root(), Category.NO_ALTERNATIVE_MATCHES).foundValue(Map.of()).message("No alternative matches.")
                .selection(Anomaly.Selection.unselected("type", List.of(leaf))).build();

        assertEquals("""
                ERROR $ [no-alternative-matches] No alternative matches.
                  key "type":
                    ERROR $.icon [wrong-type] Expected text, found 42.
                ERROR $ [no-alternative-matches] No alternative matches.
                  (same as $ above)
                ERROR $.icon [wrong-type] Expected text, found 42.
                """, ValidationReport.of(List.of(selecting, selecting, leaf)).format(), "a repeated selection, and a leaf already held, keep their line");
    }

    @Test
    void movesTheSegmentsOneAlternativeSharesWithAnother() {
        final Schema twice = Schemas.object().property("a", Schemas.integer()).build();
        final SchemaDocument document = SchemaDocument.of(Schemas.any().anyOf(twice, twice).build());
        final ValidationReport report = Validator.of(document).validate(Map.of("a", "x"));

        final ValidationReport moved = report.prefixed(Path.of("cfg")).withSeverity(Category.WRONG_TYPE, Severity.WARNING).prefixed(Path.of("doc"));

        final Anomaly anomaly = moved.anomalies().getFirst();
        assertEquals("$.doc.cfg.a", anomaly.alternatives().get(1).anomalies().getFirst().path().toString(), "both alternatives hold the same segment");
        assertTrue(anomaly.alternatives().getFirst().anomalies().getFirst() == anomaly.alternatives().get(1).anomalies().getFirst(), "moved once");
        assertEquals(Severity.WARNING, anomaly.alternatives().getFirst().anomalies().getFirst().severity());
        assertEquals(1, anomaly.alternatives().getFirst().anomalies().size());
    }

    @Test
    void formatsATreeOfSharedAlternativesInLinearSpace() {
        final SchemaDocument document = SchemaDocument.builder().define("N",
                Schemas.any().anyOf(Schemas.object().open().property("children", Schemas.list(Schemas.ref("N"))).requiredProperty("name", Schemas.string()),
                        Schemas.object().open().property("children", Schemas.list(Schemas.ref("N"))).requiredProperty("id", Schemas.integer())))
                .root(Schemas.ref("N")).build();
        Object data = new LinkedHashMap<>(Map.of("nam", "typo"));
        for (int level = 0; level < 20; level++) {
            final Map<String, Object> node = new LinkedHashMap<>();
            node.put("name", "n" + level);
            node.put("children", new ArrayList<>(List.of(data)));
            data = node;
        }

        final ValidationReport report = Validator.of(document).validate(data);
        final String text = report.format();

        assertTrue(text.length() < 50_000, () -> "each anomaly written once, a shared one referred to: " + text.length() + " characters");
        assertTrue(text.contains("(same as anyOf alternative 0 at $)"), text.substring(0, Math.min(2_000, text.length())));
        assertEquals(text.strip(), report.toString().substring("ValidationReport{".length(), report.toString().length() - 1));
    }

    @Test
    void namesTheKeywordOfTheCompositionInEachHeaderAndReference() {
        final Anomaly shared = wrongType(ICON, "text");
        final Anomaly any = Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).foundValue(42).message("No alternative matches: 2 tried.").keyword("anyOf")
                .alternative(0, List.of(shared)).alternative(1, List.of()).build();
        final Anomaly one = Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).foundValue(42).message("No alternative matches: \"type\" selects none.")
                .keyword("one\nOf").alternative(0, List.of(shared)).selection(Anomaly.Selection.unselected("type", List.of(shared))).build();

        assertEquals("""
                ERROR $.icon [no-alternative-matches] No alternative matches: 2 tried.
                  anyOf alternative 0:
                    ERROR $.icon [wrong-type] Expected text, found 42.
                  anyOf alternative 1:
                ERROR $.icon [no-alternative-matches] No alternative matches: "type" selects none.
                  one Of alternative 0:
                    (same as anyOf alternative 0 at $.icon)
                  one Of key "type":
                    (same as anyOf alternative 0 at $.icon)
                """, ValidationReport.of(List.of(any, one)).format(), "a reference names the composition the anomaly was first written under");
        assertEquals(Optional.of("anyOf"), any.prefixed(Path.of("cfg")).keyword(), "kept when moved");
        assertEquals(Optional.of("anyOf"), any.withSeverity(Severity.WARNING).keyword(), "kept with another severity");
        assertEquals(Optional.of("anyOf"),
                ValidationReport.of(List.of(any)).withSeverity(Category.WRONG_TYPE, Severity.WARNING).anomalies().getFirst().keyword(), "kept when rebuilt");
        assertEquals(Optional.empty(), noMatch(ICON).keyword(), "none unless the builder gives one");
        assertThrows(NullPointerException.class, () -> Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).keyword(null));
        assertThrows(IllegalArgumentException.class, () -> Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).keyword(""));
        assertThrows(IllegalArgumentException.class, () -> Anomaly.builder(ICON, Category.NO_ALTERNATIVE_MATCHES).keyword("\n"), "blank once on one line");
    }

    @Test
    void formatsAReportWithoutHeldAnomaliesAsBefore() {
        final ValidationReport report = ValidationReport.of(List.of(wrongType(ICON, "text")));

        assertEquals("ERROR $.icon [wrong-type] Expected text, found 42.\n", report.format());
    }

    private static String line(Anomaly anomaly) {
        return anomaly.path() + " [" + anomaly.category().code() + "] " + anomaly.expected();
    }
}
