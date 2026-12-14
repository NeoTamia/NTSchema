package re.neotamia.schema.internal;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The writer of a generic JSON tree as text, and the rendering of a string and of a number.
 *
 * <p>Not an API. The rules are the ones of {@code contracts/json-schema-output.md} ("JSON text") and of
 * research.md R5 and R6: two-space indentation, {@code ": "} between a key and its value, one entry per line,
 * an empty object and an empty array on one line, {@code \n} everywhere and a final line break.
 *
 * <p>A number is written according to its **value** and not to its Java type: a whole value is written in
 * digits, whatever its exponent ({@code 25565.0} gives {@code 25565}, and a whole value of 301 digits stays
 * 301 digits); a non-whole value is written without trailing zeros, in decimal notation when its decimal
 * exponent falls in [-6, 21], in scientific notation otherwise.
 */
public final class JsonText {

    private static final String INDENT = "  ";

    private JsonText() {}

    /**
     * Writes a generic JSON tree as indented JSON text.
     *
     * @param value the tree: {@link Map} with text keys, {@link List}, {@link String}, {@link Number},
     *     {@link Boolean} or {@code null}
     * @return the text, with a final line break
     */
    public static String write(Object value) {
        final StringBuilder out = new StringBuilder();
        try {
            write(value, out);
        } catch (IOException e) {
            // A StringBuilder never throws on append.
            throw new IllegalStateException("A StringBuilder cannot fail to append.", e);
        }
        return out.toString();
    }

    /**
     * Writes a generic JSON tree as indented JSON text.
     *
     * @param value the tree: {@link Map} with text keys, {@link List}, {@link String}, {@link Number},
     *     {@link Boolean} or {@code null}
     * @param out the destination
     * @throws IOException if the destination fails
     */
    public static void write(Object value, Appendable out) throws IOException {
        write(value, out, 0);
        out.append('\n');
    }

    private static void write(Object value, Appendable out, int depth) throws IOException {
        if (value instanceof Map<?, ?> map) {
            writeObject(map, out, depth);
        } else if (value instanceof List<?> list) {
            writeArray(list, out, depth);
        } else if (value instanceof String text) {
            out.append(quote(text));
        } else if (value instanceof Number number) {
            out.append(number(number));
        } else if (value instanceof Boolean flag) {
            out.append(flag.booleanValue() ? "true" : "false");
        } else if (value == null) {
            out.append("null");
        } else {
            throw new IllegalArgumentException(
                    "Not a generic JSON value: " + value.getClass().getName());
        }
    }

    private static void writeObject(Map<?, ?> map, Appendable out, int depth) throws IOException {
        if (map.isEmpty()) {
            out.append("{}");
            return;
        }
        out.append("{\n");
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!(entry.getKey() instanceof String key)) {
                throw new IllegalArgumentException(
                        "Not a text key: " + entry.getKey().getClass().getName());
            }
            if (!first) out.append(",\n");
            first = false;
            indent(out, depth + 1);
            out.append(quote(key)).append(": ");
            write(entry.getValue(), out, depth + 1);
        }
        out.append('\n');
        indent(out, depth);
        out.append('}');
    }

    private static void writeArray(List<?> list, Appendable out, int depth) throws IOException {
        if (list.isEmpty()) {
            out.append("[]");
            return;
        }
        out.append("[\n");
        for (int index = 0; index < list.size(); index++) {
            if (index > 0) out.append(",\n");
            indent(out, depth + 1);
            write(list.get(index), out, depth + 1);
        }
        out.append('\n');
        indent(out, depth);
        out.append(']');
    }

    private static void indent(Appendable out, int depth) throws IOException {
        for (int level = 0; level < depth; level++) out.append(INDENT);
    }

    /**
     * Renders a text as a JSON string literal, with the escaping of RFC 8259.
     *
     * @param text the text, never {@code null}
     * @return the literal, quotes included
     */
    public static String quote(String text) {
        final StringBuilder out = new StringBuilder(text.length() + 2);
        out.append('"');
        for (int index = 0; index < text.length(); index++) {
            final char character = text.charAt(index);
            switch (character) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (character < 0x20) {
                        appendUnicodeEscape(out, character);
                    } else if (Character.isSurrogate(character) && !isPartOfPair(text, index)) {
                        appendUnicodeEscape(out, character);
                    } else {
                        out.append(character);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    private static boolean isPartOfPair(String text, int index) {
        final char character = text.charAt(index);
        if (Character.isHighSurrogate(character)) {
            return index + 1 < text.length() && Character.isLowSurrogate(text.charAt(index + 1));
        }
        return index > 0 && Character.isHighSurrogate(text.charAt(index - 1));
    }

    private static void appendUnicodeEscape(StringBuilder out, char character) {
        out.append("\\u");
        final String hex = Integer.toHexString(character);
        for (int pad = hex.length(); pad < 4; pad++) out.append('0');
        out.append(hex);
    }

    /**
     * Renders a number according to its value.
     *
     * @param value the number, never {@code null} and never {@code NaN} nor infinite
     * @return the JSON number, in digits for a whole value
     */
    public static String number(Number value) {
        final BigDecimal exact = JsonValues.toBigDecimal(value);
        final BigDecimal stripped = exact.stripTrailingZeros();
        if (stripped.scale() <= 0) {
            return stripped.toBigIntegerExact().toString();
        }
        final int exponent = stripped.precision() - stripped.scale() - 1;
        if (exponent >= -6 && exponent <= 21) {
            return stripped.toPlainString();
        }
        if (exponent > 21) {
            // java.util.regex and BigDecimal both keep the plain form here; the contract does not.
            return stripped.movePointLeft(exponent).toPlainString() + "E+" + exponent;
        }
        return stripped.toString();
    }
}
