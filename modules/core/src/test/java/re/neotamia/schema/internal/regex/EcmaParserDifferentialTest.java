package re.neotamia.schema.internal.regex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.testing.GraalJs;

/**
 * Compares the parser with the engine of the tests on generated patterns that repeat group names, which is the shape where one value can reach two groups.
 *
 * <p>
 * The corpus of {@code patterns/syntax.json} is the exhaustive part of the comparison; this test draws a fixed sample of it, so that the claim "the parser
 * reads a pattern as the engine does" is reproducible on the shapes that a hand-written corpus reaches badly, and so that a divergence appears here rather than
 * in a validation.
 *
 * <p>
 * A disagreement fails the test, except on the patterns of {@link #ENGINE_BUGS}: GraalJS 25.0.1 misreads a few patterns of the duplicate name rule in both
 * directions (research.md R24, tasks.md R-n), and each one is written here with the verdict of V8, which is the rule. The sample is seeded, so a disagreement
 * is the same on every machine, and the allowlist cannot hide a pattern that the sample does not hold today.
 */
class EcmaParserDifferentialTest {

    /**
     * The number of patterns the sample holds: enough to reach the nestings of the rule, few enough to keep the test at about a second.
     */
    private static final int PATTERNS = 2_000;

    /**
     * The seed of the sample, so that a failure names the same patterns on every machine.
     */
    private static final long SEED = 20261228L;

    /**
     * The patterns where GraalJS 25.0.1 is confirmed wrong, and the verdict of V8 for each one, which the parser follows.
     *
     * <p>
     * The verdicts were taken with {@code node -e 'new RegExp(pattern, "u")'} on Node 26 (V8 14) on 2026-12-28. The first pattern is valid and the engine
     * refuses it with a plain {@code SyntaxError}; on the second the engine raises its {@code AssertionError} in {@code JSRegexParser.canBothParticipate},
     * while V8 and this parser refuse the pattern as a group name used twice. No other pattern of the sample disagrees with the engine, and
     * {@link #allowsOnlyThePatternsWhereTheEngineIsWrong} keeps these two from going stale.
     */
    private static final Map<String, Boolean> ENGINE_BUGS = Map.of("x|x(?<a>)?|(?<a>)", true, "x(?<a>\\k<a>|(?<a>)+)*|x", false);

    private static final String[] OPENERS = {"(?<a>", "(?<b>", "(?<c>", "(?<a>", "(?:", "(", "(?=", "(?<!", "(?:", "("};

    private static final String[] ATOMS = {"x", "y", "\\k<a>", "\\k<b>", "x"};

    private static final String[] QUANTIFIERS = {"", "", "", "", "", "*", "+", "?", "{2}"};

    @Test
    void readsTheNamesOfGeneratedPatternsAsTheEngineDoes() {
        final Random random = new Random(SEED);
        int checked = 0;
        int refusals = 0;
        for (String pattern : sample(random)) {
            if (ENGINE_BUGS.containsKey(pattern)) continue;
            final boolean parser = EcmaParser.isValid(pattern);
            final boolean engine = engineVerdict(pattern);
            checked++;
            if (!parser) refusals++;
            if (parser != engine) {
                fail("the parser reads " + readable(pattern) + " as " + word(parser) + " and the engine as " + word(engine) + ". Either the parser is wrong, or"
                        + " the engine is and the pattern belongs to ENGINE_BUGS with the verdict of V8");
            }
        }
        assertTrue(checked > 1_800, "most of the sample is compared, " + checked + " patterns");
        assertTrue(refusals > 100, "and a good part of it is refused, " + refusals + " patterns");
    }

    /**
     * Keeps {@link #ENGINE_BUGS} honest: the parser reads each pattern as V8 does, and the engine disagrees with V8 on it, either by a verdict of its own or by
     * the assertion of its duplicate name check. A fixed engine makes this test fail, which is the signal to empty the allowlist.
     */
    @Test
    void allowsOnlyThePatternsWhereTheEngineIsWrong() {
        for (Map.Entry<String, Boolean> entry : ENGINE_BUGS.entrySet()) {
            final String pattern = entry.getKey();
            final boolean v8 = entry.getValue();
            assertEquals(v8, EcmaParser.isValid(pattern), "the parser reads " + readable(pattern) + " as V8 reads it");
            final boolean engine;
            try {
                engine = GraalJs.isValid(pattern);
            } catch (AssertionError assertion) {
                assertTrue(assertion.getMessage().contains("canBothParticipate"), "the assertion comes from the duplicate name check of the engine");
                continue;
            }
            assertEquals(!v8, engine, "the engine is wrong on " + readable(pattern) + ", which is why the allowlist holds it");
        }
    }

    private static Set<String> sample(Random random) {
        final Set<String> patterns = new LinkedHashSet<>();
        while (patterns.size() < PATTERNS) {
            final StringBuilder pattern = new StringBuilder();
            body(random, pattern, 0);
            if (pattern.length() <= 120) patterns.add(pattern.toString());
        }
        return patterns;
    }

    private static void body(Random random, StringBuilder pattern, int depth) {
        final int alternatives = 1 + random.nextInt(3);
        for (int alternative = 0; alternative < alternatives; alternative++) {
            if (alternative > 0) pattern.append('|');
            final int terms = random.nextInt(3);
            for (int term = 0; term < terms; term++) {
                if (depth < 5 && random.nextInt(2) == 0) {
                    pattern.append(pick(random, OPENERS));
                    body(random, pattern, depth + 1);
                    pattern.append(')');
                } else {
                    pattern.append(pick(random, ATOMS));
                }
                pattern.append(pick(random, QUANTIFIERS));
            }
        }
    }

    private static String pick(Random random, String[] values) {
        return values[random.nextInt(values.length)];
    }

    /**
     * The verdict of the engine on a pattern, which fails the comparison when the engine raises its assertion instead: that is its bug, and the pattern belongs
     * to {@link #ENGINE_BUGS} once V8 has confirmed the verdict.
     *
     * @param pattern the pattern
     * @return {@code true} when the engine reads the pattern
     */
    private static boolean engineVerdict(String pattern) {
        try {
            return GraalJs.isValid(pattern);
        } catch (AssertionError assertion) {
            throw new AssertionError("the engine asserts on " + readable(pattern)
                    + ", which is its bug: add the pattern to ENGINE_BUGS with the verdict of V8. " + assertion.getMessage(), assertion);
        }
    }

    private static String word(boolean valid) {
        return valid ? "valid" : "refused";
    }

    private static String readable(String pattern) {
        return '"' + pattern.replace("\\", "\\\\") + '"';
    }
}
