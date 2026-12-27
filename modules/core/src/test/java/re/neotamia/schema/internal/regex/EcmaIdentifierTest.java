package re.neotamia.schema.internal.regex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.testing.GraalJs;

/**
 * Checks the two range tables of {@link EcmaIdentifier} against the Unicode Character Database 16.0.0 they are built from, and against the engine of the tests.
 *
 * <p>
 * The tables are read off {@code DerivedCoreProperties.txt} of the database, which is committed next to this test with the licence header it is published with,
 * so that a table that drifts from the database fails here instead of a validation at run time. The version is 16.0.0, the one of the reference engine
 * (research.md R24), and not the one of {@code java.lang.Character}, which follows the JDK.
 */
class EcmaIdentifierTest {

    @Test
    void startTableIsTheStartPropertyOfTheDatabase() {
        assertEquals(rangesOf("ID_Start"), toList(EcmaIdentifier.START), "the ranges of `ID_Start` are the ones of the database");
    }

    @Test
    void continueTableIsTheContinuePropertyOfTheDatabase() {
        assertEquals(rangesOf("ID_Continue"), toList(EcmaIdentifier.CONTINUE), "the ranges of `ID_Continue` are the ones of the database");
    }

    @Test
    void addsTheTwoCharactersThatANameHoldsAndTheDatabaseDoesNot() {
        assertTrue(EcmaIdentifier.isStart('$'), "a name starts with `$`");
        assertTrue(EcmaIdentifier.isStart('_'), "a name starts with `_`");
        assertTrue(EcmaIdentifier.isPart('$'), "a name continues with `$`");
        assertTrue(EcmaIdentifier.isPart('_'), "a name continues with `_`");
    }

    @Test
    void holdsTheJoinersInTheRestOfAName() {
        assertTrue(EcmaIdentifier.isPart(0x200C), "the zero width non joiner continues a name");
        assertTrue(EcmaIdentifier.isPart(0x200D), "the zero width joiner continues a name");
    }

    @Test
    void refusesWhatANameCannotHold() {
        assertFalse(EcmaIdentifier.isStart(0x2E2F), "the vertical tilde is a Pattern_Syntax character, so no name holds it");
        assertFalse(EcmaIdentifier.isStart('1'), "a name does not start with a digit");
        assertFalse(EcmaIdentifier.isPart(0x0001), "a name does not hold an ignorable control character");
        assertFalse(EcmaIdentifier.isStart(0x10D40), "U+10D40 is a digit of Garay, so no name starts with it");
    }

    @Test
    void agreesWithTheEngineOnTheBoundsOfEveryRange() {
        int checked = 0;
        for (int[] table : new int[][]{EcmaIdentifier.START, EcmaIdentifier.CONTINUE}) {
            for (int value : table) {
                for (int delta = -1; delta <= 1; delta++) {
                    final int codePoint = value + delta;
                    if (codePoint < 0 || codePoint > 0x10FFFF) continue;
                    assertSameVerdict(codePoint);
                    checked++;
                }
            }
        }
        assertTrue(checked > 8_000, "both tables are checked on the bounds of every range, " + checked + " code points");
    }

    @Test
    void agreesWithTheEngineOnTheFirstPlanesAndASample() {
        for (int codePoint = 0; codePoint < 0x3000; codePoint++) {
            assertSameVerdict(codePoint);
        }
        final Random random = new Random(20261228L);
        for (int draw = 0; draw < 4_096; draw++) {
            assertSameVerdict(random.nextInt(0x110000));
        }
    }

    /**
     * Checks one code point as the start of a name, as the rest of a name, and as the literal character of a name, against the engine of the tests.
     *
     * @param codePoint the code point to check
     */
    private static void assertSameVerdict(int codePoint) {
        if (codePoint >= 0xD800 && codePoint <= 0xDFFF) return;
        final String escaped = escape(codePoint);
        final String literal = new String(Character.toChars(codePoint));
        final String name = "U+" + Integer.toHexString(codePoint).toUpperCase();
        assertEquals(GraalJs.isValid("(?<" + escaped + ">x)"), EcmaIdentifier.isStart(codePoint),
                "the engine and the table agree that " + name + " starts a name");
        assertEquals(GraalJs.isValid("(?<a" + escaped + ">x)"), EcmaIdentifier.isPart(codePoint),
                "the engine and the table agree that " + name + " continues a name");
        final String literalForm = "(?<a" + literal + ">x)";
        assertEquals(GraalJs.isValid(literalForm), EcmaParser.isValid(literalForm),
                "the parser and the engine agree on the literal " + name + ", which a structural character turns into another pattern");
    }

    private static String escape(int codePoint) {
        return String.format("\\u{%X}", codePoint);
    }

    private static List<Integer> toList(int[] table) {
        final List<Integer> values = new ArrayList<>(table.length);
        for (int value : table) {
            values.add(value);
        }
        return values;
    }

    /**
     * Reads the ranges of a property of the database.
     *
     * @param property the name of the property
     * @return every range, as its first and its last code point
     */
    private static List<Integer> rangesOf(String property) {
        final List<Integer> ranges = new ArrayList<>();
        try (InputStream stream = EcmaIdentifierTest.class.getClassLoader().getResourceAsStream("ucd/DerivedCoreProperties.txt")) {
            if (stream == null) throw new IllegalStateException("the database file ucd/DerivedCoreProperties.txt is missing");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                    final int comment = line.indexOf('#');
                    final String row = (comment < 0 ? line : line.substring(0, comment)).strip();
                    if (row.isEmpty()) continue;
                    final String[] fields = row.split(";");
                    if (fields.length < 2 || !fields[1].strip().equals(property)) continue;
                    final String range = fields[0].strip();
                    final int dots = range.indexOf("..");
                    final int first = Integer.parseInt(dots < 0 ? range : range.substring(0, dots), 16);
                    final int last = dots < 0 ? first : Integer.parseInt(range.substring(dots + 2), 16);
                    ranges.add(first);
                    ranges.add(last);
                }
            }
        } catch (IOException cause) {
            throw new UncheckedIOException(cause);
        }
        return ranges;
    }
}
