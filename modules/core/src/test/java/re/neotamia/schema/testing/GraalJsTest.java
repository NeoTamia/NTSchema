package re.neotamia.schema.testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.graalvm.polyglot.PolyglotException;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.internal.regex.EcmaParser;

/**
 * The ECMA-262 engine of the tests: one polyglot context in ECMAScript 2025, which decides the pattern verdicts (research.md R21).
 *
 * <p>
 * The engine is the oracle of the <em>syntax</em> and of the <em>matching semantics</em> only: the property values change with the Unicode version, so the
 * membership of a property table is checked against the Unicode Character Database instead. The cases below are the ones that make the context worth its
 * startup: the search is in Unicode mode, which the pattern of a JSON Schema is (research.md R17), and the edition is 2025, which owns the modifiers and the
 * duplicate group names.
 *
 * <p>
 * Two tests below are <em>canaries</em> of the two bugs of GraalJS 25.0.1 in its duplicate name check, which the engine of a later version may fix (research.md
 * R24 lists them): they say that the engine misreads a pattern that V8 and the parser of this project agree on, so a version of the engine that reads both
 * patterns correctly fails them, and the fix is then to delete the two tests and the branches of {@link GraalJs} that report the bugs.
 */
class GraalJsTest {

    @Test
    void compilesInUnicodeModeWithTheEditionOf2025() {
        assertTrue(GraalJs.isValid("(?i:a)"), "a modifier is ECMA-262 2025");
        assertTrue(GraalJs.isValid("(?<y>a)|(?<y>b)"), "a group name twice, in two alternatives, is ECMA-262 2025");
    }

    @Test
    void refusesWhatUnicodeModeRefuses() {
        assertFalse(GraalJs.isValid("\\a"), "an identity escape of a letter has no meaning in Unicode mode");
        assertFalse(GraalJs.isValid("(?<y>a)(?<y>b)"), "a group name twice on one path is a syntax error");
    }

    @Test
    void reportsTheAssertionOfTheEngineRatherThanHidingIt() {
        final String pattern = "x(?<a>\\k<a>|(?<a>)+)*|x";

        final AssertionError failure = assertThrows(AssertionError.class, () -> GraalJs.isValid(pattern), "the engine asserts on this pattern");

        final PolyglotException engine = assertInstanceOf(PolyglotException.class, failure.getCause(), "the failure of the engine is kept as the cause");
        boolean named = false;
        for (PolyglotException.StackFrame frame : engine.getPolyglotStackTrace()) {
            named |= frame.getRootName().endsWith("canBothParticipate");
        }
        assertTrue(named, "the cause is the assertion of the duplicate name check: " + engine.getPolyglotStackTrace().iterator().next());
        assertTrue(failure.getMessage().contains(pattern), "the message names the pattern: " + failure.getMessage());
        assertTrue(failure.getMessage().contains("AssertionError"), "and what the engine said: " + failure.getMessage());
    }

    @Test
    void refusesAValidPatternOfTheDuplicateNameRule() {
        final String shortest = "x|x(?<a>)?|(?<a>)";

        assertTrue(EcmaParser.isValid(shortest), "the rule of the edition accepts the name in two alternatives of the disjunction");
        assertFalse(GraalJs.isValid(shortest), "the engine refuses it with a plain SyntaxError, which is its second bug");
        assertTrue(GraalJs.isValid("x|(?<a>)?|(?<a>)"), "the shorter forms are read");
        assertTrue(GraalJs.isValid("(?<a>)?|(?<a>)"), "and the shortest of all");
    }

    @Test
    void matchesInUnicodeMode() {
        assertEquals(Optional.of("é"), GraalJs.find("\\p{L}", "9é!"), "the property escapes need the `u` flag");
        assertEquals(Optional.of("😀"), GraalJs.find("^.$", "😀"), "a code point is the unit of `.` in Unicode mode");
        assertEquals(Optional.empty(), GraalJs.find("^.$", "😀😀"), "and so of its anchoring");
    }
}
