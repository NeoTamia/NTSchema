package re.neotamia.schema.internal.regex;

/**
 * The Unicode property that a property escape names.
 *
 * <p>
 * Not an API. {@code \\p{General_Category=Lu}}, {@code \\p{sc=Latn}}, {@code \\p{scx=Greek}} and {@code \\p{Alphabetic}} name three kinds of property, and the
 * value is kept as the pattern writes it, an alias included: the translator resolves it against the tables of the Unicode Character Database, and the parser
 * refuses an unknown name before that (research.md R17).
 *
 * @param kind the kind of property the escape names
 * @param value the value or the name as the pattern writes it, for example {@code Lu}, {@code Latn} or {@code Alpha}
 */
public record EcmaProperty(Kind kind, String value) {

    /**
     * The kinds of property that ECMA-262 accepts.
     */
    public enum Kind {

        /** {@code General_Category}, which the bare form {@code \\p{Lu}} also names. */
        GENERAL_CATEGORY,

        /** {@code Script}. */
        SCRIPT,

        /** {@code Script_Extensions}, which holds the code points a script is used for. */
        SCRIPT_EXTENSIONS,

        /** A binary property, such as {@code Alphabetic} or {@code Emoji}. */
        BINARY
    }
}
