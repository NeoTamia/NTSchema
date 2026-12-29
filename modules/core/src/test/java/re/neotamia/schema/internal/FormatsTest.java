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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.StringFormat;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.testing.JsonFixtures;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;
import java.net.URISyntaxException;
import java.net.URL;

/**
 * The strict checks of the standard formats, and the two local ones (FR-004, FR-009; research.md R7 and R17).
 *
 * <p>
 * The reference is the JSON-Schema-Test-Suite, copied into the test resources: for each case whose data is a text, the verdict of {@link Formats} must be the
 * one of the suite. The cases whose data is not a text are ignored, a format applying only to texts. When the suite and this library diverge, the suite decides
 * (R7) and the divergence is excluded here, with its reason; the table is empty today.
 */
class FormatsTest {

    /**
     * The cases the suite decides differently, keyed by {@code <dialect>/<format>:<data>}, with the reason of the exclusion.
     */
    private static final Map<String, String> EXCLUSIONS = Map.of();

    /** The length of the texts that would overflow the stack of an engine recursing once per character. */
    private static final int MILLION = 1_000_000;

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
                            failures.add(dialect + " " + format + " " + readable(text) + ": expected " + expected + ", got " + actual + " ("
                                    + test.get("description") + ")");
                        }
                    }
                }
            }
        }

        assertTrue(failures.isEmpty(), "the suite decides:\n" + String.join("\n", failures));
        assertEquals(593, checked, "the number of text cases of the suite");
    }

    @Test
    void namesTheStandardFormatsAndTheirExpectation() {
        assertEquals(Optional.of(StringFormat.DATE), Formats.byJsonName("date"));
        assertEquals(Optional.of(StringFormat.TIME), Formats.byJsonName("time"));
        assertEquals(Optional.of(StringFormat.DATE_TIME), Formats.byJsonName("date-time"));
        assertEquals(Optional.of(StringFormat.URI), Formats.byJsonName("uri"));
        assertEquals(Optional.of(StringFormat.EMAIL), Formats.byJsonName("email"));
        assertEquals(Optional.of(StringFormat.UUID), Formats.byJsonName("uuid"));
        assertEquals(Optional.of(StringFormat.REGEX), Formats.byJsonName("regex"));
        assertEquals(Optional.empty(), Formats.byJsonName("local-date-time"));
        assertEquals(Optional.empty(), Formats.byJsonName("duration"));

        assertTrue(Formats.expected(StringFormat.DATE).contains("date"));
        assertTrue(Formats.expected(StringFormat.TIME).contains("time"));
        assertTrue(Formats.expected(StringFormat.DATE_TIME).contains("date-time"));
        assertTrue(Formats.expected(StringFormat.URI).contains("uri"));
        assertTrue(Formats.expected(StringFormat.EMAIL).contains("email"));
        assertTrue(Formats.expected(StringFormat.UUID).contains("uuid"));
        assertTrue(Formats.expected(StringFormat.REGEX).contains("regex"));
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
        assertFalse(Formats.matches(StringFormat.DATE_TIME, "2026-01-01T10:00:00"), "a standard date-time without offset is an invalid format");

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
        assertFalse(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00:00Z"), "a local date-time carries no offset");
        assertFalse(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00\n"), "a trailing line break is refused");
        assertTrue(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00:00.123456789"));

        assertTrue(Formats.matches(StringFormat.LOCAL_TIME, "10:00"));
        assertTrue(Formats.matches(StringFormat.LOCAL_TIME, "10:00:00.123456789"));
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "10:00:00.1234567890"), "ten digits of fraction");
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "24:00"));
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "10:00\n"), "a trailing line break is refused");
    }

    @Test
    void decidesEachRuleOfTheUriAndOfTheMailboxAsTheirGrammars() {
        for (String text : List.of("a+b-c.d:x", "a1:x", "a:#/?:@", "a:?x#y", "a:#x?y", "a://user:pw@h:80/p", "a://[::1]", "a://[::1]:80", "a://", "a://h:",
                "a:%41", "a:%a1", "a:%A1", "a:_~-.", "a:a@", "z:Z", "A:z", "a://@h")) {
            assertTrue(Formats.matches(StringFormat.URI, text), text);
        }
        for (String text : List.of(":a", "1a:b", "a b:c", "a:#a b", "a:?a b", "a://u ser@h", "a://[::1", "a://[zz]", "a://[::1]x", "a://[::1]:8a", "a:%",
                "a:%4", "a:%4g", "a:%g4", "a:%@1", "a:%`1", "a:/a b", "a://h/p q", "a:a{", "a:a[", "a:a`", "a://h:x")) {
            assertFalse(Formats.matches(StringFormat.URI, text), text);
        }
        for (String text : List.of("\"a\"@x.com", "\"a\\b\"@x.com", "a@[127.0.0.1]", "a@[IPv6:::1]", "a@x-y.z", "a@X9.com", "a{b@x", "a~b@x", "\"a b\"@x",
                "\"a\\\\\"@x", "\"\"@x")) {
            assertTrue(Formats.matches(StringFormat.EMAIL, text), text);
        }
        for (String text : List.of("@x.com", "\"a\\@x.com", "\"a\"b@x.com", "\"a\\\"@x.com", "\"abc@x.com", "a@[127.0.0.1", "a@[", "a@[x]", "a@", "a@x..y",
                "a@-x", "a@x-", "a@x_y", ".a@x", "a..b@x", "a.@x", "a b@x", "a@x.", "a@.x", "a@x@y", "\"a\u0001\"@x.com", "\"a\\\u0001\"@x.com",
                "\"a\u007f\"@x.com")) {
            assertFalse(Formats.matches(StringFormat.EMAIL, text), text);
        }
    }

    @Test
    void acceptsTheVersionFlagOfAnIpLiteralOfTheFutureInEitherCase() {
        assertTrue(Formats.matches(StringFormat.URI, "a://[v1.x]"), "the flag of RFC 3986 is the quoted string \"v\"");
        assertTrue(Formats.matches(StringFormat.URI, "a://[V1.x]"), "and a quoted string of RFC 5234 ignores the case");
        assertFalse(Formats.matches(StringFormat.URI, "a://[w1.x]"), "another letter is no flag");
    }

    @Test
    void checksTheRegexFormatOnItsSyntaxAlone() {
        assertTrue(Formats.matches(StringFormat.REGEX, ""));
        assertTrue(Formats.matches(StringFormat.REGEX, "([abc])+\\s+$"));
        assertTrue(Formats.matches(StringFormat.REGEX, "(?<year>\\d{4})-\\k<year>"), "the named group of ECMA-262 2025");
        assertTrue(Formats.matches(StringFormat.REGEX, "(?i:a)"), "a modifier group");
        assertTrue(Formats.matches(StringFormat.REGEX, "\\p{L}"), "a property escape, which needs Unicode mode");
        assertTrue(Formats.matches(StringFormat.REGEX, "\\u{1F600}"), "a code point escape");
        assertFalse(Formats.matches(StringFormat.REGEX, "^(abc]"), "an unclosed group");
        assertFalse(Formats.matches(StringFormat.REGEX, "*a"), "a quantifier with nothing to repeat");
        assertFalse(Formats.matches(StringFormat.REGEX, "[z-a]"), "a class range out of order");
        assertFalse(Formats.matches(StringFormat.REGEX, "\\"), "a trailing backslash");
        assertFalse(Formats.matches(StringFormat.REGEX, "a)"), "an unmatched parenthesis");
        assertFalse(Formats.matches(StringFormat.REGEX, "\\a"), "an identity escape of a letter in Unicode mode");

        // The syntax only: a text that ECMA-262 accepts is valid, even where the translation of the patterns refuses the construct.
        assertTrue(Formats.matches(StringFormat.REGEX, "(?<=\\d+\\.\\d+)x"), "a lookbehind that the translation refuses still writes a valid regex");
        assertTrue(Formats.matches(StringFormat.REGEX, "x{99999999999}"), "a count beyond the one of the translator");
        assertTrue(Formats.matches(StringFormat.REGEX, "(?i:(a)\\1)"), "a backreference inside an i scope, which the translation refuses");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheRegexFormatAsItsGolden(Dialect dialect) {
        final String suffix = dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12";

        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.formatsRegex()), "formats-regex." + suffix + ".json");
    }

    @Test
    void readsAMillionCharactersOfEveryFormatWithoutRecursing() {
        final String run = "a".repeat(MILLION);
        final String digits = "1".repeat(MILLION);

        assertTrue(Formats.matches(StringFormat.URI, "https://example.com/?q=" + run), "a long query");
        assertTrue(Formats.matches(StringFormat.URI, "https://example.com/" + "a/".repeat(MILLION / 2)), "a long path of segments");
        assertTrue(Formats.matches(StringFormat.URI, "https://example.com/#" + run), "a long fragment");
        assertTrue(Formats.matches(StringFormat.URI, "https://" + run + ".com:8080/"), "a long host");
        assertTrue(Formats.matches(StringFormat.URI, "https://" + "%41".repeat(MILLION / 3) + "@example.com"), "a long user information");
        assertTrue(Formats.matches(StringFormat.URI, "https://[v1." + run + "]/"), "a long IP-literal of the future");
        assertTrue(Formats.matches(StringFormat.URI, "urn:" + "a:".repeat(MILLION / 2)), "a long rootless path");
        assertFalse(Formats.matches(StringFormat.URI, "https://example.com/?q=" + run + " "), "a long query ended by a space");
        assertFalse(Formats.matches(StringFormat.URI, run), "a long text without a scheme");

        assertTrue(Formats.matches(StringFormat.EMAIL, "a.".repeat(MILLION / 2) + "a@example.com"), "a long dot-atom");
        assertTrue(Formats.matches(StringFormat.EMAIL, "\"" + "\\\"".repeat(MILLION / 2) + "\"@example.com"), "a long quoted string");
        assertTrue(Formats.matches(StringFormat.EMAIL, "joe@" + "a.".repeat(MILLION / 2) + "com"), "a long domain");
        assertFalse(Formats.matches(StringFormat.EMAIL, "a.".repeat(MILLION / 2) + "@example.com"), "a long dot-atom ended by a dot");
        assertFalse(Formats.matches(StringFormat.EMAIL, "joe@[" + digits + "]"), "a long address literal");

        assertTrue(Formats.matches(StringFormat.DATE_TIME, "2026-01-01T10:00:00." + digits + "Z"), "a long fraction of a second");
        assertTrue(Formats.matches(StringFormat.TIME, "10:00:00." + digits + "Z"), "a long fraction of a second");
        assertFalse(Formats.matches(StringFormat.DATE, "2026-01-01" + digits));
        assertFalse(Formats.matches(StringFormat.UUID, run));
        assertFalse(Formats.matches(StringFormat.LOCAL_DATE_TIME, "2026-01-01T10:00:00." + digits), "more than nine digits of fraction");
        assertFalse(Formats.matches(StringFormat.LOCAL_TIME, "10:00:00." + digits), "more than nine digits of fraction");
    }

    private static StringFormat jsonFormat(String name) {
        return Formats.byJsonName(name).orElseThrow(() -> new IllegalStateException("Unknown format \"" + name + "\"."));
    }

    private static List<String> formatNames(String dialect) {
        final URL directory = FormatsTest.class.getResource("/test-suite/" + dialect + "/optional/format");
        if (directory == null) throw new IllegalStateException("Missing the test-suite folder of " + dialect + ".");
        try (Stream<Path> files = Files.list(Path.of(directory.toURI()))) {
            final List<String> names = new ArrayList<>();
            files.filter(file -> file.getFileName().toString().endsWith(".json")).sorted()
                    .forEach(file -> names.add(file.getFileName().toString().replace(".json", "")));
            return names;
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list the format files of " + dialect + ".", e);
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Cannot read the format files of " + dialect + ".", e);
        }
    }

    private static String readable(String text) {
        return "\"" + text.replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t") + "\"";
    }
}
