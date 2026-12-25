package re.neotamia.schema.write;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.ReadmeExampleTest;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.testing.ReferenceValidator;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.SequencedMap;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SC-001: every schema written by the tests is accepted by the official meta-schema of its dialect.
 *
 * <p>
 * The golden files are discovered by listing the folder, so a case added later is covered without touching this test.
 */
class MetaSchemaConformanceTest {

    private static final String DRAFT_07_SUFFIX = ".draft-07.json";
    private static final String DRAFT_2020_12_SUFFIX = ".2020-12.json";

    private static final ReferenceValidator VALIDATOR = new NetworkntReferenceValidator();

    @ParameterizedTest(name = "{0}")
    @MethodSource("schemas")
    void everyWrittenSchemaIsAcceptedByItsMetaSchema(String name, String text) {
        final List<String> problems = VALIDATOR.validateSchema(text);

        assertEquals(List.of(), problems, name + " is accepted by the meta-schema of its dialect");
    }

    static Stream<Arguments> schemas() {
        final List<Path> goldens = goldens();
        final List<Arguments> cases = new ArrayList<>();
        for (Path golden : goldens) {
            cases.add(Arguments.of("golden/" + golden.getFileName(), read(golden)));
        }
        final SequencedMap<String, SchemaDocument> models = new LinkedHashMap<>(SampleModels.all());
        models.putAll(CoverageModels.all());
        models.forEach((name, document) -> {
            cases.add(Arguments.of("model/" + name, SchemaWriter.draft07().toJson(document)));
            cases.add(Arguments.of("model/" + name + " (2020-12)", SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document)));
        });

        final Set<String> expected = goldenCases();
        assertEquals(expected, baseNames(goldens, DRAFT_07_SUFFIX), "one draft-07 golden per case");
        assertEquals(expected, baseNames(goldens, DRAFT_2020_12_SUFFIX), "one 2020-12 golden per case");
        assertEquals(2 * expected.size(), goldens.size(), "every golden file names a case of one of the two dialects");
        assertEquals(2 * models.size(), cases.size() - goldens.size(), "each model is written in both dialects");
        return cases.stream();
    }

    /** The cases that have a golden in both dialects: those of the writer, those of the definitions, the README example and the cases of spec 002. */
    private static Set<String> goldenCases() {
        final Set<String> names = new LinkedHashSet<>(SchemaWriterTest.GOLDEN_CASES);
        names.addAll(DefinitionsTest.CASES);
        names.add(ReadmeExampleTest.GOLDEN_CASE);
        names.addAll(CoverageModels.all().keySet());
        return names;
    }

    private static Set<String> baseNames(List<Path> goldens, String suffix) {
        final Set<String> names = new LinkedHashSet<>();
        goldens.stream().map(path -> path.getFileName().toString()).filter(name -> name.endsWith(suffix))
                .forEach(name -> names.add(name.substring(0, name.length() - suffix.length())));
        return names;
    }

    private static List<Path> goldens() {
        try (Stream<Path> files = Files.list(goldenDirectory())) {
            return files.filter(path -> path.getFileName().toString().endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the golden directory.", e);
        }
    }

    /**
     * The names of every JSON file of the golden directory, whatever its dialect, sorted.
     *
     * @return the file names, for example {@code example.draft-07.json}
     */
    static List<String> goldenFileNames() {
        try (Stream<Path> files = Files.list(goldenDirectory())) {
            return files.map(path -> path.getFileName().toString()).filter(name -> name.endsWith(".json")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the golden directory.", e);
        }
    }

    private static Path goldenDirectory() {
        return Path.of(new File("src/test/resources/golden").getAbsolutePath());
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }
}
