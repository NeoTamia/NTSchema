package re.neotamia.schema.internal;

import java.util.Collection;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The closest known value of a name the author mistyped, for the messages of {@code unknown-key} and {@code not-in-enum}.
 *
 * <p>
 * Not an API. The rule is the one of research.md R12: a value is suggested when its Levenshtein distance to the given name is at most two and smaller than the
 * length of the longer of the two, or when it is equal to it while ignoring the case; a value is never suggested beyond that. The relative bound keeps a short
 * name from suggesting a value it shares nothing with: {@code "ab"} for {@code "x"} is two edits, all of {@code "ab"}. A tie is settled by the order of the
 * candidates, which is the order of the model, so that the message is deterministic. The suggestion is only a text of the message, never a field of the
 * contract.
 */
public final class Suggestions {

    /** The greatest Levenshtein distance at which a value is still suggested. */
    private static final int MAX_DISTANCE = 2;

    private Suggestions() {}

    /**
     * The closest candidate, when there is one close enough.
     *
     * @param value the name the author wrote, never {@code null}
     * @param candidates the known names, in the order of the model, never {@code null}
     * @return the suggested name, or an empty {@link Optional} when no candidate is close enough
     */
    public static Optional<String> closest(String value, Collection<String> candidates) {
        Objects.requireNonNull(value, "The name must not be null.");
        Objects.requireNonNull(candidates, "The candidates must not be null.");
        final String folded = value.toLowerCase(Locale.ROOT);
        String closest = null;
        int closestDistance = Integer.MAX_VALUE;
        for (String candidate : candidates) {
            final String foldedCandidate = candidate.toLowerCase(Locale.ROOT);
            final int distance = distance(folded, foldedCandidate);
            if (distance <= MAX_DISTANCE && distance < Math.max(folded.length(), foldedCandidate.length()) && distance < closestDistance) {
                closest = candidate;
                closestDistance = distance;
            }
        }
        return Optional.ofNullable(closest);
    }

    /**
     * The Levenshtein distance of two texts, computed row by row and bounded by {@link #MAX_DISTANCE}: beyond the bound the exact value does not matter, so the
     * computation stops as soon as a row cannot come back under it.
     */
    private static int distance(String left, String right) {
        final int leftLength = left.length();
        final int rightLength = right.length();
        if (Math.abs(leftLength - rightLength) > MAX_DISTANCE) return MAX_DISTANCE + 1;
        int[] previous = new int[rightLength + 1];
        int[] current = new int[rightLength + 1];
        for (int column = 0; column <= rightLength; column++) previous[column] = column;
        for (int row = 1; row <= leftLength; row++) {
            current[0] = row;
            int smallest = current[0];
            for (int column = 1; column <= rightLength; column++) {
                final int substitution = previous[column - 1] + (left.charAt(row - 1) == right.charAt(column - 1) ? 0 : 1);
                current[column] = Math.min(substitution, Math.min(previous[column] + 1, current[column - 1] + 1));
                smallest = Math.min(smallest, current[column]);
            }
            if (smallest > MAX_DISTANCE) return MAX_DISTANCE + 1;
            final int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[rightLength];
    }
}
