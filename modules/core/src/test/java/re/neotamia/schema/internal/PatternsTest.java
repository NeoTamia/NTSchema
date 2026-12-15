package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.InvalidSchemaException;
import re.neotamia.schema.testing.JsonFixtures;

/**
 * The patterns of the model: the whitelist of research.md R8, the translations of the constructs whose
 * meaning differs between ECMA-262 and {@code java.util.regex}, and the corpus
 * {@code optional/ecmascript-regex.json} of the JSON-Schema-Test-Suite.
 */
class PatternsTest {

    private static final String LOCATION = "$.pattern";

    /** A pattern refused by the whitelist, and the construct the message must name. */
    private static final List<String[]> REFUSED = List.of(
            new String[] {"a]", "]"},
            new String[] {"a}", "}"},
            new String[] {"a)", ")"},
            new String[] {"a[", "["},
            new String[] {"a\\", "\\"},
            new String[] {"[a&", "["},
            new String[] {"[a-", "["},
            new String[] {"[]a]", "[]"},
            new String[] {"\\-", "\\-"},
            new String[] {"\\1", "\\1"},
            new String[] {"\\k<n>", "\\k"},
            new String[] {"\\ca", "\\c"},
            new String[] {"\\0", "\\0"},
            new String[] {"\\01", "\\0"},
            new String[] {"\\x", "\\x"},
            new String[] {"\\x4", "\\x"},
            new String[] {"\\x4Z", "\\x"},
            new String[] {"\\xZZ", "\\x"},
            new String[] {"\\u", "\\u"},
            new String[] {"\\u12", "\\u"},
            new String[] {"\\uZZZZ", "\\u"},
            new String[] {"\\u{41", "\\u{"},
            new String[] {"\\u{}", "\\u{}"},
            new String[] {"\\u{zz}", "\\u{zz}"},
            new String[] {"\\u{4G}", "\\u{4G}"},
            new String[] {"\\u{g}", "\\u{g}"},
            new String[] {"\\u{/}", "\\u{/}"},
            new String[] {"(?=a)*a", "*"},
            new String[] {"^*a", "*"},
            new String[] {"$*", "*"},
            new String[] {"\\b+a", "+"},
            new String[] {"(?<=a)*b", "*"},
            new String[] {"a{2}{3}", "{3}"},
            new String[] {"^{2}a", "{2}"},
            new String[] {"a{2", "{"},
            new String[] {"a{2,3", "{"},
            new String[] {"a{2,x}", "{"},
            new String[] {"[\\w-a]", "range"},
            new String[] {"[a-\\d]", "range"},
            new String[] {"[\\b]", "\\b"},
            new String[] {"[\\B]", "\\B"},
            new String[] {"\\N{DIGIT ONE}", "\\N"},
            new String[] {"\\b{g}", "\\b"},
            new String[] {"(", "("},
            new String[] {"(a", "("},
            new String[] {"(?", "(?"},
            new String[] {"(?<", "(?<"},
            new String[] {"(?[a]", "(?["},
            new String[] {"(?i", "(?i"},
            new String[] {"(?P<a>x)", "(?P"},
            new String[] {"++", "+"},
            new String[] {"a*+", "+"},
            new String[] {"(?>a)", "(?>"},
            new String[] {"(?i)a", "(?i"},
            new String[] {"(?i:a)", "(?i:"},
            new String[] {"\\Qa\\E", "\\Q"},
            new String[] {"\\p{L}", "\\p"},
            new String[] {"\\p{Alpha}", "\\p"},
            new String[] {"\\P{L}", "\\P"},
            new String[] {"[a-z&&[^e]]", "&&"},
            new String[] {"[a[b]]", "["},
            new String[] {"\\h", "\\h"},
            new String[] {"\\H", "\\H"},
            new String[] {"\\v", "\\v"},
            new String[] {"\\V", "\\V"},
            new String[] {"\\R", "\\R"},
            new String[] {"\\X", "\\X"},
            new String[] {"\\e", "\\e"},
            new String[] {"\\a", "\\a"},
            new String[] {"\\x{41}", "\\x{"},
            new String[] {"\\A", "\\A"},
            new String[] {"\\z", "\\z"},
            new String[] {"\\Z", "\\Z"},
            new String[] {"\\G", "\\G"},
            new String[] {"a{", "{"});

    @Test
    void refusesEveryConstructOutsideTheWhitelist() {
        final List<String> failures = new ArrayList<>();
        for (String[] refused : REFUSED) {
            final String pattern = refused[0];
            final InvalidSchemaException failure = assertThrows(
                    InvalidSchemaException.class, () -> Patterns.compile(pattern, LOCATION), "refused: " + pattern);
            if (!failure.getMessage().contains(refused[1])) {
                failures.add(
                        pattern + " -> expected the message to name " + refused[1] + ", got " + failure.getMessage());
            }
            if (!LOCATION.equals(failure.location())) {
                failures.add(pattern + " -> expected the location " + LOCATION + ", got " + failure.location());
            }
        }
        assertEquals(List.of(), failures, "each refusal names its construct at the location of the pattern");
    }

    @Test
    void wrapsThePatternsThatTheWhitelistAcceptsButJavaRefuses() {
        assertThrows(
                InvalidSchemaException.class,
                () -> Patterns.compile("(?<n_1>a)", LOCATION),
                "Java group names do not allow `_`");
    }

    @Test
    void acceptsTheConstructsOfTheWhitelist() {
        assertTrue(Patterns.compile("a/b", LOCATION).matcher("a/b").find(), "a bare `/` is a literal");
        assertTrue(Patterns.compile("\\/", LOCATION).matcher("/").find(), "an escaped slash");
        assertTrue(Patterns.compile("^https?://x", LOCATION).matcher("http://x").find(), "a URI-like pattern");
        assertTrue(Patterns.compile("(?<n>a)", LOCATION).matcher("a").find(), "a named group");
        assertTrue(Patterns.compile("(?<=a)b", LOCATION).matcher("ab").find(), "a lookbehind");
        assertTrue(Patterns.compile("[\\d-]", LOCATION).matcher("-").find(), "a hyphen at the end of a class");
        assertTrue(Patterns.compile("[(.$^]", LOCATION).matcher(".").find(), "syntax characters in a class");
        assertTrue(Patterns.compile("a{2,3}?", LOCATION).matcher("aaa").find(), "a lazy quantifier");
        assertTrue(Patterns.compile("(?:a|b)+", LOCATION).matcher("ab").find(), "a non-capturing group");
        assertTrue(Patterns.compile("(?!a)b", LOCATION).matcher("b").find(), "a negative lookahead");
        assertTrue(
                Patterns.compile("^[-+]?[0-9]+$", LOCATION).matcher("-12").find(),
                "a hyphen at the head of a class is a literal");
        assertTrue(Patterns.compile("^[-+]?[0-9]+$", LOCATION).matcher("+12").find(), "and the rest of the class");
        assertFalse(
                Patterns.compile("[^-a]", LOCATION).matcher("-").find(),
                "a hyphen at the head of a negated class is a literal");
        assertFalse(Patterns.compile("[^-a]", LOCATION).matcher("a").find(), "the negated character");
        assertTrue(Patterns.compile("[^-a]", LOCATION).matcher("b").find(), "anything but `-` and `a`");
        assertTrue(Patterns.compile("[-a]", LOCATION).matcher("-").find(), "a hyphen alone at the head");
        assertTrue(
                Patterns.compile("[!-&]", LOCATION).matcher("$").find(),
                "a lone `&` is a single character and closes the range it ends");
        assertFalse(Patterns.compile("[!-&]", LOCATION).matcher("a").find(), "and the range stops at it");
        assertTrue(
                Patterns.compile("[!-&-\\d]", LOCATION).matcher("&").find(),
                "a lone `&` completes the range it ends, so the hyphen after it is a literal");
        assertTrue(Patterns.compile("[!-&-\\d]", LOCATION).matcher("-").find(), "the literal hyphen");
        assertTrue(Patterns.compile("[!-&-\\d]", LOCATION).matcher("5").find(), "and the class goes on");
        assertFalse(Patterns.compile("[!-&-\\d]", LOCATION).matcher("a").find(), "outside the range it closes");
        assertTrue(
                Patterns.compile("[a-c-\\d]", LOCATION).matcher("-").find(),
                "a hyphen right after a completed range is a literal");
        assertTrue(Patterns.compile("[a-c-\\d]", LOCATION).matcher("1").find(), "and the class goes on");
        assertFalse(Patterns.compile("[a-c-\\d]", LOCATION).matcher("d").find(), "without reopening the range");
    }

    @Test
    void acceptsACapturingGroupAndTheNegativeLookbehind() {
        assertTrue(Patterns.compile("(a)(b)", LOCATION).matcher("ab").find(), "a plain capturing group");
        assertTrue(Patterns.compile("(?<!a)b", LOCATION).matcher("cb").find(), "a negative lookbehind");
        assertFalse(Patterns.compile("(?<!a)b", LOCATION).matcher("ab").find(), "and what it excludes");
    }

    @Test
    void readsTheHexadecimalEscapes() {
        assertTrue(Patterns.compile("^\\x41$", LOCATION).matcher("A").find(), "a two-digit escape");
        assertTrue(Patterns.compile("^\\u0041$", LOCATION).matcher("A").find(), "a four-digit escape");
        assertFalse(Patterns.compile("^\\x41$", LOCATION).matcher("B").find(), "the code point is what it names");
        assertTrue(
                Patterns.compile("^\\u{ab}$", LOCATION).matcher("\u00ab").find(), "lowercase digits of a code point");
    }

    @Test
    void readsTheEscapesThatOnlyAClassAccepts() {
        assertTrue(Patterns.compile("[\\-]", LOCATION).matcher("-").find(), "an escaped hyphen");
        assertFalse(Patterns.compile("[\\-]", LOCATION).matcher("a").find(), "and nothing else");
        assertTrue(Patterns.compile("[a&b]", LOCATION).matcher("&").find(), "a lone `&` is an ordinary character");
        assertTrue(Patterns.compile("[\\t-a]", LOCATION).matcher("a").find(), "an escape bounds a range");
        assertFalse(Patterns.compile("[\\t-a]", LOCATION).matcher("b").find(), "and the range stops at it");
        assertTrue(Patterns.compile("\\\\", LOCATION).matcher("\\").find(), "an escaped backslash");
    }

    @Test
    void translatesTheStrictEndOfText() {
        assertFalse(Patterns.compile("^abc$", LOCATION).matcher("abc\n").find(), "a trailing line break");
        assertTrue(Patterns.compile("^abc$", LOCATION).matcher("abc").find(), "the text itself");
    }

    @Test
    void keepsTheEscapedDollarAndTheDotAsLiterals() {
        assertTrue(Patterns.compile("\\$", LOCATION).matcher("$").find(), "an escaped dollar");
        assertTrue(Patterns.compile("[$]", LOCATION).matcher("$").find(), "a dollar in a class");
        assertTrue(Patterns.compile("[.]", LOCATION).matcher(".").find(), "a dot in a class");
        assertFalse(Patterns.compile("[.]", LOCATION).matcher("a").find(), "a dot in a class stays a dot");
    }

    @Test
    void translatesTheDotToTheEcma262LineTerminators() {
        assertTrue(
                Patterns.compile("^.$", LOCATION).matcher("\u0085").find(),
                "U+0085 is a line terminator in Java but not in ECMA-262");
        assertFalse(Patterns.compile("^.$", LOCATION).matcher("\n").find(), "a line feed");
        assertFalse(Patterns.compile("^.$", LOCATION).matcher("\u2028").find(), "a line separator");
    }

    @Test
    void translatesTheWhiteSpaceSet() {
        assertTrue(Patterns.compile("\\s", LOCATION).matcher("\u00a0").find(), "a non-breaking space");
        assertTrue(Patterns.compile("\\s", LOCATION).matcher("\ufeff").find(), "a zero-width no-break space");
        assertTrue(Patterns.compile("\\s", LOCATION).matcher("\u2003").find(), "an em space");
        assertFalse(Patterns.compile("\\s", LOCATION).matcher("\u2013").find(), "an en dash");
        assertTrue(Patterns.compile("[^\\S]", LOCATION).matcher(" ").find(), "the double negation of a class");
        assertTrue(Patterns.compile("[\\S\\d]", LOCATION).matcher("a").find(), "a complement and a digit");
        assertTrue(Patterns.compile("[\\S\\d]", LOCATION).matcher("1").find(), "a digit");
        assertFalse(Patterns.compile("[\\S\\d]", LOCATION).matcher(" ").find(), "a space in neither");
    }

    @Test
    void translatesTheCodePointEscape() {
        assertTrue(
                Patterns.compile("^\\u{1F600}$", LOCATION)
                        .matcher("\ud83d\ude00")
                        .find(),
                "an emoji");
        assertTrue(
                Patterns.compile("^\\u{00000061}$", LOCATION).matcher("a").find(),
                "leading zeros are allowed: the value is what counts, not the number of digits");
        assertTrue(
                Patterns.compile("^\\u{10FFFF}$", LOCATION)
                        .matcher(new String(Character.toChars(0x10FFFF)))
                        .find(),
                "the last code point");
        assertThrows(
                InvalidSchemaException.class,
                () -> Patterns.compile("^\\u{110000}$", LOCATION),
                "one past the last code point, whatever the number of digits");
        assertThrows(
                InvalidSchemaException.class,
                () -> Patterns.compile("^\\u{00000000000000000000000000000000000000110000}$", LOCATION),
                "and the digits are read as a number, without overflowing");
        assertThrows(
                InvalidSchemaException.class,
                () -> Patterns.compile("^\\u{FFFFFFFFFFFFFFFFFFFFFFFF}$", LOCATION),
                "a long run of digits is refused on its value, not by an overflow");
    }

    @Test
    void translatesTheWordBoundariesOfEcma262() {
        assertTrue(
                Patterns.compile("\\bcafe\\b", LOCATION).matcher("cafe\u0301").find(),
                "ECMA-262 does not count a combining mark as a word character");
        assertFalse(
                Patterns.compile("e\\B", LOCATION).matcher("e\u0301").find(),
                "so `e` followed by a combining mark is a boundary");
    }

    @Test
    @SuppressWarnings("unchecked")
    void agreesWithTheCorpusOfEachDialect() {
        final List<String> failures = new ArrayList<>();
        for (String dialect : List.of("draft7", "draft2020-12")) {
            final List<Map<String, Object>> groups = (List<Map<String, Object>>)
                    (List<?>) JsonFixtures.readList("test-suite/" + dialect + "/optional/ecmascript-regex.json");
            int withPattern = 0;
            for (Map<String, Object> group : groups) {
                if (((Map<?, ?>) group.get("schema")).get("pattern") != null) {
                    withPattern++;
                }
                check(dialect, group, failures);
            }
            assertEquals(15, withPattern, dialect + ": 15 groups carry a pattern");
            assertEquals(20, groups.size(), dialect + ": the corpus has 20 groups, 5 of them with patternProperties");
            assertEquals(
                    4,
                    EXPECTED_REFUSALS.size(),
                    dialect + ": 4 groups are refused by the whitelist, so 11 are checked");
        }
        assertEquals(List.of(), failures, "the verdicts of the corpus of ECMA-262 patterns");
    }

    @SuppressWarnings("unchecked")
    private static void check(String dialect, Map<String, Object> group, List<String> failures) {
        final Map<String, Object> schema = (Map<String, Object>) group.get("schema");
        final String pattern = (String) schema.get("pattern");
        if (pattern == null) return; // the patternProperties groups are out of scope
        final String description = dialect + ": " + group.get("description");
        if (EXPECTED_REFUSALS.contains(pattern)) {
            try {
                Patterns.compile(pattern, LOCATION);
                failures.add(description + " -> " + pattern + " should have been refused");
            } catch (InvalidSchemaException expected) {
                // The whitelist of R8 refuses these constructs on purpose, see the list below.
            }
            return;
        }
        final Pattern compiled;
        try {
            compiled = Patterns.compile(pattern, LOCATION);
        } catch (InvalidSchemaException e) {
            failures.add(description + " -> refused: " + e.getMessage());
            return;
        }
        for (Map<String, Object> test : (List<Map<String, Object>>) group.get("tests")) {
            final String data = (String) test.get("data");
            final boolean valid = (Boolean) test.get("valid");
            if (compiled.matcher(data).find() != valid) {
                failures.add(description + " -> " + pattern + " on \"" + data + "\": expected " + valid);
            }
        }
    }

    /**
     * The four groups of the corpus whose pattern the whitelist of R8 refuses on purpose: a control escape
     * and a Unicode property, which have no equivalent in the common subset of ECMA-262 and Java.
     */
    private static final List<String> EXPECTED_REFUSALS =
            List.of("^\\cC$", "^\\cc$", "\\p{Letter}cole", "^\\p{digit}+$");
}
