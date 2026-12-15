package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.JsonFixtures;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.testing.ReferenceValidator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * SC-002: the verdict of the validator with the default severities is the one of networknt on the same model
 * written in draft-07 (research.md R2).
 *
 * <p>Each file of {@code datasets/<case>/{valid,invalid}/} is validated three times: by this library, on the
 * model, and by networknt on the text of {@code SchemaWriter.draft07()} and on the text of
 * {@code SchemaWriter.of(Dialect.DRAFT_2020_12)}. The dialect changes no constraint, so the two third-party
 * verdicts must be the same, and equal to the one of this library (FR-011, US3 scenario 3). The folder also
 * states the expected verdict, so a file that both agree on but that is in the wrong folder fails here.
 *
 * <h2>Exclusions</h2>
 *
 * <p>A case is excluded from the comparison with networknt — never from the verdict of this library — when
 * the two libraries disagree on a point the contracts settle in favour of this one. Each entry of
 * {@link #EXCLUSIONS} carries its reason and its gap of {@code tasks.md}; {@link #theExclusionsAreStillNeeded()}
 * fails once an exclusion no longer matches a dataset.
 *
 * <p>The list is <strong>empty</strong>: every file of every data set agrees, including the two cases the
 * research expected to be delicate. Gap E6 ({@code uuid} is not a draft-07 format) does not materialise —
 * networknt asserts {@code format: "uuid"} in draft-07 like this library, so the file is compared. The
 * local formats are written as a {@code pattern}, so an invalid local date-time is an {@code invalid-format}
 * here and a pattern failure there: the verdicts agree, which is what SC-002 measures.
 */
class ReferenceVerdictTest {

    /**
     * The datasets excluded from the draft-07 comparison, by {@code <case>/<folder>/<file>}, with the reason.
     *
     * <p>Empty: no datum diverges. The table exists so that a divergence met later — by a change of the
     * datasets or of networknt — is documented here with its gap, instead of being worked around silently.
     */
    private static final Map<String, String> EXCLUSIONS = Map.of();

    private static final ReferenceValidator NETWORKNT = new NetworkntReferenceValidator();

    @ParameterizedTest(name = "{0}")
    @MethodSource("datasets")
    void theVerdictIsTheOneOfNetworknt(String name, SchemaDocument document, String instance, boolean valid) {
        final boolean ours = Validator.of(document).validate(asValue(name)).isSuccess();

        assertEquals(valid, ours, () -> (valid ? "valid/" : "invalid/") + " is the expected verdict of " + name);

        final String excluded = EXCLUSIONS.get(name);
        if (excluded != null) return;

        final boolean draft07 = NETWORKNT
                .validate(SchemaWriter.draft07().toJson(document), instance)
                .isEmpty();
        assertEquals(
                ours, draft07, () -> name + ": networknt and this library disagree on the written draft-07 schema");

        final boolean draft202012 = NETWORKNT
                .validate(SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document), instance)
                .isEmpty();
        assertEquals(
                draft07,
                draft202012,
                () -> name + ": networknt gives two verdicts for the same model in the two dialects");
        assertEquals(
                ours, draft202012, () -> name + ": networknt and this library disagree on the written 2020-12 schema");
    }

    @Test
    void everyCaseOfTheFixturesWithADatasetIsCompared() {
        assertEquals(
                Set.of(
                        "example",
                        "all-shapes",
                        "numbers",
                        "formats",
                        "local-formats",
                        "ref-neighbors",
                        "definitions-extracted",
                        "recursive"),
                casesWithDatasets(),
                "the cases the comparison covers");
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

    static Stream<Arguments> datasets() {
        final List<Arguments> cases = new ArrayList<>();
        for (Object[] dataset : arguments()) {
            cases.add(Arguments.of(dataset[0], dataset[1], dataset[2], dataset[3]));
        }
        assertTrue(cases.size() >= 39, "every dataset file is compared");
        return cases.stream();
    }

    private static List<Object[]> arguments() {
        final List<Object[]> cases = new ArrayList<>();
        SampleModels.all().forEach((name, document) -> {
            for (String folder : List.of("valid", "invalid")) {
                for (Path file : files(Path.of(datasetDirectory().toString(), name, folder))) {
                    final String dataset = name + "/" + folder + "/" + file.getFileName();
                    cases.add(new Object[] {
                        dataset, document, JsonFixtures.readText("datasets/" + dataset), "valid".equals(folder)
                    });
                }
            }
        });
        return cases;
    }

    private static Set<String> casesWithDatasets() {
        final Set<String> names = new LinkedHashSet<>();
        try (Stream<Path> directories = Files.list(datasetDirectory())) {
            directories
                    .filter(Files::isDirectory)
                    .forEach(path -> names.add(path.getFileName().toString()));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the datasets.", e);
        }
        return names;
    }

    private static List<Path> files(Path directory) {
        if (!Files.isDirectory(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + directory + ".", e);
        }
    }

    private static Object asValue(String dataset) {
        return JsonFixtures.read("datasets/" + dataset);
    }

    private static Path datasetDirectory() {
        return Path.of(new File("src/test/resources/datasets").getAbsolutePath());
    }
}
