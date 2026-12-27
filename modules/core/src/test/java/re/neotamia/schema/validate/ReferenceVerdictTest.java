package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.JsonFixtures;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.testing.ReferenceValidator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * SC-002: the verdict of the validator with the default severities is the one of networknt on the same model written in either dialect (research.md R2).
 *
 * <p>
 * Each file of {@code datasets/<case>/{valid,invalid}/} is validated three times: by this library, on the model, and by networknt on the text of
 * {@code SchemaWriter.draft07()} and on the text of {@code SchemaWriter.of(Dialect.DRAFT_2020_12)}. The dialect changes no constraint, so the two third-party
 * verdicts must be the same, and equal to the one of this library (FR-011, US3 scenario 3). The folder also states the expected verdict, so a file that both
 * agree on but that is in the wrong folder fails here.
 *
 * <p>
 * The claim is narrower for the standard formats: networknt is configured to assert {@code format} in both dialects ({@code formatAssertionsEnabled(true)} in
 * {@link NetworkntReferenceValidator}). A 2020-12 validator left at the default of the specification treats {@code format} as an annotation and accepts the
 * texts of {@code invalid-format} data sets, so the same verdict in both dialects holds for a format only with the assertion enabled. The written schema is
 * right either way; the limit is documented in the json-schema-output contract ("Standard formats and third-party verdicts").
 *
 * <h2>Names of the files</h2>
 *
 * <p>
 * A file is named {@code <category>.json}, or {@code <category>.<qualifier>.json} when a case has several files of one category, for example
 * {@code invalid-format.uuid.json}: its report holds anomalies of that core category and of no other. Any other name, such as {@code complete.json}, is
 * reserved to {@code valid/} and expects an empty report. A file of {@code invalid/} that fails for another reason than its name says fails here.
 *
 * <h2>Exclusions</h2>
 *
 * <p>
 * A case is excluded from the comparison with networknt (never from the verdict of this library) when the two libraries disagree on a point the contracts
 * settle in favour of this one. Each entry of {@link #EXCLUSIONS} carries its reason and its gap of {@code tasks.md}; {@link #theExclusionsAreStillNeeded()}
 * fails once an exclusion no longer matches a dataset.
 *
 * <p>
 * The list is <strong>empty</strong>: every file of every data set agrees, including the two cases the research expected to be delicate. Gap E6 ({@code uuid}
 * is not a draft-07 format) does not materialise: networknt asserts {@code format: "uuid"} in draft-07 like this library, so the file is compared. The local
 * formats are written as a {@code pattern}, so an invalid local date-time is an {@code invalid-format} here and a pattern failure there: the verdicts agree,
 * which is what SC-002 measures.
 */
class ReferenceVerdictTest {

    /**
     * The datasets excluded from the comparison with networknt in both dialects, by {@code <case>/<folder>/<file>}, with the reason.
     *
     * <p>
     * Empty: no datum diverges. The table exists so that a divergence met later (by a change of the datasets or of networknt) is documented here with its gap,
     * instead of being worked around silently.
     */
    private static final Map<String, String> EXCLUSIONS = Map.of();

    private static final ReferenceValidator NETWORKNT = new NetworkntReferenceValidator();

    private static final Set<String> CORE_CODES = Set.of(Category.MISSING_VALUE.code(), Category.UNKNOWN_KEY.code(), Category.WRONG_TYPE.code(),
            Category.OUT_OF_RANGE.code(), Category.NOT_MULTIPLE_OF.code(), Category.INVALID_FORMAT.code(), Category.PATTERN_MISMATCH.code(),
            Category.INVALID_LENGTH.code(), Category.INVALID_SIZE.code(), Category.DUPLICATE.code(), Category.NOT_IN_ENUM.code(),
            Category.DECIMAL_FOR_INTEGER.code(), Category.CYCLIC_VALUE.code(), Category.MISSING_KEY.code(), Category.NO_ALTERNATIVE_MATCHES.code(),
            Category.SEVERAL_ALTERNATIVES_MATCH.code(), Category.FORBIDDEN_SHAPE.code());

    @ParameterizedTest(name = "{0}")
    @MethodSource("datasets")
    void theVerdictIsTheOneOfNetworknt(String name, SchemaDocument document, String instance, boolean valid) {
        final ValidationReport report = Validator.of(document).validate(asValue(name));
        final boolean ours = report.isSuccess();

        assertEquals(valid, ours, () -> (valid ? "valid/" : "invalid/") + " is the expected verdict of " + name);
        assertEquals(expectedCategories(name), categories(report), () -> "the categories the name of " + name + " states");

        final String excluded = EXCLUSIONS.get(name);
        if (excluded != null) return;

        final boolean draft07 = NETWORKNT.validate(SchemaWriter.draft07().toJson(document), instance).isEmpty();
        assertEquals(ours, draft07, () -> name + ": networknt and this library disagree on the written draft-07 schema");

        final boolean draft202012 = NETWORKNT.validate(SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document), instance).isEmpty();
        assertEquals(draft07, draft202012, () -> name + ": networknt gives two verdicts for the same model in the two dialects");
        assertEquals(ours, draft202012, () -> name + ": networknt and this library disagree on the written 2020-12 schema");
    }

    @Test
    void everyCaseOfTheFixturesWithADatasetIsCompared() {
        assertEquals(
                Set.of("example", "all-shapes", "numbers", "formats", "local-formats", "ref-neighbors", "definitions-extracted", "extraction-segments",
                        "recursive", "required-keys", "dependencies", "property-counts", "composition", "conditional", "recursive-logic", "key-selection"),
                casesWithDatasets(), "the cases the comparison covers");
    }

    @Test
    void theExclusionsAreStillNeeded() {
        final Set<String> datasets = new LinkedHashSet<>();
        for (Object[] dataset : arguments()) {
            datasets.add((String) dataset[0]);
        }

        for (String excluded : EXCLUSIONS.keySet()) {
            assertTrue(datasets.contains(excluded), "the exclusion " + excluded + " matches no dataset");
        }
    }

    @Test
    void namesEachInvalidFileAfterACategory() {
        for (Object[] dataset : arguments()) {
            final String name = (String) dataset[0];
            if (!(Boolean) dataset[3]) assertEquals(1, expectedCategories(name).size(), () -> name + " is named after the category it fails with");
        }
    }

    /** The category the name of a file states: the part before its first dot, when it is a core category. */
    private static Set<String> expectedCategories(String dataset) {
        final String file = dataset.substring(dataset.lastIndexOf('/') + 1);
        final String code = file.substring(0, file.indexOf('.'));
        return CORE_CODES.contains(code) ? Set.of(code) : Set.of();
    }

    private static Set<String> categories(ValidationReport report) {
        final Set<String> codes = new LinkedHashSet<>();
        for (Anomaly anomaly : report.anomalies()) {
            codes.add(anomaly.category().code());
        }
        return codes;
    }

    static Stream<Arguments> datasets() {
        final List<Arguments> cases = new ArrayList<>();
        for (Object[] dataset : arguments()) {
            cases.add(Arguments.of(dataset[0], dataset[1], dataset[2], dataset[3]));
        }
        assertTrue(cases.size() >= 56, "every dataset file is compared");
        return cases.stream();
    }

    private static List<Object[]> arguments() {
        final List<Object[]> cases = new ArrayList<>();
        final SequencedMap<String, SchemaDocument> models = new LinkedHashMap<>(SampleModels.all());
        models.putAll(CoverageModels.all());
        models.forEach((name, document) -> {
            for (String folder : List.of("valid", "invalid")) {
                for (Path file : files(Path.of(datasetDirectory().toString(), name, folder))) {
                    final String dataset = name + "/" + folder + "/" + file.getFileName();
                    cases.add(new Object[]{dataset, document, JsonFixtures.readText("datasets/" + dataset), "valid".equals(folder)});
                }
            }
        });
        return cases;
    }

    private static Set<String> casesWithDatasets() {
        final Set<String> names = new LinkedHashSet<>();
        try (Stream<Path> directories = Files.list(datasetDirectory())) {
            directories.filter(Files::isDirectory).forEach(path -> names.add(path.getFileName().toString()));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the datasets.", e);
        }
        return names;
    }

    private static List<Path> files(Path directory) {
        if (!Files.isDirectory(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory + ".", e);
        }
    }

    private static Object asValue(String dataset) {
        return JsonFixtures.parse(JsonFixtures.readText("datasets/" + dataset));
    }

    private static Path datasetDirectory() {
        return Path.of(new File("src/test/resources/datasets").getAbsolutePath());
    }
}
