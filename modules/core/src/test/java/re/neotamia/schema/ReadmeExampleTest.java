package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.opentest4j.AssertionFailedError;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.testing.NetworkntReferenceValidator;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.Severity;
import re.neotamia.schema.validate.ValidationOptions;
import re.neotamia.schema.validate.ValidationReport;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The Java snippets of the README, run as they are written: the example is the first contact of a third-party developer with the library (SC-005), so it must
 * neither rot nor lie.
 *
 * <p>
 * Each snippet sits in this file between a {@code // README <name>: begin} and a {@code // README <name>: end} comment. The build passes the path of the README
 * and of this source file as the {@code ntschema.readme} and {@code ntschema.readmeTest} system properties (both inputs of the test task), and
 * {@link #theReadmeShowsTheCodeThisTestRuns()} compares each snippet with its fenced block of the README, whitespace outside the literals aside, and the
 * imports of the example with the ones its code needs. The other tests run the snippets: the example writes a valid draft-07 schema (SC-001) and prints the
 * report the README shows; the dialect snippet writes the same draft-07 text and a valid 2020-12 schema, each dialect pinned, by a test of its own, to its
 * {@code readme-example} golden file, which the Kotlin DSL example is compared with too; and the strictness snippet turns the {@code decimal-for-integer}
 * warning into an error.
 */
public class ReadmeExampleTest {

    /**
     * The name of the golden files of the README example, {@code readme-example.draft-07.json} and {@code readme-example.2020-12.json}: they have no case in
     * {@code SampleModels}, so the tests that pair every golden file with its case count this one apart.
     */
    public static final String GOLDEN_CASE = "readme-example";

    private static final Pattern IMPORT = Pattern.compile("import ([\\w.]+);");
    private static final Pattern IMPORT_LINE = Pattern.compile("import\\s.*");
    private static final Pattern TYPE_NAME = Pattern.compile("\\b[A-Z]\\w*");

    @Test
    void theExampleOfTheReadmeDescribesWritesAndValidates() {
        final Example example = runExample();

        assertEquals(List.of(), new NetworkntReferenceValidator().validateSchema(example.json()), "a valid draft-07 schema");
        assertFalse(example.report().isSuccess());
        assertEquals(List.of("$.logLevel not-in-enum ERROR one of: \"OFF\", \"SEVERE\", \"WARNING\", \"INFO\", \"FINE\"" + " \"LOUD\"",
                "$.autosaveMinutes not-multiple-of ERROR multiple of 0.5 7.3",
                "$.prot unknown-key ERROR one of: server, worlds, plugins, permissions, motd, logLevel,"
                        + " autosaveMinutes, whitelist, spawnProtection, enableQuery, $schema \"prot\""),
                positionsAndFields(example.report()));
        final String shown = fencedBlock(readme(), "## Example", "text");
        assertEquals(shown, example.report().format(), "the report of the README");
        assertEquals(shown, example.printed(), "what the example prints");
    }

    /**
     * One test per dialect, so that each golden file is compared, or regenerated, even when the other one differs: a regeneration fails its test, and only its
     * own.
     */
    @ParameterizedTest
    @ValueSource(strings = {"draft-07", "2020-12"})
    void theExampleOfTheReadmeWritesItsGoldenFile(String dialect) {
        final String written = dialects(runExample().doc()).get(dialect);

        assertEquals(List.of(), new NetworkntReferenceValidator().validateSchema(written), "a valid " + dialect + " schema");
        Golden.assertMatches(written, GOLDEN_CASE + "." + dialect + ".json");
    }

    @Test
    void theDialectSnippetOfTheReadmeWritesBothDialects() {
        final Example example = runExample();
        final Map<String, String> written = dialects(example.doc());

        assertEquals(example.json(), written.get("draft-07"), "draft-07 is the default dialect");
        assertTrue(written.get("2020-12").contains("\"$defs\""), "the definitions under $defs");
    }

    @Test
    void theStrictnessSnippetOfTheReadmeTurnsTheWarningIntoAnError() {
        final SchemaDocument doc = runExample().doc();
        final Map<String, Object> config = Map.of("server", Map.of("host", "play.example.com", "port", 25565.0));
        final ValidationReport lenient = Validator.of(doc).validate(config);

        // README strictness: begin
        ValidationOptions strict = ValidationOptions.builder().severity(Category.DECIMAL_FOR_INTEGER, Severity.ERROR).build();
        ValidationReport report = Validator.of(doc, strict).validate(config);
        // README strictness: end

        assertTrue(lenient.isSuccess(), "a warning by default");
        assertEquals("WARNING $.server.port [decimal-for-integer] Expected integer, found 25565.0.\n", lenient.format());
        assertFalse(report.isSuccess(), "an error once strict");
        assertEquals("ERROR $.server.port [decimal-for-integer] Expected integer, found 25565.0.\n", report.format());
    }

    @Test
    void theReadmeShowsTheCodeThisTestRuns() {
        final String readme = readme();
        final String source = readText(property("ntschema.readmeTest"));
        final String example = fencedBlock(readme, "## Example", "java");
        assertEquals(normalised(mainBody(example)), normalised(snippet(source, "example")), "the example");
        assertEquals(importsNeededBy(snippet(source, "example"), source), importsOf(example), "the imports of the example");
        assertEquals(normalised(fencedBlock(readme, "## Choose the dialect", "java")), normalised(snippet(source, "dialect")), "the dialect");
        assertEquals(normalised(fencedBlock(readme, "## Strictness", "java")), normalised(snippet(source, "strictness")), "the strictness");
    }

    @Test
    void theImportsOfTheReadmeAreReadOneTypeAtATime() {
        assertEquals(List.of("a.B", "c.D"), importsOf("import c.D;\nvar x = 1;\nimport a.B;"));
        assertThrows(AssertionFailedError.class, () -> importsOf("import a.B;\nimport no.such.package_name.*;"), "a wildcard is not skipped");
        assertThrows(AssertionFailedError.class, () -> importsOf("import static a.B.c;"), "nor a static import");
        assertThrows(AssertionFailedError.class, () -> importsOf("import\ta.B;"), "nor an import followed by a tab");
    }

    @Test
    void theNormalisationKeepsTheLineFeedThatEndsALineComment() {
        final String code = "String draft07 = SchemaWriter.draft07().toJson(doc); // the default\nString draft2020 = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(doc);";

        assertEquals(normalised(code), normalised(
                "String draft07 = SchemaWriter.draft07().toJson(doc);   //  the   default  \n\n    String draft2020 =\n SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(doc);"),
                "the layout aside");
        assertNotEquals(normalised(code), normalised(
                "String draft07 = SchemaWriter.draft07().toJson(doc); // the default String draft2020 = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(doc);"),
                "a declaration moved into the comment");
        assertEquals("int a=1;//don't\nint b=2;", normalised("int a = 1; // don't\nint b = 2;"), "a quote inside a comment");
    }

    /**
     * What the README example builds, writes, reports and prints.
     */
    private record Example(SchemaDocument doc, String json, ValidationReport report, String printed) {
    }

    /**
     * Runs the README example, its standard output captured.
     */
    private static Example runExample() {
        final PrintStream standardOutput = System.out;
        final ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            // README example: begin
            SchemaDocument doc = SchemaDocument.builder()
                    .define("Server",
                            Schemas.object().property("host", Schemas.string().minLength(1).description("Host name"))
                                    .property("port", Schemas.integer().range(1, 65535).defaultValue(25565)).property("tls", Schemas.bool().defaultValue(true))
                                    .property("maxPlayers", Schemas.integer().range(1, 1000).defaultValue(100))
                                    .property("compression", Schemas.integer().range(0, 9).defaultValue(2)))
                    .define("World",
                            Schemas.object().property("name", Schemas.string().minLength(1)).property("seed", Schemas.integer().nullable(true))
                                    .property("difficulty", Schemas.enumOf("easy", "normal", "hard"))
                                    .property("viewDistance", Schemas.integer().range(2, 32).defaultValue(10))
                                    .property("keepInventory", Schemas.bool().defaultValue(false)))
                    .root(Schemas.object().property("server", Schemas.ref("Server")).property("worlds", Schemas.list(Schemas.ref("World")))
                            .property("plugins", Schemas.list(Schemas.string())).property("permissions", Schemas.map(Schemas.bool()))
                            .property("motd", Schemas.string().maxLength(64).markdownDescription("**Message** shown in the server list"))
                            .property("logLevel", Schemas.enumOf("OFF", "SEVERE", "WARNING", "INFO", "FINE"))
                            .property("autosaveMinutes", Schemas.number().range(0.5, 60).multipleOf(0.5).defaultValue(5.0))
                            .property("whitelist", Schemas.set(Schemas.string()))
                            .property("spawnProtection", Schemas.integer().range(0, 64).deprecated("Use the world settings."))
                            .property("enableQuery", Schemas.bool().defaultValue(false)).allowExtra("$schema"))
                    .build();

            String json = SchemaWriter.draft07().toJson(doc);

            Map<String, Object> config = new LinkedHashMap<>();
            config.put("server", Map.of("host", "play.example.com", "port", 25566));
            config.put("logLevel", "LOUD");
            config.put("autosaveMinutes", 7.3);
            config.put("prot", 25565);

            ValidationReport report = Validator.of(doc).validate(config);
            System.out.print(report.format());
            // README example: end

            return new Example(doc, json, report, printed.toString(StandardCharsets.UTF_8));
        } finally {
            System.setOut(standardOutput);
        }
    }

    /**
     * The text the dialect snippet of the README writes, by the name of its dialect in the golden files.
     */
    private static Map<String, String> dialects(SchemaDocument doc) {
        // README dialect: begin
        String draft07 = SchemaWriter.draft07().toJson(doc);
        String draft2020 = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(doc);
        // README dialect: end

        return Map.of("draft-07", draft07, "2020-12", draft2020);
    }

    private static List<String> positionsAndFields(ValidationReport report) {
        final List<String> found = new ArrayList<>();
        for (Anomaly anomaly : report.anomalies()) {
            final Severity severity = anomaly.severity();
            final Category category = anomaly.category();
            found.add(anomaly.path() + " " + category.code() + " " + severity + " " + anomaly.expected() + " " + anomaly.found());
        }
        return found;
    }

    private static String readme() {
        return readText(property("ntschema.readme"));
    }

    private static String property(String name) {
        final String value = System.getProperty(name);
        assertNotNull(value, "the " + name + " system property, set by the build script");
        return value;
    }

    private static String readText(String path) {
        try {
            return Files.readString(Path.of(path));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }

    /**
     * The content of the first {@code language} fenced block of the README section that starts with {@code heading}, each line ending with a line feed.
     */
    private static String fencedBlock(String readme, String heading, String language) {
        final int section = readme.indexOf("\n" + heading + "\n");
        assertTrue(section >= 0, "the README has a section " + heading);
        final int next = readme.indexOf("\n## ", section + 1);
        final String text = next < 0 ? readme.substring(section) : readme.substring(section, next);
        final String fence = "\n```" + language + "\n";
        final int start = text.indexOf(fence);
        assertTrue(start >= 0, "the section " + heading + " has a " + language + " block");
        final int end = text.indexOf("\n```", start + fence.length() - 1);
        assertTrue(end >= 0, "the " + language + " block of the section " + heading + " has a closing fence");
        return text.substring(start + fence.length(), end + 1);
    }

    /**
     * The body of the {@code main} method of a class, without its braces.
     */
    private static String mainBody(String example) {
        final List<String> lines = example.lines().toList();
        int main = 0;
        while (!lines.get(main).contains("public static void main(String[] args) {")) {
            main++;
        }
        final String closing = lines.get(main).substring(0, lines.get(main).indexOf("public")) + "}";
        int end = main + 1;
        while (!lines.get(end).equals(closing)) {
            end++;
        }
        return String.join("\n", lines.subList(main + 1, end));
    }

    /**
     * The lines of this source file between {@code // README <name>: begin} and {@code // README <name>: end}.
     */
    private static String snippet(String source, String name) {
        final List<String> lines = source.lines().map(String::strip).toList();
        final int begin = lines.indexOf("// README " + name + ": begin");
        final int end = lines.indexOf("// README " + name + ": end");
        assertTrue(begin >= 0 && end > begin, "the " + name + " snippet is marked in the test source");
        return String.join("\n", lines.subList(begin + 1, end));
    }

    /**
     * The imports of a README block, sorted: the qualified names its {@code import} lines name. An {@code import} line this cannot read, such as a wildcard,
     * fails rather than being skipped, since the comparison would then miss it.
     */
    private static List<String> importsOf(String block) {
        return block.lines().map(String::strip).filter(line -> IMPORT_LINE.matcher(line).matches()).map(line -> {
            final Matcher matcher = IMPORT.matcher(line);
            assertTrue(matcher.matches(), () -> "the README imports one type by its qualified name: " + line);
            return matcher.group(1);
        }).sorted().toList();
    }

    /**
     * The imports a snippet of this file needs, sorted: each type name of its code, outside the literals, that this file imports or that its package holds. The
     * README must import exactly these: a missing one would not compile, and an extra one, or one of the wrong package, would lie.
     */
    private static List<String> importsNeededBy(String snippet, String source) {
        final Map<String, String> imported = new LinkedHashMap<>();
        source.lines().map(IMPORT::matcher).filter(Matcher::matches)
                .forEach(matcher -> imported.put(matcher.group(1).substring(matcher.group(1).lastIndexOf('.') + 1), matcher.group(1)));
        final Set<String> needed = new TreeSet<>();
        TYPE_NAME.matcher(withoutLiterals(snippet)).results().map(MatchResult::group).forEach(name -> {
            if (imported.containsKey(name)) {
                needed.add(imported.get(name));
            } else if (isClass(ReadmeExampleTest.class.getPackageName() + "." + name)) {
                needed.add(ReadmeExampleTest.class.getPackageName() + "." + name);
            }
        });
        return List.copyOf(needed);
    }

    private static boolean isClass(String name) {
        try {
            Class.forName(name, false, ReadmeExampleTest.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * The code with the content of each text and character literal removed, so that a word inside a literal is not read as a name.
     */
    private static String withoutLiterals(String code) {
        final StringBuilder out = new StringBuilder();
        for (int index = 0; index < code.length(); index++) {
            final char character = code.charAt(index);
            out.append(character);
            if (character == '"' || character == '\'') {
                index = literalEnd(code, index);
                out.append(character);
            }
        }
        return out.toString();
    }

    /**
     * The index of the quote that closes the literal opened at {@code start}, a backslash escaping the character after it.
     */
    private static int literalEnd(String code, int start) {
        final char quote = code.charAt(start);
        int index = start + 1;
        while (code.charAt(index) != quote) {
            index += code.charAt(index) == '\\' ? 2 : 1;
        }
        return index;
    }

    /**
     * The code without its layout: outside the text and character literals, a run of whitespace that ends a {@code //} comment becomes one line feed, a run
     * between two identifier characters becomes one space and any other run disappears, so that the formatter of the test sources and the hand layout of the
     * README compare equal while a changed token, a changed space inside a literal, or code moved into a comment, does not. A quote inside a comment opens no
     * literal.
     */
    private static String normalised(String code) {
        final String text = code.strip();
        final StringBuilder out = new StringBuilder();
        boolean comment = false;
        int index = 0;
        while (index < text.length()) {
            final char character = text.charAt(index);
            if (Character.isWhitespace(character)) {
                int end = index;
                while (Character.isWhitespace(text.charAt(end))) {
                    end++;
                }
                if (comment && text.substring(index, end).indexOf('\n') >= 0) {
                    out.append('\n');
                    comment = false;
                } else if (isIdentifierPart(text.charAt(index - 1)) && isIdentifierPart(text.charAt(end))) {
                    out.append(' ');
                }
                index = end;
            } else if (!comment && (character == '"' || character == '\'')) {
                final int end = literalEnd(text, index);
                out.append(text, index, end + 1);
                index = end + 1;
            } else {
                comment = comment || text.startsWith("//", index);
                out.append(character);
                index++;
            }
        }
        return out.toString();
    }

    private static boolean isIdentifierPart(char character) {
        return Character.isLetterOrDigit(character) || character == '_' || character == '$';
    }
}
