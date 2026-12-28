package re.neotamia.schema.internal.regex;

import java.util.List;

/**
 * A node of the tree of an ECMA-262 2025 pattern in Unicode mode.
 *
 * <p>
 * Not an API. The parser of {@link EcmaParser} builds this tree from research.md R17, and the translator of the patterns walks it to write the
 * {@code java.util.regex} form: the tree carries the meaning of the pattern and the position of every node, so a construct that cannot be translated is
 * reported with its index (FR-031). Every position is an index in code points from the beginning of the pattern, and a surrogate pair counts as one.
 *
 * <p>
 * The tree is immutable. {@link Quantifier#maximum()} is {@link Long#MAX_VALUE} when the quantifier has no upper bound, and the counts are left as ECMA-262
 * writes them: a count that {@code java.util.regex} cannot hold is a refusal of the translation, not a syntax error of the pattern.
 */
public sealed interface EcmaNode {

    /**
     * The index of the first code point of this node in the pattern.
     *
     * @return the index, counted from 0 in code points
     */
    int index();

    /**
     * A {@code Disjunction} of the grammar: one or more alternatives, of which one matches.
     *
     * @param index the index of the node
     * @param alternatives the alternatives, never empty
     */
    record Disjunction(int index, List<Alternative> alternatives) implements EcmaNode {
    }

    /**
     * One {@code Alternative} of a disjunction: a sequence of terms, which may be empty.
     *
     * @param index the index of the node, which is the index of its first term, or of the separator when it is empty
     * @param terms the terms, an assertion or an atom with its quantifier, possibly empty
     */
    record Alternative(int index, List<EcmaNode> terms) implements EcmaNode {
    }

    /**
     * An {@code Atom} of the grammar, with the quantifier that follows it.
     *
     * @param index the index of the atom in the pattern
     * @param atom the atom, never {@code null}
     * @param quantifier the quantifier that follows the atom, or {@code null} when there is none
     */
    record Term(int index, Atom atom, Quantifier quantifier) implements EcmaNode {
    }

    /**
     * A {@code Quantifier} of the grammar: {@code *}, {@code +}, {@code ?}, {@code {n}}, {@code {n,}} or {@code {n,m}}, and its lazy form.
     *
     * @param index the index of its first code point in the pattern
     * @param minimum the minimum number of repetitions
     * @param maximum the maximum number of repetitions, {@link Long#MAX_VALUE} when it has none
     * @param lazy whether the {@code ?} of the lazy form follows the quantifier
     */
    record Quantifier(int index, long minimum, long maximum, boolean lazy) implements EcmaNode {
    }

    /**
     * An atom of the grammar: what a quantifier may follow.
     */
    sealed interface Atom extends EcmaNode permits Literal, Dot, PredefinedClass, PropertyClass, CharacterClass, Group, Backreference {
    }

    /**
     * A {@code PatternCharacter} or a {@code CharacterEscape} that names one code point, such as {@code a}, {@code \x41} or the code point escape.
     *
     * @param index the index of its first code point in the pattern
     * @param codePoint the code point it matches
     */
    record Literal(int index, int codePoint) implements Atom {
    }

    /**
     * The {@code .} atom, which matches any code point but the four line terminators of ECMA-262, or any code point under the {@code s} modifier.
     *
     * @param index the index of the node
     */
    record Dot(int index) implements Atom {
    }

    /**
     * One of the class escapes {@code \d}, {@code \D}, {@code \s}, {@code \S}, {@code \w} and {@code \W}.
     *
     * @param index the index of its first code point in the pattern
     * @param kind the escape
     */
    record PredefinedClass(int index, Predefined kind) implements Atom {
    }

    /**
     * A Unicode property escape, {@code \p{…}} or {@code \P{…}}, which matches the code points that have the property.
     *
     * @param index the index of its first code point in the pattern
     * @param property the property it names
     * @param complemented whether it is the complement, which is the {@code P} form
     */
    record PropertyClass(int index, EcmaProperty property, boolean complemented) implements Atom {
    }

    /**
     * A {@code CharacterClass}: the set of the code points its elements describe, taken as they are or complemented.
     *
     * @param index the index of the opening bracket
     * @param negated whether the class is written with a leading {@code ^}
     * @param elements the elements, in the order of the pattern
     */
    record CharacterClass(int index, boolean negated, List<ClassElement> elements) implements Atom {
    }

    /**
     * A {@code Group}, capturing or not, with the modifiers that its body is read under.
     *
     * @param index the index of the opening parenthesis
     * @param capturing whether the group captures, which numbers it
     * @param number the number of the capture, counted from 1, or 0 when the group does not capture
     * @param name the name of the group, or {@code null} when it has none
     * @param modifiers the effective modifiers of the body, which the enclosing group gives when this one writes none
     * @param body the disjunction of the group
     */
    record Group(int index, boolean capturing, int number, String name, Modifiers modifiers, Disjunction body) implements Atom {
    }

    /**
     * A {@code DecimalEscape} or a {@code \k} escape: the text of a group, by its number or by its name.
     *
     * @param index the index of the backslash
     * @param number the number of the group, or 0 when the reference names it
     * @param name the name of the group, or {@code null} when the reference numbers it
     */
    record Backreference(int index, int number, String name) implements Atom {
    }

    /**
     * An {@code Assertion}: a position, a word boundary, or a lookaround with its body.
     *
     * @param index the index of its first code point in the pattern
     * @param kind the assertion
     * @param body the disjunction of a lookaround, or {@code null} for a position or a boundary
     */
    record Assertion(int index, AssertionKind kind, Disjunction body) implements EcmaNode {
    }

    /**
     * The assertions of ECMA-262: {@code ^}, {@code $}, {@code \b}, {@code \B}, and the four lookarounds.
     */
    enum AssertionKind {

        /** The start of the input, or of a line under the {@code m} modifier. */
        START,

        /** The end of the input, or of a line under the {@code m} modifier. */
        END,

        /** A word boundary. */
        WORD_BOUNDARY,

        /** A position that is not a word boundary. */
        NON_WORD_BOUNDARY,

        /** A positive lookahead. */
        LOOKAHEAD,

        /** A negative lookahead. */
        NEGATIVE_LOOKAHEAD,

        /** A positive lookbehind. */
        LOOKBEHIND,

        /** A negative lookbehind. */
        NEGATIVE_LOOKBEHIND
    }

    /**
     * The class escapes of ECMA-262: the digit, the white space and the word characters, and their complements.
     */
    enum Predefined {

        /** {@code \d}, the ASCII digits in Unicode mode. */
        DIGIT,

        /** {@code \D}, every code point but an ASCII digit. */
        NOT_DIGIT,

        /** {@code \s}, the WhiteSpace and LineTerminator code points. */
        SPACE,

        /** {@code \S}, every code point but a white space one. */
        NOT_SPACE,

        /** {@code \w}, the ASCII word characters in Unicode mode. */
        WORD,

        /** {@code \W}, every code point but an ASCII word character. */
        NOT_WORD
    }

    /**
     * An element of a {@link CharacterClass}.
     */
    sealed interface ClassElement extends EcmaNode permits ClassLiteral, ClassRange, ClassPredefined, ClassProperty {
    }

    /**
     * One code point of a class, written as itself or as an escape.
     *
     * @param index the index of its first code point in the pattern
     * @param codePoint the code point
     */
    record ClassLiteral(int index, int codePoint) implements ClassElement {
    }

    /**
     * An inclusive range of a class, {@code a-z}.
     *
     * @param index the index of the first code point of the first bound in the pattern
     * @param from the first code point of the range
     * @param to the last code point of the range
     */
    record ClassRange(int index, int from, int to) implements ClassElement {
    }

    /**
     * A class escape inside a class, {@code [\d]}.
     *
     * @param index the index of the backslash in the pattern
     * @param kind the escape
     */
    record ClassPredefined(int index, Predefined kind) implements ClassElement {
    }

    /**
     * A Unicode property escape inside a class, {@code [\p{L}]}.
     *
     * @param index the index of the backslash in the pattern
     * @param property the property it names
     * @param complemented whether it is the complement, which is the {@code P} form
     */
    record ClassProperty(int index, EcmaProperty property, boolean complemented) implements ClassElement {
    }

    /**
     * The modifiers a pattern body is read under.
     *
     * <p>
     * A JSON Schema pattern carries no flag: the only way one reaches a pattern is the modifier group of ECMA-262 2025, and the parser stores the modifiers
     * that are in force inside the group, its enclosing groups applied.
     *
     * @param ignoreCase whether {@code i} is in force
     * @param multiline whether {@code m} is in force
     * @param dotAll whether {@code s} is in force
     */
    record Modifiers(boolean ignoreCase, boolean multiline, boolean dotAll) {

        /**
         * The modifiers of a pattern that writes none.
         */
        public static final Modifiers NONE = new Modifiers(false, false, false);

        /**
         * The modifiers in force after this scope adds and removes some.
         *
         * @param added the modifiers the group adds
         * @param removed the modifiers the group removes
         * @return the modifiers of the body of the group
         */
        public Modifiers applied(Modifiers added, Modifiers removed) {
            return new Modifiers((ignoreCase || added.ignoreCase) && !removed.ignoreCase, (multiline || added.multiline) && !removed.multiline,
                    (dotAll || added.dotAll) && !removed.dotAll);
        }
    }
}
