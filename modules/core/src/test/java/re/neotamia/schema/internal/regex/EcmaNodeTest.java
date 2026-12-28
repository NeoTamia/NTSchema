package re.neotamia.schema.internal.regex;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * The modifiers that a modifier group writes, {@link EcmaNode.Modifiers}: a group adds and removes some of them, and the scope of its body is what its
 * enclosing scopes keep.
 *
 * <p>
 * The three arguments of {@code applied} are read as bits: 1 is {@code i}, 2 is {@code m} and 4 is {@code s}.
 */
class EcmaNodeTest {

    @ParameterizedTest(name = "enclosing {0}, added {1}, removed {2} gives {3}")
    @CsvSource({
            // nothing is in force, nothing is added, nothing is removed
            "0, 0, 0, 0",
            // an empty scope adds nothing
            "0, 7, 0, 7",
            // an enclosing scope keeps what it holds, a group that adds nothing changes nothing
            "7, 0, 0, 7",
            // a group that adds and removes everything leaves nothing
            "7, 7, 7, 0",
            // what an enclosing scope holds goes away when the group removes it
            "7, 0, 7, 0", "0, 7, 7, 0",
            // a flag the enclosing scope does not hold survives neither from the enclosing scope nor from what the group removes
            "1, 4, 1, 4", "3, 4, 2, 5"})
    void appliesTheModifiersOfEveryScope(int enclosing, int added, int removed, int expected) {
        assertEquals(of(expected), of(enclosing).applied(of(added), of(removed)));
    }

    /**
     * The modifiers of a set of flags.
     *
     * @param flags the flags, 1 for {@code i}, 2 for {@code m} and 4 for {@code s}
     * @return the modifiers
     */
    private static EcmaNode.Modifiers of(int flags) {
        return new EcmaNode.Modifiers((flags & 1) != 0, (flags & 2) != 0, (flags & 4) != 0);
    }
}
