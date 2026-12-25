package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.SuiteCaseTest;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.internal.ModelGraph;
import re.neotamia.schema.testing.JsonFixtures;
import re.neotamia.schema.testing.SuiteCase;
import re.neotamia.schema.testing.SuiteCatalog;

/**
 * SC-003: every alternative a composition anomaly holds is the report of a validation of the value against that alternative alone, prefixed by the path of the
 * value. Checked on every {@code no-alternative-matches} and {@code several-alternatives-match} of the data sets of phase 2 and of its suite cases, at every
 * depth, outside the key selection of FR-057.
 */
class AlternativeReportTest {

    /** The cases of phase 2 that have data sets. */
    private static final List<String> CASES = List.of("composition", "conditional", "recursive-logic", "key-selection");

    /** The copied suite files of phase 2. */
    private static final List<String> SUITE_FILES = List.of("allOf.json", "anyOf.json", "oneOf.json", "not.json", "if-then-else.json", "const.json",
            "enum.json", "ref.json", "infinite-loop-detection.json");

    static Stream<Arguments> values() {
        final List<Arguments> values = new ArrayList<>();
        for (String name : CASES) {
            final SchemaDocument document = CoverageModels.all().get(name);
            if (document == null) continue;
            for (String folder : List.of("valid", "invalid")) {
                for (String file : files(name + "/" + folder)) {
                    final String dataset = name + "/" + folder + "/" + file;
                    values.add(Arguments.of(dataset, document, JsonFixtures.parse(JsonFixtures.readText("datasets/" + dataset)), expectsComposition(file)));
                }
            }
        }
        for (SuiteCase registered : SuiteCaseTest.registered()) {
            if (SUITE_FILES.stream().noneMatch(file -> registered.file().endsWith("/" + file))) continue;
            for (SuiteCatalog.Test test : registered.read().tests()) {
                values.add(Arguments.of(registered + " / " + test.description(), registered.model(), test.data(), false));
            }
        }
        return values.stream();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("values")
    void holdsTheReportOfEachAlternativeAlone(String name, SchemaDocument document, Object value, boolean expectsComposition) {
        final ValidationReport report = Validator.of(document).validate(value);
        final List<Anomaly> compositions = compositions(report.anomalies(), true);

        if (expectsComposition)
            assertFalse(compositions.isEmpty(), () -> name + " is named after a composition anomaly and produces none:\n" + report.format());
        for (Anomaly composition : compositions(report.anomalies(), false)) {
            final Object at = valueAt(value, composition.path());
            final Schema shape = shapeOf(document, composition, at);
            final List<Schema> alternatives = composition.expected().startsWith("any of") ? shape.logic().anyOf() : shape.logic().oneOf();
            for (Anomaly.Alternative alternative : composition.alternatives()) {
                final ValidationReport alone = Validator.of(document(document, alternatives.get(alternative.index()))).validate(at)
                        .prefixed(composition.path());
                assertEquals(alone.format(), ValidationReport.of(alternative.anomalies()).format(),
                        () -> name + ": alternative " + alternative.index() + " of the anomaly at " + composition.path());
            }
        }
    }

    /** The composition anomalies of a report, at every depth, with those of the selection of FR-057 or without them. */
    private static List<Anomaly> compositions(List<Anomaly> anomalies, boolean selected) {
        final List<Anomaly> found = new ArrayList<>();
        final Deque<Anomaly> pending = new ArrayDeque<>(anomalies);
        while (!pending.isEmpty()) {
            final Anomaly anomaly = pending.pop();
            final boolean composition = anomaly.category().equals(Category.NO_ALTERNATIVE_MATCHES)
                    || anomaly.category().equals(Category.SEVERAL_ALTERNATIVES_MATCH);
            if (composition && (selected || anomaly.selection().isEmpty())) found.add(anomaly);
            anomaly.alternatives().forEach(alternative -> pending.addAll(alternative.anomalies()));
        }
        return found;
    }

    /**
     * The composition of the model that gives this anomaly for this value: the shape whose validation of the value at the root gives the same anomaly, once
     * moved to its path. The model holds few compositions, so each one is tried.
     */
    private static Schema shapeOf(SchemaDocument document, Anomaly composition, Object value) {
        final String expected = ValidationReport.of(List.of(composition)).format();
        for (ModelGraph.Node node : ModelGraph.of(document).shapes()) {
            final Schema shape = node.schema();
            if (shape.logic().anyOf().isEmpty() && shape.logic().oneOf().isEmpty()) continue;
            for (Anomaly anomaly : Validator.of(document(document, shape)).validate(value).prefixed(composition.path()).anomalies()) {
                if (ValidationReport.of(List.of(anomaly)).format().equals(expected)) return shape;
            }
        }
        throw new AssertionError("No composition of the model gives the anomaly:\n" + expected);
    }

    private static SchemaDocument document(SchemaDocument document, Schema root) {
        final SchemaDocument.Builder builder = SchemaDocument.builder().root(root);
        document.definitions().forEach(builder::define);
        return builder.build();
    }

    /** The value at a path of the data. */
    private static Object valueAt(Object data, Path path) {
        Object current = data;
        for (PathSegment segment : path.segments()) {
            current = switch (segment) {
                case PathSegment.Index index -> ((List<?>) current).get(index.index());
                case PathSegment.Key key -> ((Map<?, ?>) current).get(key.name());
            };
        }
        return current;
    }

    /** A file named after a composition category expects at least one composition anomaly. */
    private static boolean expectsComposition(String file) {
        return file.startsWith(Category.NO_ALTERNATIVE_MATCHES.code()) || file.startsWith(Category.SEVERAL_ALTERNATIVES_MATCH.code());
    }

    private static List<String> files(String folder) {
        final String[] names = new File("src/test/resources/datasets/" + folder).list((directory, file) -> file.endsWith(".json"));
        if (names == null) return List.of();
        Arrays.sort(names);
        return List.of(names);
    }

    @Test
    void coversTheCasesOfThePhase() {
        assertTrue(values().count() >= 18, "the data sets of the phase are read");
    }
}
