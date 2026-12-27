package re.neotamia.schema.internal.regex;

import java.io.Serial;

/**
 * Thrown when a text is not an ECMA-262 2025 pattern in Unicode mode, its early errors included.
 *
 * <p>
 * Not an API. The exception names the construct that the grammar refuses and the index where it starts, counted in code points from the beginning of the
 * pattern: those two are what a refusal of the model names (research.md R17, {@code contracts/patterns.md}), the wording of the message is not contractual.
 */
public final class EcmaSyntaxException extends IllegalArgumentException {

    @Serial private static final long serialVersionUID = 1L;

    /**
     * The construct that the grammar refuses, as it is written in the pattern.
     */
    private final String construct;

    /**
     * The index of the first code point of the construct, counted from 0.
     */
    private final int index;

    /**
     * Creates the exception.
     *
     * @param construct the construct that the grammar refuses, as it is written in the pattern, for example {@code \a}
     * @param index the index of its first code point, counted from 0
     * @param reason why the construct is not valid, in English
     */
    public EcmaSyntaxException(String construct, int index, String reason) {
        super("the construct \"" + construct + "\" at index " + index + " is not valid ECMA-262 in Unicode mode: " + reason + ".");
        this.construct = construct;
        this.index = index;
    }

    /**
     * The construct that the grammar refuses.
     *
     * @return the construct, as it is written in the pattern
     */
    public String construct() {
        return construct;
    }

    /**
     * The index of the first code point of the construct.
     *
     * @return the index, counted from 0 in code points
     */
    public int index() {
        return index;
    }
}
