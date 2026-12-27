package re.neotamia.schema.validate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The path of a value in the validated data: a sequence of keys and indices, from the root to the value.
 *
 * <p>
 * A path is immutable and shared: {@link #key(String)} and {@link #index(int)} create a child in constant time, which is what makes a report on deeply nested
 * data cheap. The default rendering is an <a href="https://www.rfc-editor.org/rfc/rfc9535">RFC 9535</a> JSONPath expression in the shorthand form
 * ({@code $.servers[2].port}, {@code $['view-distance']}, {@code $['a.b'].port}, {@code $['']}); {@link #toNormalizedPath()} gives the normalized form, where
 * every key is bracketed ({@code $['servers'][2]['port']}).
 *
 * <p>
 * A key is written in the dotted form only when it follows the {@code member-name-shorthand} of RFC 9535: a first character that is a letter, {@code _} or a
 * character of U+0080 and above outside the surrogates, then the same characters or digits. Any other key uses the bracket form, which removes any ambiguity
 * between {@code $['a.b']} (one key named {@code a.b}) and {@code $.a.b} (three keys).
 *
 * <p>
 * A key that holds an isolated surrogate (a code unit of U+D800-U+DFFF without its pair) is written with that escape, {@code $['\ud800x']}: RFC 9535 has no
 * valid selector for such a key, so the rendering is a diagnostic form, but a lone surrogate is never written raw.
 */
public final class Path {

    private static final Path ROOT = new Path(null, null);

    private final PathSegment segment;
    private final Path parent;
    /** The hash of {@link #segments()}, computed once: a path may be compared and hashed many times, and be a hundred thousand segments deep. */
    private final int hash;
    /** The number of segments. */
    private final int depth;

    private Path(PathSegment segment, Path parent) {
        this.segment = segment;
        this.parent = parent;
        this.depth = parent == null ? 0 : parent.depth + 1;
        // The hash of a list, segment by segment from the root: 31 * hash(parent) + hash(segment), 1 for the root.
        this.hash = parent == null ? 1 : 31 * parent.hash + segment.hashCode();
    }

    /**
     * The path of the root value.
     *
     * @return the root path, rendered {@code $}
     */
    public static Path root() {
        return ROOT;
    }

    /**
     * Builds a path from its segments.
     *
     * @param segments a {@link String} for a key and an {@link Integer} for an index
     * @return the path of those segments, from the root
     * @throws IllegalArgumentException if a segment is neither a {@link String} nor an {@link Integer}
     */
    public static Path of(Object... segments) {
        Path path = ROOT;
        for (Object segment : segments) {
            switch (segment) {
                case String name -> path = path.key(name);
                case Integer index -> path = path.index(index);
                case null, default -> throw new IllegalArgumentException(
                        "A segment is a String (a key) or an Integer (an index), found " + (segment == null ? "null" : segment.getClass().getName()) + ".");
            }
        }
        return path;
    }

    /**
     * The path of the value under the given key of this value.
     *
     * @param name the name of the key, never {@code null}
     * @return the child path, in constant time
     */
    public Path key(String name) {
        return new Path(new PathSegment.Key(Objects.requireNonNull(name, "The name of a key must not be null.")), this);
    }

    /**
     * The path of the item at the given index of this value.
     *
     * @param index the index, zero or more
     * @return the child path, in constant time
     * @throws IllegalArgumentException if the index is negative
     */
    public Path index(int index) {
        return new Path(new PathSegment.Index(index), this);
    }

    /**
     * Appends a relative path to this one.
     *
     * @param relative the path to append, the root appending nothing
     * @return the path of this value followed by the segments of {@code relative}
     */
    public Path resolve(Path relative) {
        Path path = this;
        for (PathSegment segment : relative.segments()) {
            path = path.append(segment);
        }
        return path;
    }

    private Path append(PathSegment segment) {
        return new Path(segment, this);
    }

    /**
     * This path moved under a base path, the paths already moved by the same operation reused: the paths of a report share their prefixes, and so do the moved
     * ones, so moving every path of a report costs one step per distinct segment instead of one per segment of each path.
     *
     * @param base the path to prepend
     * @param moved the paths already moved under the same base, completed by this call
     * @return {@code base.resolve(this)}
     */
    Path movedUnder(Path base, Map<Path, Path> moved) {
        final Deque<Path> pending = new ArrayDeque<>();
        Path current = this;
        Path known = current == ROOT ? base : moved.get(current);
        while (known == null) {
            pending.push(current);
            current = current.parent;
            known = current == ROOT ? base : moved.get(current);
        }
        Path result = known;
        while (!pending.isEmpty()) {
            final Path next = pending.pop();
            result = result.append(next.segment);
            moved.put(next, result);
        }
        return result;
    }

    /**
     * The path of the value that contains this one.
     *
     * @return the parent, or an empty {@link Optional} for the root
     */
    public Optional<Path> parent() {
        return isRoot() ? Optional.empty() : Optional.of(parent);
    }

    /**
     * The segments of the path, from the root to the value.
     *
     * @return an unmodifiable list of the segments
     */
    public List<PathSegment> segments() {
        final List<PathSegment> segments = new ArrayList<>();
        for (Path current = this; !current.isRoot(); current = current.parent) {
            segments.add(current.segment);
        }
        Collections.reverse(segments);
        return Collections.unmodifiableList(segments);
    }

    /**
     * Tells whether this path designates the root value.
     *
     * @return {@code true} for {@link #root()}
     */
    public boolean isRoot() {
        return segment == null;
    }

    /**
     * The default rendering: an RFC 9535 JSONPath expression in the shorthand form when it is allowed.
     *
     * @return the path, for example {@code $.servers[2].port} or {@code $['a.b'].port}
     */
    @Override
    public String toString() {
        final StringBuilder out = new StringBuilder("$");
        for (PathSegment current : segments()) {
            if (current instanceof PathSegment.Index(int index1)) {
                out.append('[').append(index1).append(']');
            } else {
                out.append(shorthand((PathSegment.Key) current));
            }
        }
        return out.toString();
    }

    /**
     * The rendering of a key, dotted when RFC 9535 allows the shorthand, in brackets otherwise.
     */
    private static String shorthand(PathSegment.Key key) {
        if (isShorthand(key.name())) return "." + key.name();
        return "['" + escape(key.name()) + "']";
    }

    /**
     * The normalized rendering of RFC 9535: every key in brackets, every index between brackets.
     *
     * @return the path, for example {@code $['servers'][2]['port']}
     */
    public String toNormalizedPath() {
        final StringBuilder out = new StringBuilder("$");
        for (PathSegment current : segments()) {
            if (current instanceof PathSegment.Index(int index1)) {
                out.append('[').append(index1).append(']');
            } else {
                final PathSegment.Key key = (PathSegment.Key) current;
                out.append("['").append(escape(key.name())).append("']");
            }
        }
        return out.toString();
    }

    private static boolean isShorthand(String name) {
        if (name.isEmpty()) return false;
        int index = 0;
        while (index < name.length()) {
            final int codePoint = name.codePointAt(index);
            final boolean first = index == 0;
            if (!isNameCharacter(codePoint) && !(!first && codePoint >= '0' && codePoint <= '9')) {
                return false;
            }
            index += Character.charCount(codePoint);
        }
        return true;
    }

    private static boolean isNameCharacter(int codePoint) {
        if (codePoint >= 'A' && codePoint <= 'Z') return true;
        if (codePoint >= 'a' && codePoint <= 'z') return true;
        if (codePoint == '_') return true;
        if (codePoint >= 0xD800 && codePoint <= 0xDFFF) return false;
        return codePoint >= 0x80;
    }

    private static String escape(String name) {
        final StringBuilder out = new StringBuilder(name.length());
        for (int index = 0; index < name.length(); index++) {
            final char character = name.charAt(index);
            switch (character) {
                case '\'' -> out.append("\\'");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (character < 0x20 || isIsolatedSurrogate(name, index)) {
                        appendUnicodeEscape(out, character);
                    } else {
                        out.append(character);
                    }
                }
            }
        }
        return out.toString();
    }

    private static boolean isIsolatedSurrogate(String name, int index) {
        final char character = name.charAt(index);
        if (Character.isHighSurrogate(character)) {
            return index + 1 >= name.length() || !Character.isLowSurrogate(name.charAt(index + 1));
        }
        if (Character.isLowSurrogate(character)) {
            return index == 0 || !Character.isHighSurrogate(name.charAt(index - 1));
        }
        return false;
    }

    private static void appendUnicodeEscape(StringBuilder out, char character) {
        out.append("\\u");
        final String hex = Integer.toHexString(character);
        out.repeat("0", 4 - hex.length());
        out.append(hex);
    }

    /**
     * Compares the segments of two paths, from the value up: the walk stops where the two paths share their parent, so two children of one path compare in
     * constant time, and it never recurses.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof Path path) || depth != path.depth || hash != path.hash) return false;
        Path left = this;
        Path right = path;
        // Of one length, the two walks reach the root together, and the root is one instance.
        while (left != right) {
            if (!left.segment.equals(right.segment)) return false;
            left = left.parent;
            right = right.parent;
        }
        return true;
    }

    /**
     * The hash of the segments of the path, as {@code segments().hashCode()} gives it.
     *
     * @return the hash, computed when the path was built
     */
    @Override
    public int hashCode() {
        return hash;
    }
}
