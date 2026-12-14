package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.StringFormat;
import re.neotamia.schema.testing.JsonFixtures;

/**
 * The strict checks of the six standard formats, and the two local ones (FR-004, FR-009; research.md R7).
 *
 * <p>The reference is the JSON-Schema-Test-Suite, copied into the test resources: for each case whose data is
 * a text, the verdict of {@link Formats} must be the one of the suite. The cases whose data is not a text are
 * ignored, a format applying only to texts. When the suite and this library diverge, the suite decides (R7)
 * and the divergence is excluded here, with its reason; the table is empty today.
 */
class FormatsTest {

    /**
     * The cases the suite decides differently, keyed by {@code <dialect>/<format>:<data>}, with the reason of
     * the exclusion.
     */
    private static final Map<String, String> EXCLUSIONS = Map.of();

    @Test
    void followsTheJsonSchemaTestSuite() {
        final List<String> failures = new ArrayList<>();
        int checked = 0;
        for (String dialect : List.of("draft7", "draft2020-12")) {
            for (String format : formatNames(dialect)) {
                final String directory = "/test-suite/" + dialect + "/optional/format/";
                for (Object caseObject : JsonFixtures.readList(directory.substring(1) + format + ".json")) {
                    final Map<?, ?> testCase = (Map<?, ?>) caseObject;
                    for (Object testObject : (List<?>) testCase.get("tests")) {
                        final Map<?, ?> test = (Map<?, ?>) testObject;
                        final Object data = test.get("data");
                        if (!(data instanceof String text)) continue;
                        final String key = dialect + "/" + format + ":" + text;
                        if (EXCLUSIONS.containsKey(key)) continue;
                        checked++;
                        final boolean expected = (Boolean) test.get("valid");
                        final boolean actual = Formats.matches(jsonFormat(format), text);
                        if (actual != expected) {
                            failures.add(dialect + " " + format + " " + readable(text) + ": expected " + expected
                                    + ", got " + actual + " (" + test.get("description") + ")");
                        }
                    }
                }
            }
        }

        assertTrue(failures.isEmpty(), "the suite decides:\n" + String.join("\n", failures));
        assertEquals(569, checked, "the number of text cases of the suite");
    }

    @Test
    void namesTheStandardFormatsAndTheirExpectation() {
        assertEquals(Optional.of(StringFormat.DATE), Formats.byJsonName("date"));
        assertEquals(Optional.of(StringFormat.TIME), Formats.byJsonName("time"));
        assertEquals(Optional.of(StringFormat.DATE_TIME), Formats.byJsonName("date-time"));
        assertEquals(Optional.of(StringFormat.URI), Formats.byJsonName("uri"));
        assertEquals(Optional.of(StringFormat.EMAIL), Formats.byJsonName("email"));
        assertEquals(Optional.of(StringFormat.UUID), Formats.byJsonName("uuid"));
        assertEquals(Optional.empty(), Formats.byJsonName("local-date-time"));
        assertEquals(Optional.empty(), Formats.byJsonName("duration"));

        assertTrue(Formats.expected(StringFormat.DATE).contains("date"));
        assertTrue(Formats.expected(StringFormat.TIME).contains("time"));
        assertTrue(Formats.expected(StringFormat.DATE_TIME).contains("date-time"));
        assertTrue(Formats.expected(StringFormat.URI).contains("uri"));
        assertTrue(Formats.expected(StringFormat.EMAIL).contains("email"));
        assertTrue(Formats.expected(StringFormat.UUID).contains("uuid"));
        assertTrue(Formats.expected(StringFormat.LOCAL_DATE_TIME).contains("date"));
    }

    @Test
    void checksTheStandardFormatsStrictly() {
        assertTrue(Formats.matches(StringFormat.DATE, "2026-01-01"));
        assertFalse(Formats.matches(StringFormat.DATE, "2026-01-01 "), "no trailing space");
        assertFalse(Formats.matches(StringFormat.DATE, "2026-02-30"));
        assertTrue(Formats.matches(StringFormat.DATE, "2024-02-29"), "a leap year");

        assertTrue(Formats.matches(StringFormat.DATE_TIME, "2026-01-01T10:00:00Z"));
        assertTrue(Formats.matches(StringFormat.DATE_TIME, "2026-01-01t10:00:00.123z"), "T and Z are insensitive");
        assertFalse(
                Formats.matches(StringFormat.DATE_TIME, "2026-01-01T10:00:00"),
                "a standard date-time without offset is an invalid format");

        assertTrue(Formats.matches(StringFormat.URI, "https://example.com/a?b=c#d"));
        assertFalse(Formats.matches(StringFormat.URI, "/relative"), "a scheme is mandatory");
        assertTrue(Formats.matches(StringFormat.EMAIL, "joe.bloggs@example.com"));
        assertFalse(Formats.matches(StringFormat.EMAIL, "joe.bloggs"), "an address without domain");
        assertTrue(Formats.matches(StringFormat.UUID, "2eb8aa08-aa98-11ea-b4aa-73b441d16380"));
        assertTrue(Formats.matches(StringFormat.UUID, "2EB8AA08-AA98-11EA-B4AA-73B441D16380"), "case insensitive");
        assertFalse(Formats.matches(StringFormat.UUID, "2eb8aa08-aa98-11ea-b4aa-73b441d1638"), "too short");
    }

    @Test
    void checksTheLocalPatternsStrictly() {
        assertTrue(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00"));
        assertTrue(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-02-31T10:00:00"), "the day is not checked");
        assertFalse(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-13-01T10:00:00"), "no month 13");
        assertFalse(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T24:00:00"), "no hour 24");
        assertFalse(
                Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00:00Z"),
                "a local date-time carries no offset");
        assertFalse(
                Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00\n"),
                "a trailing line break is refused");
        assertTrue(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00:00.123456789"));

        assertTrue(Formats.matches(StringFormat.LOCAL_TIME, "10:00"));
        assertTrue(Formats.matches(StringFormat.LOCAL_TIME, "10:00:00.123456789"));
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "10:00:00.1234567890"), "ten digits of fraction");
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "24:00"));
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "10:00\n"), "a trailing line break is refused");
    }

    private static StringFormat jsonFormat(String name) {
        return Formats.byJsonName(name)
                .orElseThrow(() -> new IllegalStateException("Unknown format \"" + name + "\"."));
    }

    private static List<String> formatNames(String dialect) {
        final java.net.URL directory = FormatsTest.class.getResource("/test-suite/" + dialect + "/optional/format");
        if (directory == null) throw new IllegalStateException("Missing the test-suite folder of " + dialect + ".");
        try (Stream<Path> files = Files.list(Path.of(directory.toURI()))) {
            final List<String> names = new ArrayList<>();
            files.filter(file -> file.getFileName().toString().endsWith(".json"))
                    .sorted()
                    .forEach(file -> names.add(file.getFileName().toString().replace(".json", "")));
            return names;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the format files of " + dialect + ".", e);
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException("Cannot read the format files of " + dialect + ".", e);
        }
    }

    private static String readable(String text) {
        return "\"" + text.replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }
}
