package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The suggestions of the messages: the closest known value, so that an unknown key or a value outside an enumeration names the one the author probably meant
 * (research.md R12).
 *
 * <p>
 * The rule is the one of R12: a distance of at most two, or an equality ignoring the case; a tie is settled by the order of the candidates, so that the
 * suggestion is deterministic.
 */
class SuggestionsTest {

    @Test
    void suggestsTheClosestName() {
        assertEquals(Optional.of("port"), Suggestions.closest("prot", List.of("host", "port")));
        assertEquals(Optional.of("host"), Suggestions.closest("ost", List.of("host", "port")));
        assertEquals(Optional.of("port"), Suggestions.closest("port", List.of("host", "port")), "the same name");
    }

    @Test
    void suggestsThroughTheCase() {
        assertEquals(Optional.of("hard"), Suggestions.closest("Hard", List.of("easy", "normal", "hard")));
        assertEquals(Optional.of("Hard"), Suggestions.closest("hard", List.of("easy", "normal", "Hard")));
        assertEquals(Optional.of("port"), Suggestions.closest("Port", List.of("host", "port")));
    }

    @Test
    void suggestsNothingBeyondADistanceOfTwo() {
        assertEquals(Optional.empty(), Suggestions.closest("xyz", List.of("host", "port")));
        assertEquals(Optional.empty(), Suggestions.closest("abcdef", List.of("xyzxyz")));
        assertEquals(Optional.empty(), Suggestions.closest("prot", List.of()));
        assertEquals(Optional.empty(), Suggestions.closest("prot", List.of("host")));
    }

    @Test
    void suggestsNothingThatWouldReplaceTheWholeName() {
        assertEquals(Optional.empty(), Suggestions.closest("x", List.of("ab")), "two edits are the whole of \"ab\"");
        assertEquals(Optional.empty(), Suggestions.closest("a", List.of("b")), "one edit is the whole of \"b\"");
        assertEquals(Optional.of("ab"), Suggestions.closest("a", List.of("ab")), "one edit of two characters");
        assertEquals(Optional.of("xyz"), Suggestions.closest("x", List.of("xyz")), "two edits of three characters");
    }

    @Test
    void settlesATieByTheOrderOfTheCandidates() {
        assertEquals(Optional.of("abc"), Suggestions.closest("ab", List.of("abc", "abx")));
        assertEquals(Optional.of("abx"), Suggestions.closest("ab", List.of("abx", "abc")));
    }

    @Test
    void measuresLongNamesWithinTheBandOfTwoEdits() {
        final String name = "a".repeat(100_000);
        final String declared = name.substring(1) + "b";

        assertEquals(Optional.of(declared), assertTimeoutPreemptively(Duration.ofSeconds(5), () -> Suggestions.closest(name, List.of(declared))),
                "two names of 100,000 characters one edit apart: ten billion cells without the band");
        assertEquals(Optional.of("bcdefa"), Suggestions.closest("abcdef", List.of("bcdefa")), "a deletion and an insertion, off the diagonal");
        assertEquals(Optional.of("abcdef"), Suggestions.closest("abcdefgh", List.of("abcdef")), "two deletions at the edge of the band");
        assertEquals(Optional.empty(), Suggestions.closest("abcdef", List.of("xyzdef")), "and nothing beyond it");
    }

    @Test
    void refusesANullArgument() {
        assertThrows(NullPointerException.class, () -> Suggestions.closest(null, List.of("port")));
        assertThrows(NullPointerException.class, () -> Suggestions.closest("prot", null));
    }
}
