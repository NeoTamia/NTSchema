package re.neotamia.schema.internal;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import re.neotamia.schema.InvalidSchemaException;

/**
 * The compiler of the patterns of the model.
 *
 * <p>Not an API. A pattern is interpreted as an ECMA-262 regular expression with the {@code u} flag, as the
 * editors and the JSON-Schema-Test-Suite do, then compiled with {@link Pattern}: the whitelist of research.md
 * R8 refuses every construct that has no demonstrated common meaning, and the constructs whose meaning
 * differs are translated. The written schema always keeps the pattern as it was declared.
 *
 * <p>The translations are: {@code $} becomes the strict end of the text; {@code .} excludes the four line
 * terminators of ECMA-262 and no more; the white-space and word-boundary escapes become the sets and the
 * assertions of ECMA-262, inside a character class included; a code point escape becomes an hexadecimal
 * escape. The patterns are searched without anchoring, as JSON Schema requires.
 */
public final class Patterns {

    /** The WhiteSpace and LineTerminator code points of ECMA-262, without the enclosing brackets. */
    static final String WHITE_SPACE =
            "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF";

    private static final String WHITE_SPACE_CLASS = "[" + WHITE_SPACE + "]";
    private static final String NON_WHITE_SPACE_CLASS = "[^" + WHITE_SPACE + "]";
    private static final String ANY_CHARACTER = "[^\\n\\r\\u2028\\u2029]";
    private static final String END_OF_TEXT = "\\z";
    private static final String WORD_BOUNDARY = "(?:(?<=\\w)(?!\\w)|(?<!\\w)(?=\\w))";
    private static final String NON_WORD_BOUNDARY = "(?:(?<=\\w)(?=\\w)|(?<!\\w)(?!\\w))";
    private static final String SYNTAX_CHARACTERS = "^$\\.*+?()[]{}|";

    private Patterns() {}

    /**
     * Checks a pattern against the whitelist, translates it and compiles it.
     *
     * @param pattern the pattern, in the syntax of ECMA-262 with the {@code u} flag
     * @param location the location of the pattern in the model, for the message
     * @return the compiled pattern
     * @throws InvalidSchemaException if the pattern is outside the whitelist, or refused by
     *     {@link Pattern#compile(String)}
     */
    public static Pattern compile(String pattern, String location) {
        final String translated = translate(pattern, location);
        try {
            return Pattern.compile(translated);
        } catch (PatternSyntaxException e) {
            throw new InvalidSchemaException(location, "the pattern is not valid (" + e.getDescription() + ")");
        }
    }

    private static String translate(String pattern, String location) {
        final StringBuilder out = new StringBuilder(pattern.length() + 16);
        final Deque<Boolean> groups = new ArrayDeque<>();
        boolean inClass = false;
        boolean classAtoms = false;
        boolean lastAtomIsChar = false;
        boolean pendingRange = false;
        boolean rangeCompleted = false;
        boolean canQuantify = false;
        boolean previousQuantifier = false;
        int index = 0;
        while (index < pattern.length()) {
            final char character = pattern.charAt(index);
            if (inClass) {
                if (character == '\\') {
                    final Escape escape = readEscape(pattern, index, location, true);
                    if (!escape.rangeable() && pendingRange) {
                        throw refuse(location, "-", "a range is bounded by single characters");
                    }
                    out.append(escape.text());
                    index = escape.next();
                    rangeCompleted = pendingRange;
                    pendingRange = false;
                    classAtoms = true;
                    lastAtomIsChar = escape.rangeable();
                    continue;
                }
                switch (character) {
                    case ']' -> {
                        if (!classAtoms) {
                            throw refuse(location, "[]", "an empty character class is not supported");
                        }
                        out.append(']');
                        inClass = false;
                        index++;
                        canQuantify = true;
                        previousQuantifier = false;
                        rangeCompleted = false;
                    }
                    case '[' -> throw refuse(location, "[", "a nested character class is not supported");
                    case '&' -> {
                        if (index + 1 < pattern.length() && pattern.charAt(index + 1) == '&') {
                            throw refuse(location, "&&", "an intersection of character classes is not supported");
                        }
                        // A lone `&` is an ordinary character: it closes the range it ends, as both
                        // ECMA-262 and java.util.regex read `[!-&]`.
                        out.append('&');
                        index++;
                        classAtoms = true;
                        lastAtomIsChar = true;
                        rangeCompleted = pendingRange;
                        pendingRange = false;
                    }
                    case '-' -> {
                        // ECMA-262 reads a hyphen at the head of a class as a literal (`[-a]`, `[^-a]`),
                        // and so does java.util.regex: only a hyphen after an atom opens a range.
                        // A hyphen right after a completed range is a literal too (`[a-c-\d]`), in
                        // ECMA-262 as in java.util.regex: only a hyphen after a single atom opens a range.
                        final boolean literalHyphen = !classAtoms
                                || rangeCompleted
                                || index + 1 >= pattern.length()
                                || pattern.charAt(index + 1) == ']';
                        if (literalHyphen) {
                            out.append('-');
                            index++;
                            classAtoms = true;
                            lastAtomIsChar = true;
                            pendingRange = false;
                            rangeCompleted = false;
                            continue;
                        }
                        if (!lastAtomIsChar) {
                            throw refuse(location, "-", "a range is bounded by single characters");
                        }
                        out.append('-');
                        index++;
                        pendingRange = true;
                        rangeCompleted = false;
                        lastAtomIsChar = false;
                    }
                    default -> {
                        rangeCompleted = pendingRange;
                        pendingRange = false;
                        out.append(character);
                        index++;
                        classAtoms = true;
                        lastAtomIsChar = true;
                    }
                }
                continue;
            }
            if (character == '\\') {
                final Escape escape = readEscape(pattern, index, location, false);
                out.append(escape.text());
                index = escape.next();
                canQuantify = escape.atom();
                previousQuantifier = false;
                continue;
            }
            switch (character) {
                case '[' -> {
                    out.append('[');
                    index++;
                    if (index < pattern.length() && pattern.charAt(index) == '^') {
                        out.append('^');
                        index++;
                    }
                    inClass = true;
                    classAtoms = false;
                    lastAtomIsChar = false;
                    pendingRange = false;
                    rangeCompleted = false;
                    canQuantify = false;
                    previousQuantifier = false;
                }
                case '(' -> {
                    index = openGroup(pattern, index, out, groups, location);
                    canQuantify = false;
                    previousQuantifier = false;
                }
                case ')' -> {
                    if (groups.isEmpty()) throw refuse(location, ")", "a group is closed without being opened");
                    final boolean assertion = groups.pop();
                    out.append(')');
                    index++;
                    canQuantify = !assertion;
                    previousQuantifier = false;
                }
                case '|' -> {
                    out.append('|');
                    index++;
                    canQuantify = false;
                    previousQuantifier = false;
                }
                case '^' -> {
                    out.append('^');
                    index++;
                    canQuantify = false;
                    previousQuantifier = false;
                }
                case '$' -> {
                    out.append(END_OF_TEXT);
                    index++;
                    canQuantify = false;
                    previousQuantifier = false;
                }
                case '.' -> {
                    out.append(ANY_CHARACTER);
                    index++;
                    canQuantify = true;
                    previousQuantifier = false;
                }
                case '*', '+', '?' -> {
                    if (previousQuantifier) {
                        if (character == '?') {
                            out.append('?');
                            index++;
                            previousQuantifier = true;
                            continue;
                        }
                        throw refuse(location, String.valueOf(character), "a possessive quantifier is not supported");
                    }
                    if (!canQuantify) {
                        throw refuse(
                                location,
                                String.valueOf(character),
                                "a quantifier must follow an atom, not an assertion");
                    }
                    out.append(character);
                    index++;
                    canQuantify = false;
                    previousQuantifier = true;
                }
                case '{' -> {
                    final int end = quantifierEnd(pattern, index);
                    if (end < 0) {
                        throw refuse(location, "{", "a quantifier is written `{n}`, `{n,}` or `{n,m}`");
                    }
                    final String quantifier = pattern.substring(index, end);
                    if (previousQuantifier) {
                        throw refuse(location, quantifier, "a quantifier must follow an atom, not another quantifier");
                    }
                    if (!canQuantify) {
                        throw refuse(location, quantifier, "a quantifier must follow an atom, not an assertion");
                    }
                    out.append(quantifier);
                    index = end;
                    canQuantify = false;
                    previousQuantifier = true;
                }
                case ']' -> throw refuse(location, "]", "a `]` without an opening `[`");
                case '}' -> throw refuse(location, "}", "a `}` without an opening `{`");
                default -> {
                    out.append(character);
                    index++;
                    canQuantify = true;
                    previousQuantifier = false;
                }
            }
        }
        if (inClass) throw refuse(location, "[", "a character class is not closed");
        if (!groups.isEmpty()) throw refuse(location, "(", "a group is not closed");
        return out.toString();
    }

    private static int openGroup(String pattern, int start, StringBuilder out, Deque<Boolean> groups, String location) {
        int index = start + 1;
        if (index >= pattern.length() || pattern.charAt(index) != '?') {
            out.append('(');
            groups.push(Boolean.FALSE);
            return index;
        }
        if (index + 1 >= pattern.length()) throw refuse(location, "(?", "a group is incomplete");
        final char kind = pattern.charAt(index + 1);
        switch (kind) {
            case ':' -> {
                out.append("(?:");
                groups.push(Boolean.FALSE);
                return index + 2;
            }
            case '=' -> {
                out.append("(?=");
                groups.push(Boolean.TRUE);
                return index + 2;
            }
            case '!' -> {
                out.append("(?!");
                groups.push(Boolean.TRUE);
                return index + 2;
            }
            case '<' -> {
                if (index + 2 < pattern.length() && pattern.charAt(index + 2) == '=') {
                    out.append("(?<=");
                    groups.push(Boolean.TRUE);
                    return index + 3;
                }
                if (index + 2 < pattern.length() && pattern.charAt(index + 2) == '!') {
                    out.append("(?<!");
                    groups.push(Boolean.TRUE);
                    return index + 3;
                }
                final int close = pattern.indexOf('>', index + 2);
                if (close < 0) throw refuse(location, "(?<", "a group name is not closed");
                out.append("(?<").append(pattern, index + 2, close).append('>');
                groups.push(Boolean.FALSE);
                return close + 1;
            }
            default -> {
                final StringBuilder construct = new StringBuilder("(?");
                int cursor = index + 1;
                while (cursor < pattern.length() && Character.isLetter(pattern.charAt(cursor))) {
                    construct.append(pattern.charAt(cursor));
                    cursor++;
                }
                if (cursor < pattern.length() && (pattern.charAt(cursor) == ':' || pattern.charAt(cursor) == '>')) {
                    construct.append(pattern.charAt(cursor));
                }
                if (construct.length() == 2) construct.append(kind);
                throw refuse(location, construct.toString(), "an inline flag or an atomic group is not supported");
            }
        }
    }

    private static int quantifierEnd(String pattern, int start) {
        int index = start + 1;
        final int firstDigit = index;
        while (index < pattern.length() && isDigit(pattern.charAt(index))) index++;
        if (index == firstDigit) return -1;
        if (index < pattern.length() && pattern.charAt(index) == ',') {
            index++;
            while (index < pattern.length() && isDigit(pattern.charAt(index))) index++;
        }
        if (index >= pattern.length() || pattern.charAt(index) != '}') return -1;
        return index + 1;
    }

    private static Escape readEscape(String pattern, int start, String location, boolean inClass) {
        if (start + 1 >= pattern.length()) throw refuse(location, "\\", "a pattern ends with a backslash");
        final char kind = pattern.charAt(start + 1);
        switch (kind) {
            case 'd', 'D', 'w', 'W' -> {
                return new Escape("\\" + kind, start + 2, true, false);
            }
            case 's' -> {
                return new Escape(WHITE_SPACE_CLASS, start + 2, true, false);
            }
            case 'S' -> {
                return new Escape(NON_WHITE_SPACE_CLASS, start + 2, true, false);
            }
            case 't', 'n', 'r', 'f' -> {
                return new Escape("\\" + kind, start + 2, true, true);
            }
            case 'b' -> {
                if (inClass) {
                    throw refuse(location, "\\b", "a word boundary is not a character inside a class");
                }
                if (start + 2 < pattern.length() && pattern.charAt(start + 2) == '{') {
                    throw refuse(location, "\\b{", "a word boundary with a flag is not supported");
                }
                return new Escape(WORD_BOUNDARY, start + 2, false, false);
            }
            case 'B' -> {
                if (inClass) {
                    throw refuse(location, "\\B", "a word boundary is not a character inside a class");
                }
                return new Escape(NON_WORD_BOUNDARY, start + 2, false, false);
            }
            case 'x' -> {
                if (start + 2 < pattern.length() && pattern.charAt(start + 2) == '{') {
                    throw refuse(location, "\\x{", "a `\\x{…}` escape is not supported");
                }
                if (start + 3 < pattern.length()
                        && isHex(pattern.charAt(start + 2))
                        && isHex(pattern.charAt(start + 3))) {
                    return new Escape(pattern.substring(start, start + 4), start + 4, true, true);
                }
                throw refuse(location, "\\x", "a `\\x` escape is followed by two hexadecimal digits");
            }
            case 'u' -> {
                if (start + 2 < pattern.length() && pattern.charAt(start + 2) == '{') {
                    final int close = pattern.indexOf('}', start + 3);
                    if (close < 0) throw refuse(location, "\\u{", "a code point escape is not closed");
                    final String digits = pattern.substring(start + 3, close);
                    if (digits.isEmpty() || !allHex(digits)) {
                        throw refuse(location, "\\u{" + digits + "}", "a code point escape is hexadecimal");
                    }
                    final int codePoint = codePoint(digits, location);
                    return new Escape("\\x{" + Integer.toHexString(codePoint) + "}", close + 1, true, true);
                }
                if (start + 5 < pattern.length() && allHex(pattern.substring(start + 2, start + 6))) {
                    return new Escape(pattern.substring(start, start + 6), start + 6, true, true);
                }
                throw refuse(location, "\\u", "a `\\u` escape is followed by four hexadecimal digits");
            }
            default -> {
                if (kind == '-' && inClass) return new Escape("\\-", start + 2, true, true);
                if (SYNTAX_CHARACTERS.indexOf(kind) >= 0) {
                    final String text = kind == '\\' ? "\\\\" : "\\" + kind;
                    return new Escape(text, start + 2, true, true);
                }
                if (kind == '/') return new Escape("/", start + 2, true, true);
                throw refuse(
                        location, "\\" + kind, "the escape is not in the whitelist of the common ECMA-262 constructs");
            }
        }
    }

    private static boolean isDigit(char character) {
        return character >= '0' && character <= '9';
    }

    /**
     * The code point a run of hexadecimal digits names, read as a number: leading zeros are allowed and a
     * long run of digits is refused on its value before it can overflow.
     *
     * @param digits the hexadecimal digits, not empty
     * @param location the location of the pattern, for the message
     * @return the code point
     * @throws InvalidSchemaException if the value is past the last code point
     */
    private static int codePoint(String digits, String location) {
        long value = 0;
        for (int index = 0; index < digits.length(); index++) {
            value = value * 16 + hexValue(digits.charAt(index));
            if (value > Character.MAX_CODE_POINT) {
                throw refuse(
                        location,
                        "\\u{" + digits + "}",
                        "a code point escape stays at or below 10FFFF, this one is larger");
            }
        }
        return (int) value;
    }

    private static int hexValue(char character) {
        if (isDigit(character)) return character - '0';
        return Character.toLowerCase(character) - 'a' + 10;
    }

    private static boolean isHex(char character) {
        return isDigit(character) || (character >= 'a' && character <= 'f') || (character >= 'A' && character <= 'F');
    }

    private static boolean allHex(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (!isHex(text.charAt(index))) return false;
        }
        return true;
    }

    private static InvalidSchemaException refuse(String location, String construct, String reason) {
        return new InvalidSchemaException(location, "the construct \"" + construct + "\" is refused: " + reason + ".");
    }

    /**
     * An escape read from the pattern: its translation, the index after it, and what it stands for.
     *
     * @param text the translated text
     * @param next the index of the pattern after the escape
     * @param atom whether it is an atom, which a quantifier may follow
     * @param rangeable whether it is a single character, which may bound a range of a class
     */
    private record Escape(String text, int next, boolean atom, boolean rangeable) {}
}
