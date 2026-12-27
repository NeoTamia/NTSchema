package re.neotamia.schema.testing;

import com.networknt.schema.regex.RegularExpression;
import com.networknt.schema.regex.RegularExpressionFactory;

/**
 * The regular expression engine of the reference validator: every pattern of networknt is read by ECMA-262 in Unicode mode (research.md R21).
 *
 * <p>
 * networknt reads a pattern with the JDK engine by default, and the factory it ships sets the {@code u} flag only from 2019-09 on. A JSON Schema pattern is an
 * ECMA-262 pattern in Unicode mode in every dialect, so the comparison of the verdicts (SC-002) needs one engine, the same one the tests use as the oracle:
 * {@link GraalJs}.
 *
 * <p>
 * Test only. The pattern is searched without anchoring, which is what {@code pattern} and {@code patternProperties} ask of it, and what the JDK factory of
 * networknt does with {@code find()} as well.
 */
public final class UnicodeRegularExpressionFactory implements RegularExpressionFactory {

    /**
     * The factory, which holds no state: the polyglot context of {@link GraalJs} is the one of the JVM.
     */
    public static final UnicodeRegularExpressionFactory INSTANCE = new UnicodeRegularExpressionFactory();

    private UnicodeRegularExpressionFactory() {}

    @Override
    public RegularExpression getRegularExpression(String pattern) {
        return GraalJs.compile(pattern)::matches;
    }
}
