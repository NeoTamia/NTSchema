package re.neotamia.schema;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The logic of a shape: the shapes its value must match all of ({@code allOf}), at least one of ({@code anyOf}), exactly one of ({@code oneOf}), must not match
 * ({@code not}), and the condition {@code if} / {@code then} / {@code else} (research.md R2, FR-003).
 *
 * <p>
 * Every shape carries one, empty by default and refused on a reference. Each part is kept and written even without the others: a condition alone, and a
 * {@code then} or an {@code otherwise} without a condition, have no effect on the verdict, as JSON Schema states. Immutable, like the shapes it holds.
 */
public final class Logic {

    private static final Logic EMPTY = new Logic(List.of(), List.of(), List.of(), null, null, null, null);

    private final List<Schema> allOf;
    private final List<Schema> anyOf;
    private final List<Schema> oneOf;
    private final Optional<Schema> not;
    private final Optional<Schema> condition;
    private final Optional<Schema> then;
    private final Optional<Schema> otherwise;

    private Logic(List<Schema> allOf, List<Schema> anyOf, List<Schema> oneOf, Schema not, Schema condition, Schema then, Schema otherwise) {
        this.allOf = List.copyOf(allOf);
        this.anyOf = List.copyOf(anyOf);
        this.oneOf = List.copyOf(oneOf);
        this.not = Optional.ofNullable(not);
        this.condition = Optional.ofNullable(condition);
        this.then = Optional.ofNullable(then);
        this.otherwise = Optional.ofNullable(otherwise);
    }

    /**
     * The logic of a shape that has none.
     *
     * @return the empty logic
     */
    public static Logic empty() {
        return EMPTY;
    }

    /**
     * A logic of the given parts, empty ones included, for the builders.
     *
     * @return the logic, the empty one when every part is empty
     */
    static Logic of(List<Schema> allOf, List<Schema> anyOf, List<Schema> oneOf, Schema not, Schema condition, Schema then, Schema otherwise) {
        if (allOf.isEmpty() && anyOf.isEmpty() && oneOf.isEmpty() && not == null && condition == null && then == null && otherwise == null) return EMPTY;
        return new Logic(allOf, anyOf, oneOf, not, condition, then, otherwise);
    }

    /**
     * The shapes the value must all match, written {@code allOf}.
     *
     * @return an unmodifiable list, in the order of the calls
     */
    public List<Schema> allOf() {
        return allOf;
    }

    /**
     * The shapes the value must match at least one of, written {@code anyOf}.
     *
     * @return an unmodifiable list, in the order of the calls
     */
    public List<Schema> anyOf() {
        return anyOf;
    }

    /**
     * The shapes the value must match exactly one of, written {@code oneOf}.
     *
     * @return an unmodifiable list, in the order of the calls
     */
    public List<Schema> oneOf() {
        return oneOf;
    }

    /**
     * The shape the value must not match, written {@code not}.
     *
     * @return the shape, or an empty {@link Optional}
     */
    public Optional<Schema> not() {
        return not;
    }

    /**
     * The condition, written {@code if}: never reported, it decides which of {@link #then()} and {@link #otherwise()} applies.
     *
     * @return the shape, or an empty {@link Optional}
     */
    public Optional<Schema> condition() {
        return condition;
    }

    /**
     * The shape that applies when the value matches the condition, written {@code then}.
     *
     * @return the shape, or an empty {@link Optional}
     */
    public Optional<Schema> then() {
        return then;
    }

    /**
     * The shape that applies when the value does not match the condition, written {@code else}.
     *
     * @return the shape, or an empty {@link Optional}
     */
    public Optional<Schema> otherwise() {
        return otherwise;
    }

    /**
     * Tells whether the logic has no part at all.
     *
     * @return {@code true} for the logic of a shape that has none
     */
    public boolean isEmpty() {
        return this == EMPTY;
    }

    /**
     * The first keyword the logic writes, for the refusal of a shape that cannot carry logic.
     *
     * @return {@code allOf}, {@code anyOf}, {@code oneOf}, {@code not}, {@code if}, {@code then} or {@code else}; {@code null} for the empty logic
     */
    String firstKeyword() {
        if (!allOf.isEmpty()) return "allOf";
        if (!anyOf.isEmpty()) return "anyOf";
        if (!oneOf.isEmpty()) return "oneOf";
        if (not.isPresent()) return "not";
        if (condition.isPresent()) return "if";
        if (then.isPresent()) return "then";
        return otherwise.isPresent() ? "else" : null;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Logic that)) return false;
        return allOf.equals(that.allOf) && anyOf.equals(that.anyOf) && oneOf.equals(that.oneOf) && not.equals(that.not) && condition.equals(that.condition)
                && then.equals(that.then) && otherwise.equals(that.otherwise);
    }

    @Override
    public int hashCode() {
        return Objects.hash(allOf, anyOf, oneOf, not, condition, then, otherwise);
    }

    /**
     * The parts the logic holds, without the shapes: {@code Logic{allOf=2, not, if}}.
     *
     * @return the text
     */
    @Override
    public String toString() {
        final List<String> parts = new ArrayList<>();
        if (!allOf.isEmpty()) parts.add("allOf=" + allOf.size());
        if (!anyOf.isEmpty()) parts.add("anyOf=" + anyOf.size());
        if (!oneOf.isEmpty()) parts.add("oneOf=" + oneOf.size());
        not.ifPresent(shape -> parts.add("not"));
        condition.ifPresent(shape -> parts.add("if"));
        then.ifPresent(shape -> parts.add("then"));
        otherwise.ifPresent(shape -> parts.add("else"));
        return "Logic{" + String.join(", ", parts) + '}';
    }
}
