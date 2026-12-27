package re.neotamia.schema.internal.regex;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The parser of the ECMA-262 2025 {@code Pattern} grammar in Unicode mode, which decides the syntax of a JSON Schema pattern and of a {@code regex} text.
 *
 * <p>
 * Not an API. It implements the grammar with its early errors (research.md R17): a duplicate group name on one path, a backreference that names no group, a
 * quantifier count out of order, a class range out of order or bounded by a class escape, a lone {@code {} {@code }} or {@code ]}, an identity escape, an octal
 * escape, an unknown Unicode property, and every other early error of the edition. A JSON Schema pattern carries no flag, so the edition is pinned and the only
 * modifiers a pattern meets are those of its own modifier groups, {@code (?ims-ims:…)}.
 *
 * <p>
 * The grammar is read iteratively: groups nest through an explicit stack, so a pattern nested a hundred thousand levels deep is read in constant stack space,
 * which a JSON Schema author can reach without meaning to. The positions are indexes in code points, not in UTF-16 units, and an escape is decoded as it is
 * read: a surrogate pair names one code point.
 *
 * <p>
 * A group name is decided in one pass. The names that the alternative being read declares, the ones its closed groups left there, and the ones its enclosing
 * alternatives hold, form a frontier that a set answers in constant time; a name leaves it when the alternative it sits in starts another branch, and the
 * pattern is refused when a name joins a frontier that already holds it. Two groups of one name therefore conflict exactly when a value can match both, which
 * is the rule of ECMA-262 2025, and a pattern of a hundred thousand named groups costs a hundred thousand steps.
 *
 * <p>
 * The parser accepts a text as it is, without translating anything: a pattern that is valid ECMA-262 but that {@code java.util.regex} cannot express with the
 * same meaning is valid here, and the translation reports it.
 */
public final class EcmaParser {

    /**
     * The maximum of a quantifier that has no upper bound.
     */
    private static final long UNBOUNDED = Long.MAX_VALUE;

    /**
     * The characters that an identity escape may name in Unicode mode.
     */
    private static final String SYNTAX_CHARACTERS = "^$\\.*+?()[]{}|";

    private static final int ZERO_WIDTH_NON_JOINER = 0x200C;
    private static final int ZERO_WIDTH_JOINER = 0x200D;

    /**
     * The vertical tilde, a letter of the general category Lm that ECMA-262 2025 does not admit in a name, since it is also a Pattern_Syntax character.
     */
    private static final int VERTICAL_TILDE = 0x2E2F;

    /**
     * The code points of Other_ID_Start, the ones that UCD 15.0.0 adds to the start of an identifier beyond the letters and the letter numbers.
     */
    private static final int[] OTHER_ID_START = {0x1885, 0x1886, 0x2118, 0x212E, 0x309B, 0x309C};

    /**
     * The code points of Other_ID_Continue, the ones that UCD 15.0.0 adds to the rest of an identifier beyond the marks and the connector punctuation.
     */
    private static final int[] OTHER_ID_CONTINUE = {0x00B7, 0x0387, 0x1369, 0x136A, 0x136B, 0x136C, 0x136D, 0x136E, 0x136F, 0x1370, 0x1371, 0x19DA};

    private final int[] codePoints;

    private final int length;
    private final Deque<Frame> frames = new ArrayDeque<>();
    private final List<Reference> references = new ArrayList<>();
    private final Set<String> frontier = new HashSet<>();
    private final Set<String> declared = new HashSet<>();
    private int position;
    private int captures;

    private EcmaParser(String pattern) {
        this.codePoints = pattern.codePoints().toArray();
        this.length = codePoints.length;
    }

    /**
     * Reads a pattern.
     *
     * @param pattern the text, in the syntax of ECMA-262 2025 with the {@code u} flag
     * @return the tree of the pattern
     * @throws EcmaSyntaxException if the text is not an ECMA-262 pattern in Unicode mode
     */
    public static EcmaNode parse(String pattern) {
        Objects.requireNonNull(pattern, "The pattern must not be null.");
        return new EcmaParser(pattern).run();
    }

    /**
     * Tells whether a text is an ECMA-262 2025 pattern in Unicode mode.
     *
     * @param pattern the text, never {@code null}
     * @return {@code true} if {@link #parse(String)} accepts it
     */
    public static boolean isValid(String pattern) {
        try {
            parse(pattern);
            return true;
        } catch (EcmaSyntaxException e) {
            return false;
        }
    }

    private EcmaNode run() {
        frames.push(new Frame(0, 0, false, 0, null, EcmaNode.Modifiers.NONE, null));
        while (position < length) {
            final int character = codePoints[position];
            switch (character) {
                case '\\' -> readEscape();
                case '[' -> readClass();
                case '(' -> openGroup();
                case ')' -> closeGroup();
                case '|' -> nextAlternative();
                case '^' -> appendPosition(EcmaNode.AssertionKind.START);
                case '$' -> appendPosition(EcmaNode.AssertionKind.END);
                case '.' -> {
                    append(new EcmaNode.Dot(position));
                    position++;
                }
                case '*' -> quantifier(0, UNBOUNDED, "*");
                case '+' -> quantifier(1, UNBOUNDED, "+");
                case '?' -> optionalQuantifier();
                case '{' -> bracedQuantifier();
                case '}' -> throw syntax("}", position, "a `}` is written inside a quantifier");
                case ']' -> throw syntax("]", position, "a `]` without an opening `[`");
                default -> {
                    append(new EcmaNode.Literal(position, character));
                    position++;
                }
            }
        }
        if (frames.size() > 1) throw syntax("(", frames.peek().index, "a group is not closed");
        final Frame root = frames.pop();
        finishAlternative(root);
        validate();
        return new EcmaNode.Disjunction(0, List.copyOf(root.alternatives));
    }

    /**
     * Reads an escape outside a character class.
     */
    private void readEscape() {
        final int start = position;
        if (start + 1 >= length) throw syntax("\\", start, "a pattern ends with a backslash");
        final int kind = codePoints[start + 1];
        switch (kind) {
            case 'b' -> appendBoundary(start, EcmaNode.AssertionKind.WORD_BOUNDARY);
            case 'B' -> appendBoundary(start, EcmaNode.AssertionKind.NON_WORD_BOUNDARY);
            case 'd', 'D', 's', 'S', 'w', 'W' -> {
                append(new EcmaNode.PredefinedClass(start, predefined(kind)));
                position = start + 2;
            }
            case 'p', 'P' -> {
                final boolean complemented = kind == 'P';
                final EcmaProperty property = readProperty(start);
                append(new EcmaNode.PropertyClass(start, property, complemented));
            }
            case 'k' -> readNamedReference(start);
            case 'c' -> {
                append(new EcmaNode.Literal(start, controlEscape(start)));
            }
            case 'x' -> append(new EcmaNode.Literal(start, hexadecimalEscape(start)));
            case 'u' -> {
                final UnicodeEscape escape = readUnicodeEscape(start);
                position = escape.next;
                append(new EcmaNode.Literal(start, escape.codePoint));
            }
            case 'f', 'n', 'r', 't', 'v' -> {
                position = start + 2;
                append(new EcmaNode.Literal(start, plainEscape(kind)));
            }
            case '0' -> {
                if (start + 2 < length && isDigit(codePoints[start + 2])) {
                    throw syntax(string(start, start + 3), start, "an octal escape is not valid in Unicode mode");
                }
                position = start + 2;
                append(new EcmaNode.Literal(start, 0));
            }
            case '1', '2', '3', '4', '5', '6', '7', '8', '9' -> readNumberedReference(start);
            default -> {
                if (!isSyntaxCharacter(kind)) {
                    throw syntax("\\" + render(kind), start, "an identity escape names a syntax character or a slash in Unicode mode");
                }
                position = start + 2;
                append(new EcmaNode.Literal(start, kind));
            }
        }
    }

    /**
     * Reads a character class, which holds no nesting in Unicode mode.
     */
    private void readClass() {
        final int start = position;
        position++;
        boolean negated = false;
        if (position < length && codePoints[position] == '^') {
            negated = true;
            position++;
        }
        final List<EcmaNode.ClassElement> elements = new ArrayList<>();
        while (true) {
            if (position >= length) throw syntax("[", start, "a character class is not closed");
            if (codePoints[position] == ']') {
                position++;
                break;
            }
            final ClassAtom first = readClassAtom();
            if (position < length && codePoints[position] == '-' && position + 1 < length && codePoints[position + 1] != ']') {
                position++;
                final ClassAtom second = readClassAtom();
                final String construct = string(first.index, position);
                if (first.single < 0 || second.single < 0) throw syntax(construct, first.index, "a range is bounded by single characters");
                if (first.single > second.single) throw syntax(construct, first.index, "a range is out of order");
                elements.add(new EcmaNode.ClassRange(first.index, first.single, second.single));
            } else {
                elements.add(first.element);
            }
        }
        append(new EcmaNode.CharacterClass(start, negated, List.copyOf(elements)));
    }

    /**
     * Reads one atom of a character class: a code point, which may bound a range, or a class escape.
     */
    private ClassAtom readClassAtom() {
        final int start = position;
        if (codePoints[start] != '\\') {
            position++;
            return new ClassAtom(start, new EcmaNode.ClassLiteral(start, codePoints[start]), codePoints[start]);
        }
        if (start + 1 >= length) throw syntax("\\", start, "a pattern ends with a backslash");
        final int kind = codePoints[start + 1];
        switch (kind) {
            case 'b' -> {
                position = start + 2;
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, 0x08), 0x08);
            }
            case 'd', 'D', 's', 'S', 'w', 'W' -> {
                position = start + 2;
                return new ClassAtom(start, new EcmaNode.ClassPredefined(start, predefined(kind)), -1);
            }
            case 'p', 'P' -> {
                final boolean complemented = kind == 'P';
                final EcmaProperty property = readProperty(start);
                return new ClassAtom(start, new EcmaNode.ClassProperty(start, property, complemented), -1);
            }
            case 'c' -> {
                final int value = controlEscape(start);
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, value), value);
            }
            case 'x' -> {
                final int value = hexadecimalEscape(start);
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, value), value);
            }
            case 'u' -> {
                final UnicodeEscape escape = readUnicodeEscape(start);
                position = escape.next;
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, escape.codePoint), escape.codePoint);
            }
            case 'f', 'n', 'r', 't', 'v' -> {
                position = start + 2;
                final int value = plainEscape(kind);
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, value), value);
            }
            case '0' -> {
                if (start + 2 < length && isDigit(codePoints[start + 2])) {
                    throw syntax(string(start, start + 3), start, "an octal escape is not valid in Unicode mode");
                }
                position = start + 2;
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, 0), 0);
            }
            case '1', '2', '3', '4', '5', '6', '7', '8', '9' -> {
                int cursor = start + 1;
                while (cursor < length && isDigit(codePoints[cursor])) cursor++;
                throw syntax(string(start, cursor), start, "a backreference is not a character of a class");
            }
            default -> {
                if (!isSyntaxCharacter(kind) && kind != '-') {
                    throw syntax("\\" + render(kind), start, "an identity escape names a syntax character, a slash or a hyphen in Unicode mode");
                }
                position = start + 2;
                return new ClassAtom(start, new EcmaNode.ClassLiteral(start, kind), kind);
            }
        }
    }

    /**
     * Reads a Unicode property escape, {@code \p{…}} or {@code \P{…}}.
     */
    private EcmaProperty readProperty(int start) {
        if (start + 2 >= length || codePoints[start + 2] != '{') {
            throw syntax(string(start, Math.min(start + 2, length)), start, "a property escape is written with a braced name");
        }
        final int close = indexOf('}', start + 3);
        if (close < 0) throw syntax(string(start, length), start, "a property escape is not closed");
        final String body = string(start + 3, close);
        final String construct = string(start, close + 1);
        position = close + 1;
        final int equals = body.indexOf('=');
        if (equals < 0) {
            if (EcmaProperties.isGeneralCategory(body)) return new EcmaProperty(EcmaProperty.Kind.GENERAL_CATEGORY, body);
            if (EcmaProperties.isBinaryProperty(body)) return new EcmaProperty(EcmaProperty.Kind.BINARY, body);
            throw syntax(construct, start, "an unknown property name or value");
        }
        final String name = body.substring(0, equals);
        final String value = body.substring(equals + 1);
        return switch (name) {
            case "General_Category", "gc" -> {
                requireValue(EcmaProperties.isGeneralCategory(value), construct, start);
                yield new EcmaProperty(EcmaProperty.Kind.GENERAL_CATEGORY, value);
            }
            case "Script", "sc" -> {
                requireValue(EcmaProperties.isScript(value), construct, start);
                yield new EcmaProperty(EcmaProperty.Kind.SCRIPT, value);
            }
            case "Script_Extensions", "scx" -> {
                requireValue(EcmaProperties.isScript(value), construct, start);
                yield new EcmaProperty(EcmaProperty.Kind.SCRIPT_EXTENSIONS, value);
            }
            default -> throw syntax(construct, start, "an unknown property name");
        };
    }

    private static void requireValue(boolean known, String construct, int index) {
        if (!known) throw new EcmaSyntaxException(construct, index, "an unknown property value");
    }

    /**
     * Reads {@code \k<name>}: the name may name a group that the pattern has not read yet.
     */
    private void readNamedReference(int start) {
        if (start + 2 >= length || codePoints[start + 2] != '<') throw syntax("\\k", start, "a named backreference is written with a braced name");
        final Name name = readName(start + 3, start);
        final int close = name.close;
        if (close < 0) throw syntax(string(start, length), start, "a named backreference is not closed");
        final String source = string(start, close + 1);
        position = close + 1;
        references.add(new Reference(start, source, 0, name.text));
        append(new EcmaNode.Backreference(start, 0, name.text));
    }

    /**
     * Reads a {@code RegExpIdentifierName} of a group or of a reference, its escapes decoded.
     *
     * @param from the index of the first code point of the name
     * @param start the index of the construct that holds the name, for a message
     * @return the name, and the index of the {@code >} that closes it, or -1 when it is not closed
     */
    private Name readName(int from, int start) {
        final StringBuilder text = new StringBuilder();
        int cursor = from;
        boolean first = true;
        while (true) {
            if (cursor >= length) return new Name(text.toString(), -1);
            final int character = codePoints[cursor];
            if (character == '>') return new Name(text.toString(), cursor);
            final int codePoint;
            final int next;
            if (character == '\\') {
                if (cursor + 1 >= length || codePoints[cursor + 1] != 'u') {
                    throw syntax(string(cursor, Math.min(cursor + 2, length)), cursor, "a group name escapes a code point with `u`");
                }
                final UnicodeEscape escape = readUnicodeEscape(cursor);
                codePoint = escape.codePoint;
                next = escape.next;
            } else {
                codePoint = character;
                next = cursor + 1;
            }
            if (first ? !isIdentifierStart(codePoint) : !isIdentifierPart(codePoint)) {
                final int close = indexOf('>', cursor);
                throw syntax(close < 0 ? string(cursor, length) : string(cursor, close), cursor, "a group name is an identifier");
            }
            text.appendCodePoint(codePoint);
            cursor = next;
            first = false;
        }
    }

    /**
     * Reads the number of a {@code DecimalEscape}: a reference to the group of that number, which the pattern may not have read yet.
     */
    private void readNumberedReference(int start) {
        int cursor = start + 1;
        while (cursor < length && isDigit(codePoints[cursor])) cursor++;
        final String digits = string(start + 1, cursor);
        final long number = decimal(digits);
        position = cursor;
        references.add(new Reference(start, string(start, cursor), number, null));
        append(new EcmaNode.Backreference(start, (int) Math.min(number, Integer.MAX_VALUE), null));
    }

    /**
     * Reads the letter of a {@code \c} escape and returns the control character it names.
     */
    private int controlEscape(int start) {
        final int letter = start + 2;
        if (letter >= length || !isAsciiLetter(codePoints[letter])) {
            throw syntax(string(start, Math.min(letter + 1, length)), start, "a control escape is followed by a letter");
        }
        position = letter + 1;
        return codePoints[letter] % 32;
    }

    /**
     * Reads the two hexadecimal digits of a {@code \x} escape.
     */
    private int hexadecimalEscape(int start) {
        final int first = start + 2;
        if (first >= length || codePoints[first] == '{') throw syntax("\\x", start, "a hexadecimal escape is followed by two hexadecimal digits");
        if (first + 1 >= length || !isHex(codePoints[first]) || !isHex(codePoints[first + 1])) {
            throw syntax(string(start, Math.min(first + 2, length)), start, "a hexadecimal escape is followed by two hexadecimal digits");
        }
        position = first + 2;
        return (int) hexadecimal(string(first, first + 2));
    }

    /**
     * Reads a {@code u} escape: four hexadecimal digits, or a braced code point. A lead surrogate followed by the escape of a trail surrogate names one code
     * point.
     */
    private UnicodeEscape readUnicodeEscape(int start) {
        final int cursor = start + 2;
        if (cursor < length && codePoints[cursor] == '{') {
            final int close = indexOf('}', cursor + 1);
            if (close < 0) throw syntax(string(start, length), start, "a code point escape is not closed");
            final String digits = string(cursor + 1, close);
            if (digits.isEmpty() || !isHex(digits)) throw syntax(string(start, close + 1), start, "a code point escape is hexadecimal");
            final long value = hexadecimal(digits);
            if (value > Character.MAX_CODE_POINT) throw syntax(string(start, close + 1), start, "a code point escape stays at or below 10FFFF");
            return new UnicodeEscape((int) value, close + 1);
        }
        if (cursor + 4 <= length && isHex(string(cursor, cursor + 4))) {
            final int value = (int) hexadecimal(string(cursor, cursor + 4));
            final int next = cursor + 4;
            if (Character.isHighSurrogate((char) value) && next + 6 <= length && codePoints[next] == '\\' && codePoints[next + 1] == 'u'
                    && isHex(string(next + 2, next + 6))) {
                final int trail = (int) hexadecimal(string(next + 2, next + 6));
                if (Character.isLowSurrogate((char) trail)) return new UnicodeEscape(Character.toCodePoint((char) value, (char) trail), next + 6);
            }
            return new UnicodeEscape(value, next);
        }
        throw syntax(string(start, Math.min(start + 6, length)), start, "a `u` escape is four hexadecimal digits or a braced code point");
    }

    /**
     * Reads a group, an assertion or a modifier group, and reads its body on the stack.
     */
    private void openGroup() {
        final int start = position;
        if (start + 1 >= length) throw syntax("(", start, "a group is not closed");
        final int marker = codePoints[start + 1];
        if (marker != '?') {
            position = start + 1;
            pushGroup(start, true, ++captures, null, 0, frame().modifiers);
            return;
        }
        if (start + 2 >= length) throw syntax("(?", start, "a group is not closed");
        final int kind = codePoints[start + 2];
        switch (kind) {
            case ':' -> {
                position = start + 3;
                pushGroup(start, false, 0, null, 0, frame().modifiers);
            }
            case '=' -> {
                position = start + 3;
                push(start, EcmaNode.AssertionKind.LOOKAHEAD);
            }
            case '!' -> {
                position = start + 3;
                push(start, EcmaNode.AssertionKind.NEGATIVE_LOOKAHEAD);
            }
            case '<' -> {
                if (start + 3 >= length) throw syntax("(?<", start, "a group is not closed");
                final int next = codePoints[start + 3];
                if (next == '=') {
                    position = start + 4;
                    push(start, EcmaNode.AssertionKind.LOOKBEHIND);
                } else if (next == '!') {
                    position = start + 4;
                    push(start, EcmaNode.AssertionKind.NEGATIVE_LOOKBEHIND);
                } else {
                    final Name name = readGroupName(start);
                    position = name.close + 1;
                    pushGroup(start, true, ++captures, name.text, start + 3, frame().modifiers);
                }
            }
            case 'i', 'm', 's', '-' -> readModifiers(start);
            default -> throw syntax("(?" + render(kind), start, "an unknown group");
        }
    }

    /**
     * Reads the name of a group, {@code <name>}, which must not be empty and must be an identifier.
     */
    private Name readGroupName(int start) {
        final int open = start + 2;
        if (start + 3 >= length) throw syntax("(?<", start, "a group name is not closed");
        if (codePoints[start + 3] == '>') throw syntax("<>", open, "a group name is empty");
        final Name name = readName(start + 3, start);
        if (name.close < 0) throw syntax("(?<", start, "a group name is not closed");
        return name;
    }

    /**
     * Reads a modifier group, {@code (?ims-ims:…)}: the only way a flag reaches a JSON Schema pattern.
     */
    private void readModifiers(int start) {
        final EcmaNode.Modifiers enclosing = frame().modifiers;
        final StringBuilder construct = new StringBuilder("(?");
        boolean removing = false;
        boolean ignoreCase = false;
        boolean multiline = false;
        boolean dotAll = false;
        boolean removedIgnoreCase = false;
        boolean removedMultiline = false;
        boolean removedDotAll = false;
        int cursor = start + 2;
        while (cursor < length) {
            final int character = codePoints[cursor];
            if (character == ':') {
                if (removing && !ignoreCase && !multiline && !dotAll && !removedIgnoreCase && !removedMultiline && !removedDotAll) {
                    throw new EcmaSyntaxException(construct.toString(), start, "a `-` removes at least one modifier");
                }
                position = cursor + 1;
                final EcmaNode.Modifiers added = new EcmaNode.Modifiers(ignoreCase, multiline, dotAll);
                final EcmaNode.Modifiers removed = new EcmaNode.Modifiers(removedIgnoreCase, removedMultiline, removedDotAll);
                pushGroup(start, false, 0, null, 0, enclosing.applied(added, removed));
                return;
            }
            construct.appendCodePoint(character);
            cursor++;
            if (character == '-') {
                if (removing) throw new EcmaSyntaxException(construct.toString(), start, "a modifier group writes one `-`");
                removing = true;
                continue;
            }
            final boolean written = removing
                    ? (character == 'i' && removedIgnoreCase) || (character == 'm' && removedMultiline) || (character == 's' && removedDotAll)
                    : (character == 'i' && ignoreCase) || (character == 'm' && multiline) || (character == 's' && dotAll);
            switch (character) {
                case 'i' -> ignoreCase = ignoreCase || !removing;
                case 'm' -> multiline = multiline || !removing;
                case 's' -> dotAll = dotAll || !removing;
                default -> throw new EcmaSyntaxException(construct.toString(), start, "a modifier group names `i`, `m` and `s`");
            }
            removedIgnoreCase = removedIgnoreCase || (removing && character == 'i');
            removedMultiline = removedMultiline || (removing && character == 'm');
            removedDotAll = removedDotAll || (removing && character == 's');
            if (written || (ignoreCase && removedIgnoreCase) || (multiline && removedMultiline) || (dotAll && removedDotAll)) {
                throw new EcmaSyntaxException(construct.toString(), start, "a modifier is written once");
            }
        }
        throw new EcmaSyntaxException(construct.toString(), start, "a group is not closed");
    }

    private void pushGroup(int start, boolean capturing, int number, String name, int nameIndex, EcmaNode.Modifiers modifiers) {
        final Frame frame = frame();
        if (name != null) declare(name, nameIndex, frame);
        frames.push(new Frame(start, position, capturing, number, name, modifiers, null));
    }

    private void push(int start, EcmaNode.AssertionKind assertion) {
        frames.push(new Frame(start, position, false, 0, null, frame().modifiers, assertion));
    }

    /**
     * Declares the name of a group in the alternative its frame is reading: the frontier holds the names of that alternative, of the groups their closed
     * alternatives left there, and of every enclosing alternative, so a name the frontier already holds is one that a value can match twice.
     *
     * @param name the decoded name
     * @param nameIndex the index of its first code point in the pattern
     * @param frame the frame the group is written in
     */
    private void declare(String name, int nameIndex, Frame frame) {
        if (!frontier.add(name)) throw syntax(name, nameIndex, "a group name is used twice on one path");
        declared.add(name);
        frame.addName(name);
    }

    private void closeGroup() {
        if (frames.size() == 1) throw syntax(")", position, "a group is closed without being opened");
        final Frame frame = frames.pop();
        finishAlternative(frame);
        final EcmaNode.Disjunction body = new EcmaNode.Disjunction(frame.bodyIndex, List.copyOf(frame.alternatives));
        position++;
        frame().absorb(frame, frontier);
        if (frame.assertion != null) {
            append(new EcmaNode.Assertion(frame.index, frame.assertion, body));
        } else {
            append(new EcmaNode.Group(frame.index, frame.capturing, frame.number, frame.name, frame.modifiers, body));
        }
    }

    private void nextAlternative() {
        final Frame frame = frame();
        finishAlternative(frame);
        frame.alternativeStart = position + 1;
        frame.release(frontier);
        frame.quantifiable = false;
        frame.lazyAllowed = false;
        position++;
    }

    private void finishAlternative(Frame frame) {
        final int index = frame.terms.isEmpty() ? frame.alternativeStart : frame.terms.getFirst().index();
        frame.alternatives.add(new EcmaNode.Alternative(index, List.copyOf(frame.terms)));
        frame.terms = new ArrayList<>();
    }

    private void appendPosition(EcmaNode.AssertionKind kind) {
        append(new EcmaNode.Assertion(position, kind, null));
        position++;
    }

    private void appendBoundary(int start, EcmaNode.AssertionKind kind) {
        append(new EcmaNode.Assertion(start, kind, null));
        position = start + 2;
    }

    private void append(EcmaNode.Atom atom) {
        final Frame frame = frame();
        frame.terms.add(new EcmaNode.Term(atom.index(), atom, null));
        frame.quantifiable = true;
        frame.lazyAllowed = false;
    }

    private void append(EcmaNode.Assertion assertion) {
        final Frame frame = frame();
        frame.terms.add(assertion);
        frame.quantifiable = false;
        frame.lazyAllowed = false;
    }

    private void quantifier(long minimum, long maximum, String construct) {
        quantifier(position, position + 1, minimum, maximum, construct);
    }

    private void quantifier(int start, int end, long minimum, long maximum, String construct) {
        final Frame frame = frame();
        if (!frame.quantifiable) throw syntax(construct, start, "a quantifier follows an atom");
        final EcmaNode.Term last = (EcmaNode.Term) frame.terms.getLast();
        frame.terms.set(frame.terms.size() - 1, new EcmaNode.Term(last.index(), last.atom(), new EcmaNode.Quantifier(start, minimum, maximum, false)));
        frame.quantifiable = false;
        frame.lazyAllowed = true;
        position = end;
    }

    private void optionalQuantifier() {
        final Frame frame = frame();
        if (frame.quantifiable) {
            quantifier(0, 1, "?");
            return;
        }
        if (!frame.lazyAllowed) throw syntax("?", position, "a quantifier follows an atom");
        final EcmaNode.Term last = (EcmaNode.Term) frame.terms.getLast();
        final EcmaNode.Quantifier quantifier = last.quantifier();
        frame.terms.set(frame.terms.size() - 1,
                new EcmaNode.Term(last.index(), last.atom(), new EcmaNode.Quantifier(quantifier.index(), quantifier.minimum(), quantifier.maximum(), true)));
        frame.lazyAllowed = false;
        position++;
    }

    private void bracedQuantifier() {
        final int start = position;
        int cursor = start + 1;
        final int first = cursor;
        while (cursor < length && isDigit(codePoints[cursor])) cursor++;
        if (cursor == first) throw syntax("{", start, "a quantifier is written with digits between braces");
        final String minimum = string(first, cursor);
        String maximum = minimum;
        if (cursor < length && codePoints[cursor] == ',') {
            cursor++;
            final int second = cursor;
            while (cursor < length && isDigit(codePoints[cursor])) cursor++;
            maximum = cursor == second ? null : string(second, cursor);
        }
        if (cursor >= length || codePoints[cursor] != '}') throw syntax("{", start, "a quantifier is written with digits between braces");
        final String construct = string(start, cursor + 1);
        if (maximum != null && compareDigits(maximum, minimum) < 0) throw syntax(construct, start, "a quantifier count is out of order");
        quantifier(start, cursor + 1, decimal(minimum), maximum == null ? UNBOUNDED : decimal(maximum), construct);
    }

    /**
     * Compares two runs of decimal digits by the value they write: the counts saturate before the pattern is checked, so a count is compared as the pattern
     * writes it, and a leading zero does not change its value.
     *
     * @param first the digits of the first count
     * @param second the digits of the second count
     * @return a negative number when the first count is the smaller, zero when they are equal, a positive number otherwise
     */
    private static int compareDigits(String first, String second) {
        final String left = withoutLeadingZeros(first);
        final String right = withoutLeadingZeros(second);
        if (left.length() != right.length()) return left.length() < right.length() ? -1 : 1;
        return left.compareTo(right);
    }

    private static String withoutLeadingZeros(String digits) {
        int index = 0;
        while (index + 1 < digits.length() && digits.charAt(index) == '0') index++;
        return digits.substring(index);
    }

    /**
     * Checks the references of the whole pattern: a reference may precede the group it names, so it is decided once every group is read.
     */
    private void validate() {
        for (Reference reference : references) {
            if (reference.name != null) {
                if (!declared.contains(reference.name)) throw syntax(reference.source, reference.index, "a named backreference names a group of the pattern");
            } else if (reference.number > captures) {
                throw syntax(reference.source, reference.index, "a backreference names a group of the pattern");
            }
        }
    }

    private Frame frame() {
        return frames.peek();
    }

    private String string(int from, int to) {
        final StringBuilder text = new StringBuilder();
        for (int index = from; index < to; index++) text.appendCodePoint(codePoints[index]);
        return text.toString();
    }

    private int indexOf(int codePoint, int from) {
        for (int index = from; index < length; index++) {
            if (codePoints[index] == codePoint) return index;
        }
        return -1;
    }

    private static String render(int codePoint) {
        return new String(Character.toChars(codePoint));
    }

    private static EcmaNode.Predefined predefined(int kind) {
        return switch (kind) {
            case 'd' -> EcmaNode.Predefined.DIGIT;
            case 'D' -> EcmaNode.Predefined.NOT_DIGIT;
            case 's' -> EcmaNode.Predefined.SPACE;
            case 'S' -> EcmaNode.Predefined.NOT_SPACE;
            case 'w' -> EcmaNode.Predefined.WORD;
            default -> EcmaNode.Predefined.NOT_WORD;
        };
    }

    /**
     * The code point of a `f`, `n`, `r`, `t` or `v` escape.
     */
    private static int plainEscape(int kind) {
        return switch (kind) {
            case 'f' -> 0x0C;
            case 'n' -> 0x0A;
            case 'r' -> 0x0D;
            case 't' -> 0x09;
            default -> 0x0B;
        };
    }

    private static boolean isSyntaxCharacter(int codePoint) {
        return SYNTAX_CHARACTERS.indexOf(codePoint) >= 0 || codePoint == '/';
    }

    /**
     * Tells whether a code point starts an {@code ID_Start} name of ECMA-262 2025: a letter, {@code $}, {@code _}, or one of the six code points of
     * Other_ID_Start. The vertical tilde is a letter, but a name refuses it, since it is also a Pattern_Syntax character.
     *
     * <p>
     * The predicate of a Java identifier is close to the one of ECMA-262, but it also admits the identifier ignorable characters, which a name refuses.
     *
     * @param codePoint the code point to test
     * @return whether the code point starts a name
     */
    private static boolean isIdentifierStart(int codePoint) {
        if (codePoint == '$' || codePoint == '_') return true;
        if (codePoint == VERTICAL_TILDE) return false;
        if (contains(OTHER_ID_START, codePoint)) return true;
        return Character.isUnicodeIdentifierStart(codePoint) && !Character.isIdentifierIgnorable(codePoint);
    }

    /**
     * Tells whether a code point continues an {@code ID_Continue} name of ECMA-262 2025: a code point that starts a name, a digit, a mark, a connector
     * punctuation, a zero width non joiner or joiner, or one of the twelve code points of Other_ID_Continue.
     *
     * @param codePoint the code point to test
     * @return whether the code point continues a name
     */
    private static boolean isIdentifierPart(int codePoint) {
        return isIdentifierStart(codePoint) || codePoint == ZERO_WIDTH_NON_JOINER || codePoint == ZERO_WIDTH_JOINER || contains(OTHER_ID_CONTINUE, codePoint)
                || (Character.isUnicodeIdentifierPart(codePoint) && !Character.isIdentifierIgnorable(codePoint));
    }

    private static boolean contains(int[] codePoints, int codePoint) {
        for (int candidate : codePoints) {
            if (candidate == codePoint) return true;
        }
        return false;
    }

    private static boolean isDigit(int codePoint) {
        return codePoint >= '0' && codePoint <= '9';
    }

    private static boolean isAsciiLetter(int codePoint) {
        return (codePoint >= 'a' && codePoint <= 'z') || (codePoint >= 'A' && codePoint <= 'Z');
    }

    private static boolean isHex(int codePoint) {
        return isDigit(codePoint) || (codePoint >= 'a' && codePoint <= 'f') || (codePoint >= 'A' && codePoint <= 'F');
    }

    private static boolean isHex(String text) {
        for (int index = 0; index < text.length(); index++) {
            if (!isHex(text.charAt(index))) return false;
        }
        return true;
    }

    /**
     * The value of a run of decimal digits, saturated at {@link Long#MAX_VALUE}: a count beyond the type is not a syntax error, and the translation refuses it.
     */
    private static long decimal(String digits) {
        long value = 0;
        for (int index = 0; index < digits.length(); index++) {
            final int digit = digits.charAt(index) - '0';
            if (value > (Long.MAX_VALUE - digit) / 10) return Long.MAX_VALUE;
            value = value * 10 + digit;
        }
        return value;
    }

    /**
     * The value of a run of hexadecimal digits, saturated at {@link Long#MAX_VALUE}.
     */
    private static long hexadecimal(String digits) {
        long value = 0;
        for (int index = 0; index < digits.length(); index++) {
            final int digit = Character.digit(digits.charAt(index), 16);
            if (value > (Long.MAX_VALUE - digit) / 16) return Long.MAX_VALUE;
            value = value * 16 + digit;
        }
        return value;
    }

    private static EcmaSyntaxException syntax(String construct, int index, String reason) {
        return new EcmaSyntaxException(construct, index, reason);
    }

    /**
     * The state of one open group: its alternatives, the alternative being read, and what may follow the term it has just read.
     */
    private static final class Frame {

        private final int index;
        private final int bodyIndex;
        private final boolean capturing;
        private final int number;
        private final String name;
        private final EcmaNode.Modifiers modifiers;
        private final EcmaNode.AssertionKind assertion;
        private final List<EcmaNode.Alternative> alternatives = new ArrayList<>();
        private final Set<String> own = new HashSet<>();
        private final Set<String> retired = new HashSet<>();
        private List<EcmaNode> terms = new ArrayList<>();
        private int alternativeStart;
        private boolean quantifiable;
        private boolean lazyAllowed;
        private Names current = Names.EMPTY;
        private Names everything = Names.EMPTY;

        private Frame(int index, int bodyIndex, boolean capturing, int number, String name, EcmaNode.Modifiers modifiers, EcmaNode.AssertionKind assertion) {
            this.index = index;
            this.bodyIndex = bodyIndex;
            this.capturing = capturing;
            this.number = number;
            this.name = name;
            this.modifiers = modifiers;
            this.assertion = assertion;
            this.alternativeStart = bodyIndex;
        }

        /**
         * Records a name that a group of this alternative declares.
         */
        private void addName(String name) {
            own.add(name);
        }

        /**
         * Takes the names a closed group leaves in this alternative: the group matches nothing without them, whatever branch it took, so a name of a branch it
         * does not take still conflicts with one that follows the group.
         */
        private void absorb(Frame body, Set<String> frontier) {
            body.retired.forEach(frontier::add);
            final Names names = body.names();
            current = Names.concat(current, names);
            everything = Names.concat(everything, names);
        }

        /**
         * The names of every alternative of the frame, and of every group it holds.
         */
        private Names names() {
            return Names.concat(Names.of(own), Names.concat(Names.of(retired), everything));
        }

        /**
         * Forgets the names of the alternative this frame has just finished, since a value that takes another branch of the frame matches none of them, and
         * keeps them for the groups that follow: a value that follows the frame can still match a group of a branch the frame abandons.
         */
        private void release(Set<String> frontier) {
            own.forEach(frontier::remove);
            retired.addAll(own);
            own.clear();
            current.forEach(name -> {
                frontier.remove(name);
                retired.add(name);
            });
            everything = Names.concat(everything, current);
            current = Names.EMPTY;
        }
    }

    /**
     * An immutable concatenation of name sets: a group hands every name it holds to its parent in constant time, however deep the pattern nests.
     */
    private static final class Names {

        private static final Names EMPTY = new Names(Set.of(), null, null);

        private final Set<String> names;
        private final Names left;
        private final Names right;

        private Names(Set<String> names, Names left, Names right) {
            this.names = names;
            this.left = left;
            this.right = right;
        }

        private static Names of(Set<String> names) {
            return names.isEmpty() ? EMPTY : new Names(Set.copyOf(names), null, null);
        }

        private static Names concat(Names left, Names right) {
            if (left == EMPTY) return right;
            if (right == EMPTY) return left;
            return new Names(Set.of(), left, right);
        }

        /**
         * Visits every name once, without recursion, since the concatenation of a pattern that nests is as deep as the pattern.
         */
        private void forEach(Consumer<String> action) {
            final Deque<Names> pending = new ArrayDeque<>();
            pending.push(this);
            while (!pending.isEmpty()) {
                final Names names = pending.pop();
                if (names.left != null) {
                    pending.push(names.right);
                    pending.push(names.left);
                }
                names.names.forEach(action);
            }
        }
    }

    /**
     * A group name as it is read.
     *
     * @param text the decoded name
     * @param close the index of the {@code >} that closes it, or -1 when the name is not closed
     */
    private record Name(String text, int close) {
    }

    /**
     * A reference to a group, by its number or by its name, decided once the whole pattern is read.
     *
     * @param index the index of the backslash in the pattern
     * @param source the text of the reference, for the message
     * @param number the number of the group, or 0 when the reference names it
     * @param name the name of the group, or {@code null} when the reference numbers it
     */
    private record Reference(int index, String source, long number, String name) {
    }

    /**
     * A code point escape as it is read.
     *
     * @param codePoint the code point it names
     * @param next the index after the escape
     */
    private record UnicodeEscape(int codePoint, int next) {
    }

    /**
     * One atom of a character class: its element, and the code point it names when it may bound a range.
     *
     * @param index the index of its first code point in the pattern
     * @param element the element of the class
     * @param single the code point it names, or -1 when it is a class escape
     */
    private record ClassAtom(int index, EcmaNode.ClassElement element, int single) {
    }
}
