package re.neotamia.schema.internal;

import java.util.Arrays;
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
     *
     * <p>
     * Only the band of the cells at most {@link #MAX_DISTANCE} away from the diagonal is computed: a cell farther away is at least its distance to the
     * diagonal, so beyond the bound, and two names of a hundred thousand characters cost a few hundred thousand cells instead of ten billion. A cell outside
     * the band reads as {@code MAX_DISTANCE + 1}.
     */
    private static int distance(String left, String right) {
        final int leftLength = left.length();
        final int rightLength = right.length();
        final int beyond = MAX_DISTANCE + 1;
        if (Math.abs(leftLength - rightLength) > MAX_DISTANCE) return beyond;
        int[] previous = new int[rightLength + 1];
        int[] current = new int[rightLength + 1];
        Arrays.fill(previous, beyond);
        Arrays.fill(current, beyond);
        for (int column = 0; column <= Math.min(rightLength, MAX_DISTANCE); column++) previous[column] = column;
        for (int row = 1; row <= leftLength; row++) {
            final int low = Math.max(1, row - MAX_DISTANCE);
            final int high = Math.min(rightLength, row + MAX_DISTANCE);
            // The cell left of the band: the first column on the first rows, outside the band afterwards. The
            // cell right of the band in the previous row was never written, so it still reads as beyond.
            current[low - 1] = low == 1 ? row : beyond;
            int smallest = current[low - 1];
            for (int column = low; column <= high; column++) {
                final int substitution = previous[column - 1] + (left.charAt(row - 1) == right.charAt(column - 1) ? 0 : 1);
                current[column] = Math.min(substitution, Math.min(previous[column] + 1, current[column - 1] + 1));
                smallest = Math.min(smallest, current[column]);
            }
            if (smallest > MAX_DISTANCE) return beyond;
            final int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[rightLength];
    }
}
