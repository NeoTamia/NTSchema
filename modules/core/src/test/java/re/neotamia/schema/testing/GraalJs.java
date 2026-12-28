package re.neotamia.schema.testing;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;

/**
 * The ECMA-262 engine of the tests: one polyglot context in ECMAScript 2025, in Unicode mode (research.md R21).
 *
 * <p>
 * It serves three oracles: the syntax of a {@code regex} text, which is valid exactly when {@code new RegExp(pattern, "u")} does not throw; the matching
 * semantics of a pattern, which {@link #find} and {@link #compile} give; and the patterns of the reference validator, through
 * {@link UnicodeRegularExpressionFactory}. Every one of them runs with the {@code u} flag, which a JSON Schema pattern always carries (research.md R17), and in
 * the edition of 2025, which owns the modifiers and the duplicate group names in different alternatives.
 *
 * <p>
 * The context is created once per JVM, because starting the engine costs more than every pattern of a test, and it is closed by a shutdown hook. A polyglot
 * context is not thread safe: every call takes its lock, so that a test running its cases in parallel sees one engine at a time.
 *
 * <p>
 * Test only: this class is never part of a published artifact (constitution I), and the interpreter mode the build asks for is enough for an oracle.
 */
public final class GraalJs {

    /**
     * The single context of the JVM.
     */
    private static final Context CONTEXT = Context.newBuilder("js").option("js.ecmascript-version", "2025").build();

    /**
     * Tells whether a text compiles, without letting the engine throw.
     */
    private static final Value IS_VALID = CONTEXT
            .eval(Source.create("js", "(pattern) => { try { new RegExp(pattern, 'u'); return true; } catch (error) { return false; } }"));

    /**
     * The text of the first match of a pattern in a text, or {@code null} when the pattern matches nowhere.
     */
    private static final Value SEARCH = CONTEXT
            .eval(Source.create("js", "(pattern, text) => { const found = new RegExp(pattern, 'u').exec(text); return found === null ? null : found[0]; }"));

    /**
     * Compiles a pattern into a function that tells whether the pattern matches a text, anywhere in it.
     */
    private static final Value COMPILE = CONTEXT
            .eval(Source.create("js", "(pattern) => { const regexp = new RegExp(pattern, 'u'); return (text) => regexp.test(text); }"));

    /**
     * The message that reports the assertion of the engine, which is a bug of the engine and not a verdict: it says what a failure means, so that no pattern of
     * the corpus meets one by accident.
     */
    private static final String ASSERTION = "GraalJS 25.0.1 raised an AssertionError in JSRegexParser.canBothParticipate, its duplicate name check, on this pattern "
            + "of the duplicate name rule, valid or not. That is a bug of the engine, so the case belongs to the tests of the engine and never to a row of the corpus: ";

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(GraalJs::close, "graal-js"));
    }

    private GraalJs() {}

    /**
     * Tells whether a text is an ECMA-262 pattern in Unicode mode, its early errors included.
     *
     * @param pattern the text to read
     * @return {@code true} if {@code new RegExp(pattern, "u")} compiles
     */
    public static boolean isValid(String pattern) {
        Objects.requireNonNull(pattern, "The pattern must not be null.");
        return run(pattern, () -> {
            synchronized (CONTEXT) {
                return IS_VALID.execute(pattern).asBoolean();
            }
        });
    }

    /**
     * The text of the first match of a pattern in a text, as {@code exec} of JavaScript defines it.
     *
     * @param pattern the pattern, which must be valid
     * @param text the text to search
     * @return the matched text, or an empty {@link Optional} when the pattern matches nowhere
     */
    public static Optional<String> find(String pattern, String text) {
        Objects.requireNonNull(pattern, "The pattern must not be null.");
        Objects.requireNonNull(text, "The text must not be null.");
        return run(pattern, () -> {
            synchronized (CONTEXT) {
                final Value found = SEARCH.execute(pattern, text);
                return found.isNull() ? Optional.empty() : Optional.of(found.asString());
            }
        });
    }

    /**
     * Compiles a pattern once, for the texts it is then run on.
     *
     * @param pattern the pattern, which must be valid
     * @return the compiled pattern
     */
    public static EcmaRegExp compile(String pattern) {
        Objects.requireNonNull(pattern, "The pattern must not be null.");
        return run(pattern, () -> {
            synchronized (CONTEXT) {
                return new EcmaRegExp(COMPILE.execute(pattern));
            }
        });
    }

    /**
     * Runs a call of the engine, and reports the assertion it raises on some valid patterns as the bug of the engine that it is.
     *
     * @param pattern the pattern of the call, for the message
     * @param call the call of the engine
     * @param <T> the result of the call
     * @return the result of the call
     */
    private static <T> T run(String pattern, Supplier<T> call) {
        try {
            return call.get();
        } catch (PolyglotException cause) {
            if (!isAssertionOfTheEngine(cause)) throw cause;
            throw new AssertionError(ASSERTION + pattern + ", and the engine said: " + cause.getMessage(), cause);
        }
    }

    /**
     * Tells whether the engine failed inside the assertion of its duplicate name check, which is a bug of the engine: an internal error whose stack names the
     * check, since the guest sees the assertion as a {@link PolyglotException}.
     *
     * @param cause the failure of the engine
     * @return whether it is the assertion of the engine
     */
    private static boolean isAssertionOfTheEngine(PolyglotException cause) {
        if (!cause.isInternalError()) return false;
        for (PolyglotException.StackFrame frame : cause.getPolyglotStackTrace()) {
            if (frame.getRootName().endsWith(".canBothParticipate") || frame.getRootName().equals("canBothParticipate")) return true;
        }
        return false;
    }

    /**
     * A pattern compiled by the engine, searched in a text as JSON Schema searches a pattern: without anchoring.
     */
    public static final class EcmaRegExp {

        private final Value matches;

        private EcmaRegExp(Value matches) {
            this.matches = matches;
        }

        /**
         * Tells whether the pattern matches anywhere in a text.
         *
         * @param text the text to search
         * @return {@code true} if a match starts at one of its indexes
         */
        public boolean matches(String text) {
            Objects.requireNonNull(text, "The text must not be null.");
            synchronized (CONTEXT) {
                return matches.execute(text).asBoolean();
            }
        }
    }

    private static void close() {
        try {
            CONTEXT.close();
        } catch (IllegalStateException ignored) {
            // The context was closed by its own close, or never started: nothing is left to release.
        }
    }
}
