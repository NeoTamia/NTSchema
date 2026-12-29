package re.neotamia.schema.internal.regex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.testing.GraalJs;
import re.neotamia.schema.testing.JsonFixtures;

/**
 * The ECMA-262 2025 parser in Unicode mode: the corpus of {@code patterns/syntax.json}, the tree it builds, and the depth it accepts (research.md R17).
 *
 * <p>
 * Every row of the corpus states one outcome: the pattern is a syntax error, with the construct and the index in code points that the refusal names, or it is
 * valid. The same corpus is read by the engine of the tests, which decides the syntax of ECMA-262: the parser accepts a pattern exactly when the engine does,
 * so a construct that one of them reads differently is a failure of this test and never a silent divergence of the two.
 */
class EcmaParserTest {

    /**
     * The number of nested groups a pattern may hold without overflowing the stack of the parser.
     */
    private static final int DEEP = 100_000;

    /**
     * The number of named groups, and of references to them, that a pattern may hold without a quadratic cost.
     */
    private static final int NAMED = 100_000;

    /**
     * The time a pattern of {@link #NAMED} named groups may take, which is the budget of a pass that costs a step per group.
     */
    private static final Duration NAMED_BUDGET = Duration.ofMillis(1_500);

    /**
     * The depth of the groups that one name, and one alternative per level, once made the parser exponential: the pattern holds about a hundred code points,
     * which a client string reaches without meaning to.
     */
    private static final int BAR_DEPTH = 30;

    /**
     * The time such a pattern may take. The parser read one of them in 26 seconds before the clock of the names, so a few dozen milliseconds is the budget of a
     * pass that costs a step per group, plus a binary search per repeated name.
     */
    private static final Duration BAR_BUDGET = Duration.ofMillis(150);

    @Test
    void namesTheConstructAndItsIndexOfEveryRefusal() {
        for (Map<?, ?> row : corpus()) {
            final String pattern = (String) row.get("pattern");
            final String name = "the row " + readable(pattern);
            if (Boolean.TRUE.equals(row.get("valid"))) {
                final EcmaNode tree = EcmaParser.parse(pattern);
                assertNotNull(tree, name + " is valid");
                continue;
            }
            final EcmaSyntaxException failure = assertThrows(EcmaSyntaxException.class, () -> EcmaParser.parse(pattern), name + " is a syntax error");
            assertEquals(row.get("construct"), failure.construct(), name + ": the construct of the refusal");
            assertEquals(((Number) row.get("index")).intValue(), failure.index(), name + ": the index of the refusal, in code points");
        }
    }

    @Test
    void acceptsExactlyWhatTheEcma262EngineAccepts() {
        for (Map<?, ?> row : corpus()) {
            final String pattern = (String) row.get("pattern");
            final boolean expected = Boolean.TRUE.equals(row.get("valid"));
            assertEquals(expected, GraalJs.isValid(pattern), "the engine of ECMA-262 reads " + readable(pattern) + " as the corpus states");
            assertEquals(expected, EcmaParser.isValid(pattern), "the parser reads " + readable(pattern) + " as the corpus states");
        }
    }

    @Test
    void readsTheTextOnlyOncePerPattern() {
        assertTrue(EcmaParser.isValid("(?<year>\\d{4})-\\k<year>"));
        assertFalse(EcmaParser.isValid("(?<year>\\d{4})-\\k<month>"));
        assertTrue(EcmaParser.isValid(""));
    }

    @Test
    void buildsTheTreeOfANamedGroupAndItsBackreference() {
        final EcmaNode tree = EcmaParser.parse("(?<year>\\d{4})-\\k<year>");
        final EcmaNode.Disjunction root = assertInstanceOf(EcmaNode.Disjunction.class, tree);

        assertEquals(1, root.alternatives().size(), "the root holds one alternative");
        final List<EcmaNode> terms = root.alternatives().getFirst().terms();
        assertEquals(3, terms.size(), "a group, a literal and a backreference");

        final EcmaNode.Term group = assertInstanceOf(EcmaNode.Term.class, terms.getFirst());
        assertEquals(0, group.index(), "the group starts at 0");
        final EcmaNode.Group named = assertInstanceOf(EcmaNode.Group.class, group.atom());
        assertEquals("year", named.name(), "the name of the group");
        assertEquals(1, named.number(), "the first group captures");
        assertNull(group.quantifier(), "the group itself is not quantified");

        final EcmaNode.Term digit = assertInstanceOf(EcmaNode.Term.class, named.body().alternatives().getFirst().terms().getFirst());
        assertEquals(8, digit.index(), "the escape of the body");
        assertInstanceOf(EcmaNode.PredefinedClass.class, digit.atom());
        final EcmaNode.Quantifier quantifier = assertInstanceOf(EcmaNode.Quantifier.class, digit.quantifier());
        assertEquals(10, quantifier.index(), "the quantifier of the escape");
        assertEquals(4, quantifier.minimum());
        assertEquals(4, quantifier.maximum());
        assertFalse(quantifier.lazy());

        final EcmaNode.Term dash = assertInstanceOf(EcmaNode.Term.class, terms.get(1));
        assertEquals('-', assertInstanceOf(EcmaNode.Literal.class, dash.atom()).codePoint());

        final EcmaNode.Term reference = assertInstanceOf(EcmaNode.Term.class, terms.get(2));
        assertEquals(15, reference.index(), "the backreference starts at 15");
        final EcmaNode.Backreference backreference = assertInstanceOf(EcmaNode.Backreference.class, reference.atom());
        assertEquals("year", backreference.name(), "a reference by name resolves after the whole pattern is read");
    }

    @Test
    void appliesTheModifiersOfTheEnclosingGroups() {
        final EcmaNode tree = EcmaParser.parse("(?is:(?-i:a))");
        final EcmaNode.Term outerTerm = assertInstanceOf(EcmaNode.Term.class,
                assertInstanceOf(EcmaNode.Disjunction.class, tree).alternatives().getFirst().terms().getFirst());
        final EcmaNode.Group outer = assertInstanceOf(EcmaNode.Group.class, outerTerm.atom());
        assertEquals(new EcmaNode.Modifiers(true, false, true), outer.modifiers(), "`(?is:` turns the case and the dot on");

        final EcmaNode.Term innerTerm = assertInstanceOf(EcmaNode.Term.class, outer.body().alternatives().getFirst().terms().getFirst());
        final EcmaNode.Group inner = assertInstanceOf(EcmaNode.Group.class, innerTerm.atom());
        assertEquals(new EcmaNode.Modifiers(false, false, true), inner.modifiers(), "`(?-i:` turns the case off and keeps the dot");

        final EcmaNode.Term literal = assertInstanceOf(EcmaNode.Term.class, inner.body().alternatives().getFirst().terms().getFirst());
        assertInstanceOf(EcmaNode.Literal.class, literal.atom());

        final EcmaNode.Term plainTerm = assertInstanceOf(EcmaNode.Term.class,
                assertInstanceOf(EcmaNode.Disjunction.class, EcmaParser.parse("(?i:(?:a))")).alternatives().getFirst().terms().getFirst());
        final EcmaNode.Group modified = assertInstanceOf(EcmaNode.Group.class, plainTerm.atom());
        final EcmaNode.Group plain = assertInstanceOf(EcmaNode.Group.class,
                assertInstanceOf(EcmaNode.Term.class, modified.body().alternatives().getFirst().terms().getFirst()).atom());
        assertEquals(modified.modifiers(), plain.modifiers(), "a group without a modifier inherits them, it does not enable them");
        assertEquals(new EcmaNode.Modifiers(true, false, false), plain.modifiers());
    }

    @Test
    void readsThePositionsInCodePoints() {
        final EcmaNode tree = EcmaParser.parse("\uD83D\uDE00(?<a>x)");
        final EcmaNode.Disjunction root = assertInstanceOf(EcmaNode.Disjunction.class, tree);

        final EcmaNode.Term first = assertInstanceOf(EcmaNode.Term.class, root.alternatives().getFirst().terms().getFirst());
        assertEquals(0x1F600, assertInstanceOf(EcmaNode.Literal.class, first.atom()).codePoint(), "a surrogate pair is one code point");
        final EcmaNode.Term group = assertInstanceOf(EcmaNode.Term.class, root.alternatives().getFirst().terms().get(1));
        assertEquals(1, group.index(), "the group starts after one code point, not after two UTF-16 units");
    }

    @Test
    @Tag("performance")
    void readsAHundredThousandNestedNamedGroupsInOnePass() {
        final StringBuilder pattern = new StringBuilder();
        for (int index = 0; index < NAMED; index++) pattern.append("(?<n").append(index).append('>');
        pattern.append('a');
        pattern.append(")".repeat(NAMED));

        final EcmaNode tree = assertParsesWithin(pattern.toString(), NAMED_BUDGET);
        EcmaNode node = tree;
        int found = 0;
        while (node instanceof EcmaNode.Disjunction disjunction) {
            final EcmaNode atom = assertInstanceOf(EcmaNode.Term.class, disjunction.alternatives().getFirst().terms().getFirst()).atom();
            if (!(atom instanceof EcmaNode.Group group)) break;
            found++;
            node = group.body();
        }
        assertEquals(NAMED, found, "every named group of the nest is read");
    }

    @Test
    @Tag("performance")
    void readsAHundredThousandFlatNamedGroupsInOnePass() {
        final StringBuilder pattern = new StringBuilder();
        for (int index = 0; index < NAMED; index++) pattern.append("(?<n").append(index).append(">)");

        final EcmaNode tree = assertParsesWithin(pattern.toString(), NAMED_BUDGET);

        assertEquals(NAMED, assertInstanceOf(EcmaNode.Disjunction.class, tree).alternatives().getFirst().terms().size(),
                "every named group of the alternative is read");
    }

    @Test
    @Tag("performance")
    void readsAHundredThousandNamedReferencesInOnePass() {
        final StringBuilder pattern = new StringBuilder("(?<n0>)");
        for (int index = 1; index < NAMED; index++) pattern.append("(?<n").append(index).append(">)");
        for (int index = 0; index < NAMED; index++) pattern.append("\\k<n").append(index).append('>');

        final EcmaNode tree = assertParsesWithin(pattern.toString(), NAMED_BUDGET);

        assertEquals(2 * NAMED, assertInstanceOf(EcmaNode.Disjunction.class, tree).alternatives().getFirst().terms().size(), "every group and every reference");
    }

    @Test
    @Tag("performance")
    void readsOneNameUnderAnUnnamedGroupAndOneBarPerLevelInLinearTime() {
        assertParsesWithin(oneNameLevels("(?:", BAR_DEPTH), BAR_BUDGET);
        assertParsesWithin(oneNameLevels("(?:", NAMED), NAMED_BUDGET);
    }

    @Test
    @Tag("performance")
    void readsOneNameUnderACapturingGroupAndOneBarPerLevelInLinearTime() {
        assertParsesWithin(oneNameLevels("(", BAR_DEPTH), BAR_BUDGET);
        assertParsesWithin(oneNameLevels("(", NAMED), NAMED_BUDGET);
    }

    @Test
    @Tag("performance")
    void readsOneNamePerLevelAndOneBarPerLevelInLinearTime() {
        assertParsesWithin(oneNameAbove(EcmaParserTest::namedLevels, BAR_DEPTH, "|)"), BAR_BUDGET);
        assertParsesWithin(oneNameAbove(EcmaParserTest::namedLevels, NAMED, "|)"), NAMED_BUDGET);
    }

    @Test
    @Tag("performance")
    void readsThreeBarsPerLevelInLinearTime() {
        assertParsesWithin(oneNameLevels("(?:", BAR_DEPTH, "|||)"), BAR_BUDGET);
        assertParsesWithin(oneNameLevels("(?:", NAMED, "|||)"), NAMED_BUDGET);
    }

    /**
     * Builds the pattern that one name, and one alternative per level, once made exponential: the name sits at the bottom of a nest of groups, and every level
     * writes an alternative and closes right after it.
     *
     * @param opening the text of one level that opens a group
     * @param depth the number of levels
     * @return the pattern
     */
    private static String oneNameLevels(String opening, int depth) {
        return oneNameLevels(opening, depth, "|)");
    }

    private static String oneNameLevels(String opening, int depth, String closing) {
        return oneNameAbove(levels -> opening.repeat(levels), depth, closing);
    }

    /**
     * Puts one name at the bottom of the groups that {@code opening} builds for the depth.
     *
     * @param opening the groups of the nest, for the depth
     * @param depth the number of levels
     * @param closing the text of one level that closes its group
     * @return the pattern
     */
    private static String oneNameAbove(IntFunction<String> opening, int depth, String closing) {
        return opening.apply(depth) + "(?<a>x)" + closing.repeat(depth);
    }

    /**
     * Builds one named group per level, each holding the next.
     *
     * @param depth the number of levels
     * @return the pattern
     */
    private static String namedLevels(int depth) {
        final StringBuilder pattern = new StringBuilder();
        for (int index = 0; index < depth; index++) {
            pattern.append("(?<n").append(index).append('>');
        }
        return pattern.toString();
    }

    @Test
    void refusesARepeatedNameOfADeepNestAndOfTheFrameThatFollowsIt() {
        final String pattern = "(?:".repeat(1_000) + "(?<a>x)" + ")".repeat(1_000) + "(?<a>y)";
        final int secondName = pattern.indexOf("a>y");

        final EcmaSyntaxException failure = assertThrows(EcmaSyntaxException.class, () -> EcmaParser.parse(pattern), "one value reaches both groups");

        assertEquals("a", failure.construct(), "the refusal names the repeated name");
        assertEquals(secondName, failure.index(), "and the index of its second group, in code points");
    }

    /**
     * The frame that decides a repeated name is the one the first declaration was open in, not the innermost one: a nest of a thousand groups, entered after
     * the first name and given an alternative before the second, shares the root with the first declaration only, and the root has read no alternative.
     */
    @Test
    void refusesARepeatedNameBelowADeepNestThatReadAnAlternative() {
        final String pattern = "(?<a>x)" + "(?:".repeat(1_000) + "y|(?<a>z)" + ")".repeat(1_000);
        final int secondName = pattern.indexOf("a>z");

        final EcmaSyntaxException failure = assertThrows(EcmaSyntaxException.class, () -> EcmaParser.parse(pattern), "one value reaches both groups");

        assertEquals("a", failure.construct(), "the refusal names the repeated name");
        assertEquals(secondName, failure.index(), "and the index of its second group, in code points");
    }

    @Test
    void parsesADeepNestingWithoutRecursing() {
        final String pattern = "(".repeat(DEEP) + ")".repeat(DEEP);

        final EcmaNode tree = EcmaParser.parse(pattern);

        EcmaNode node = tree;
        int depth = 0;
        while (node instanceof EcmaNode.Disjunction disjunction) {
            final EcmaNode.Term only = assertInstanceOf(EcmaNode.Term.class, disjunction.alternatives().getFirst().terms().getFirst());
            final EcmaNode.Group group = assertInstanceOf(EcmaNode.Group.class, only.atom());
            if (group.body().alternatives().getFirst().terms().isEmpty()) break;
            depth++;
            node = group.body();
        }
        assertEquals(DEEP - 1, depth, "every group of the nest is read");
    }

    /**
     * Reads a pattern, and asserts that it took no longer than a budget: a duplicate name is decided in one pass over the pattern, never by comparing the
     * groups pairwise, so a pattern with a hundred thousand of them costs a hundred thousand steps, and the repetitions of a name add one binary search each.
     *
     * <p>
     * The read runs in its own thread, so that a regression fails the test instead of hanging the build.
     *
     * @param pattern the pattern to read
     * @param budget the time the read may take
     * @return the tree of the pattern
     */
    private static EcmaNode assertParsesWithin(String pattern, Duration budget) {
        final long start = System.nanoTime();
        final EcmaNode tree = assertTimeoutPreemptively(budget, () -> EcmaParser.parse(pattern), () -> "the parse of " + pattern.length() + " code points");
        final long elapsed = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsed < budget.toMillis(),
                "the parse of " + pattern.length() + " code points took " + elapsed + " ms, the budget is " + budget.toMillis() + " ms");
        return tree;
    }

    private static List<Map<?, ?>> corpus() {
        final List<Map<?, ?>> rows = new ArrayList<>();
        for (Object row : JsonFixtures.readList("patterns/syntax.json")) {
            rows.add((Map<?, ?>) row);
        }
        return rows;
    }

    private static String readable(String pattern) {
        final StringBuilder text = new StringBuilder("\"");
        pattern.codePoints().forEach(codePoint -> {
            if (codePoint == '\\') {
                text.append("\\\\");
            } else if (codePoint < 0x20 || codePoint > 0x7E) {
                text.append("\\u{").append(Integer.toHexString(codePoint)).append('}');
            } else {
                text.appendCodePoint(codePoint);
            }
        });
        return text.append('"').toString();
    }
}
