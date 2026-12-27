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
    void agreesWithTheEngineOnTheCharactersOfTheEdition() {
        for (int codePoint : new int[]{0x10D50, 0x1E5D0, 0x16D40, 0x11BC0, 0x0041, 0x00E9, 0x2118, 0x2E2F}) {
            assertEquals(GraalJs.isValid("(?<" + escape(codePoint) + ">x)"), EcmaIdentifier.isStart(codePoint),
                    "the engine and the table agree on the character U+" + Integer.toHexString(codePoint).toUpperCase() + " of a name");
        }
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
