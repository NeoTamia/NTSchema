package re.neotamia.schema.internal.regex;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.LinkedHashSet;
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
 * The two bugs of GraalJS 25.0.1 in its duplicate name check (research.md R24) are skipped, and only those: the engine asserts on some patterns, which
 * {@link GraalJs} reports as an {@link AssertionError}, and it refuses some valid ones with a plain {@code SyntaxError}. A disagreement where the engine is the
 * stricter of the two is therefore tolerated on a repeated name only; the other direction fails the test.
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

    private static final String[] OPENERS = {"(?<a>", "(?<b>", "(?<c>", "(?<a>", "(?:", "(", "(?=", "(?<!", "(?:", "("};

    private static final String[] ATOMS = {"x", "y", "\\k<a>", "\\k<b>", "x"};

    private static final String[] QUANTIFIERS = {"", "", "", "", "", "*", "+", "?", "{2}"};

    @Test
    void readsTheNamesOfGeneratedPatternsAsTheEngineDoes() {
        final Random random = new Random(SEED);
        int checked = 0;
        int refusals = 0;
        int bugs = 0;
        for (String pattern : sample(random)) {
            final boolean parser = EcmaParser.isValid(pattern);
            final boolean engine;
            try {
                engine = GraalJs.isValid(pattern);
            } catch (AssertionError assertion) {
                bugs++;
                continue;
            }
            checked++;
            if (!parser) refusals++;
            if (parser == engine) continue;
            if (!engine) {
                assertTrue(names(pattern) > 1, "the engine refuses a pattern that holds one group name: " + pattern);
                bugs++;
                continue;
            }
            fail("the parser refuses what the engine reads: " + pattern);
        }
        assertTrue(checked > 1_800, "most of the sample is compared, " + checked + " patterns");
        assertTrue(refusals > 100, "and a good part of it is refused, " + refusals + " patterns");
        assertTrue(bugs < 200, "the bugs of the engine stay rare, " + bugs + " patterns");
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
     * Counts the group names of a pattern.
     *
     * @param pattern the pattern
     * @return the number of {@code (?<} it holds
     */
    private static int names(String pattern) {
        int names = 0;
        for (int index = pattern.indexOf("(?<"); index >= 0; index = pattern.indexOf("(?<", index + 3)) {
            names++;
        }
        return names;
    }
}
