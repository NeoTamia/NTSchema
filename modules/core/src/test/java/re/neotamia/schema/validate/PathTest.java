package re.neotamia.schema.validate;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The path of a value in the data: the two renderings of the report-format contract, the escaping of a key, and the operations of the java-api contract.
 */
class PathTest {

    @Test
    void comparesAndHashesDeepPathsWithoutWalkingThemEachTime() {
        Path left = Path.root();
        Path right = Path.root();
        for (int level = 0; level < 100_000; level++) {
            left = left.key("c").index(level);
            right = right.key("c").index(level);
        }
        final Path first = left;
        final Path second = right;

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            for (int round = 0; round < 10_000; round++) {
                assertEquals(first.hashCode(), second.hashCode());
            }
        }, "the hash of a path is computed once, when the path is built");
        assertEquals(first.segments().hashCode(), first.hashCode(), "the hash of its segments, as before");
        assertEquals(1, Path.root().hashCode(), "the hash of an empty list");
        assertEquals(first, second, "two deep paths built apart are equal, without a deep recursion");
        assertNotEquals(first, second.key("d"));
        assertNotEquals(first, Path.root().key("c").index(0), "nor are two paths of different lengths");
        assertNotEquals(Path.of("a", "b"), Path.of("a", "c"), "a different last segment");
        assertNotEquals(Path.of("x", "b"), Path.of("y", "b"), "a different first segment");
        assertNotEquals(Path.of(0, 31), Path.of(1, 0), "two paths of one hash are still compared");
    }

    @Test
    void rendersTheRoot() {
        assertEquals("$", Path.root().toString(), "the root, in the default rendering");
        assertEquals("$", Path.root().toNormalizedPath(), "the root, in the normalized rendering");
        assertTrue(Path.root().isRoot());
    }

    @Test
    void rendersTheRowsOfTheContract() {
        assertRendered(Path.root().key("servers").index(2).key("port"), "$.servers[2].port", "$['servers'][2]['port']");
        assertRendered(Path.root().key("view-distance"), "$['view-distance']", "$['view-distance']");
        assertRendered(Path.root().key("a.b").key("port"), "$['a.b'].port", "$['a.b']['port']");
        assertRendered(Path.root().key("a").key("b").key("port"), "$.a.b.port", "$['a']['b']['port']");
        assertRendered(Path.root().key(""), "$['']", "$['']");
        assertRendered(Path.root().key("it's"), "$['it\\'s']", "$['it\\'s']");
        assertRendered(Path.root().key("_x1").key("é"), "$._x1.é", "$['_x1']['é']");
        assertRendered(Path.root().key("Server").key("port"), "$.Server.port", "$['Server']['port']");
        assertRendered(Path.root().key("1st"), "$['1st']", "$['1st']");
    }

    @Test
    void escapesAKeyAsRfc9535Requires() {
        assertRendered(Path.root().key("a\\b"), "$['a\\\\b']", "$['a\\\\b']");
        assertRendered(Path.root().key("a\bb\fc\nd\re\tf"), "$['a\\bb\\fc\\nd\\re\\tf']", "$['a\\bb\\fc\\nd\\re\\tf']");
        assertRendered(Path.root().key("a\u0001b"), "$['a\\u0001b']", "$['a\\u0001b']");
    }

    @Test
    void usesTheBracketFormForTheCharactersOfTheSyntax() {
        assertRendered(Path.root().key("a[0]"), "$['a[0]']", "$['a[0]']");
        assertRendered(Path.root().key("b]"), "$['b]']", "$['b]']");
        assertRendered(Path.root().key("say \"hi\""), "$['say \"hi\"']", "$['say \"hi\"']");
    }

    @Test
    void escapesAnIsolatedSurrogateOfAKey() {
        assertRendered(Path.root().key("\ud800x"), "$['\\ud800x']", "$['\\ud800x']");
        assertRendered(Path.root().key("x\udc00"), "$['x\\udc00']", "$['x\\udc00']");
        assertRendered(Path.root().key("a\ud800b"), "$['a\\ud800b']", "$['a\\ud800b']");
        assertRendered(Path.root().key("\ud83d\ude00"), "$.\ud83d\ude00", "$['\ud83d\ude00']", "a surrogate pair is one character, written as it is");
    }

    @Test
    void namesTheNullSegmentInTheMessage() {
        final IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> Path.of((Object) null), "a null segment");

        assertTrue(failure.getMessage().contains("null"), "the message names it: " + failure.getMessage());
    }

    @Test
    void writesACharacterAboveTheSurrogatesInTheShorthandForm() {
        assertRendered(Path.root().key("\ud83d\ude00"), "$.\ud83d\ude00", "$['\ud83d\ude00']", "an emoji is a name character of U+0080 and above");
    }

    @Test
    void escapesASurrogateThatSitsAtTheEdgeOfAKey() {
        assertRendered(Path.root().key("x\ud800"), "$['x\\ud800']", "$['x\\ud800']", "a high surrogate at the end");
        assertRendered(Path.root().key("\udc00x"), "$['\\udc00x']", "$['\\udc00x']", "a low surrogate at the head");
    }

    @Test
    void buildsAPathFromItsSegments() {
        final Path built = Path.of("servers", 2, "port");
        final Path chained = Path.root().key("servers").index(2).key("port");

        assertEquals(chained, built, "the two ways build the same path");
        assertEquals(chained.hashCode(), built.hashCode(), "the hash code follows the segments");
        assertEquals(List.of(new PathSegment.Key("servers"), new PathSegment.Index(2), new PathSegment.Key("port")), built.segments());
    }

    @Test
    void refusesASegmentThatIsNotAKeyNorAnIndex() {
        assertThrows(NullPointerException.class, () -> new PathSegment.Key(null), "a key needs a name");
        assertThrows(IllegalArgumentException.class, () -> Path.of(1.5), "a decimal is not a segment");
        assertThrows(IllegalArgumentException.class, () -> Path.root().index(-1), "a negative index");
        assertThrows(IllegalArgumentException.class, () -> Path.of("a", true), "a boolean is not a segment");
    }

    @Test
    void exposesTheSegmentsInReadingOrder() {
        final Path path = Path.root().key("a").index(1);

        assertEquals(List.of(new PathSegment.Key("a"), new PathSegment.Index(1)), path.segments());
        assertThrows(UnsupportedOperationException.class, () -> path.segments().clear(), "unmodifiable");
        assertEquals(Path.root().key("a"), path.parent().orElseThrow());
        assertEquals(Optional.empty(), Path.root().parent(), "the root has no parent");
    }

    @Test
    void resolvesARelativePath() {
        final Path base = Path.root().key("a");
        final Path relative = Path.root().key("b").index(0);

        assertEquals(Path.root().key("a").key("b").index(0), base.resolve(relative), "the segments are appended");
        assertEquals(base, base.resolve(Path.root()), "the root does not change the base");
    }

    @Test
    void comparesBySegments() {
        assertEquals(Path.of("a", 1), Path.of("a", 1));
        assertFalse(Path.of("a", 1).equals("not a path"), "a path is not equal to a value of another type");
        assertNotEquals(Path.of("a", 1), Path.of("a", 2));
        assertNotEquals(Path.root(), Path.root().key("a"));
        assertFalse(Path.root().key("a").isRoot());
    }

    private static void assertRendered(Path path, String expected, String expectedNormalized) {
        assertEquals(expected, path.toString(), "default rendering of " + expectedNormalized);
        assertEquals(expectedNormalized, path.toNormalizedPath(), "normalized rendering of " + expectedNormalized);
    }

    private static void assertRendered(Path path, String expected, String expectedNormalized, String label) {
        assertEquals(expected, path.toString(), "default rendering, " + label);
        assertEquals(expectedNormalized, path.toNormalizedPath(), "normalized rendering, " + label);
    }
}
