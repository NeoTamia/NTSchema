package re.neotamia.schema.write;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.testing.ReferenceValidator;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SC-001: every schema written by the tests is accepted by the official meta-schema of its dialect.
 *
 * <p>
 * The golden files are discovered by listing the folder, so a case added later is covered without touching this test.
 */
class MetaSchemaConformanceTest {

    private static final ReferenceValidator VALIDATOR = new NetworkntReferenceValidator();

    @ParameterizedTest(name = "{0}")
    @MethodSource("schemas")
    void everyWrittenSchemaIsAcceptedByItsMetaSchema(String name, String text) {
        final List<String> problems = VALIDATOR.validateSchema(text);

        assertEquals(List.of(), problems, name + " is accepted by the meta-schema of its dialect");
    }

    static Stream<Arguments> schemas() {
        final List<Arguments> cases = new ArrayList<>();
        for (Path golden : goldens()) {
            cases.add(Arguments.of("golden/" + golden.getFileName(), read(golden)));
        }
        SampleModels.all().forEach((name, document) -> {
            cases.add(Arguments.of("model/" + name, SchemaWriter.draft07().toJson(document)));
            cases.add(Arguments.of("model/" + name + " (2020-12)", SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document)));
        });
        assertTrue(cases.size() >= 21, "the goldens and the models of both dialects are covered");
        return cases.stream();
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
