package re.neotamia.schema.internal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The JSON text writer: the escaping, the layout and the rendering of a number, as the contract
 * "JSON text" of the json-schema-output document and research.md R5 and R6 state them.
 */
class JsonTextTest {

    @Test
    void escapesTheTextAsRfc8259Requires() {
        assertEquals("\"\\\"\"", JsonText.quote("\""), "a quote");
        assertEquals("\"\\\\\"", JsonText.quote("\\"), "a reverse solidus");
        assertEquals("\"\\b\\f\\n\\r\\t\"", JsonText.quote("\b\f\n\r\t"), "the short forms");
        assertEquals("\"\\u0001\"", JsonText.quote("\u0001"), "a control character, lowercase hexadecimal");
        assertEquals("\"\\u001f\"", JsonText.quote("\u001f"), "the last control character");
        assertEquals("\"\\ud800\"", JsonText.quote("\ud800"), "an isolated surrogate");
    }

    @Test
    void writesAsIsWhatRfc8259DoesNotRequireToEscape() {
        assertEquals("\"\ud83d\ude00\"", JsonText.quote("\ud83d\ude00"), "a surrogate pair, so an emoji");
        assertEquals("\"/\"", JsonText.quote("/"), "a solidus");
        assertEquals("\"\u007f\"", JsonText.quote("\u007f"), "delete");
        assertEquals("\"\u2028\u2029\"", JsonText.quote("\u2028\u2029"), "the line separators");
        assertEquals("\"é\"", JsonText.quote("é"), "a non-ASCII character");
    }

    @Test
    void writesTheTreeWithTwoSpacesAndAFinalLineBreak() {
        final Map<String, Object> tree = new LinkedHashMap<>();
        tree.put("a", 1);
        tree.put("b", listOf(true, null));
        tree.put("c", new LinkedHashMap<String, Object>());
        tree.put("d", new ArrayList<>());

        final String expected = """
                {
                  "a": 1,
                  "b": [
                    true,
                    null
                  ],
                  "c": {},
                  "d": []
                }
                """;
        assertEquals(expected, JsonText.write(tree));
    }

    @Test
    void writesAWholeNumberInDigits() {
        assertEquals("9223372036854775807", JsonText.number(Long.MAX_VALUE), "the limit of a long");
        assertEquals(
                "1180591620717411303424", JsonText.number(BigInteger.TWO.pow(70)), "a whole number beyond 64 bits");
        assertEquals("25565", JsonText.number(25565.0d), "a whole decimal value, without `.0`");
        assertEquals("1000", JsonText.number(new BigDecimal("1E+3")), "a whole value with an exponent");
        assertEquals(
                "15" + "0".repeat(299),
                JsonText.number(new BigDecimal("1.5E+300")),
                "a whole value of 301 digits stays 301 digits (gap E8)");
    }

    @Test
    void writesANonWholeNumberWithoutTrailingZeros() {
        assertEquals("1.5", JsonText.number(new BigDecimal("1.50")), "the trailing zeros are dropped");
        assertEquals("0.000001", JsonText.number(0.000001d), "a small exponent, in decimal notation");
        assertEquals("1.5E-7", JsonText.number(new BigDecimal("1.5E-7")), "beyond the decimal notation");
        assertEquals(
                "1.23456789012345678901235E+22",
                JsonText.number(new BigDecimal("12345678901234567890123.5")),
                "an exponent above 21 is written in scientific notation");
        assertEquals(
                "1234567890123456789012.5",
                JsonText.number(new BigDecimal("1234567890123456789012.5")),
                "an exponent of 21 stays in decimal notation");
    }

    @Test
    void escapesALowSurrogateThatIsNotPartOfAPair() {
        assertEquals("\"\\udc00\"", JsonText.quote("\udc00"), "a low surrogate at the head of the text");
        assertEquals("\"x\\udc00\"", JsonText.quote("x\udc00"), "and one that no high surrogate introduces");
    }

    @Test
    void refusesAValueOutsideTheGenericTree() {
        assertThrows(IllegalArgumentException.class, () -> JsonText.write(new Object()), "an arbitrary object");

        final Map<Object, Object> nonTextKey = new LinkedHashMap<>();
        nonTextKey.put(1, "a");
        assertThrows(IllegalArgumentException.class, () -> JsonText.write(nonTextKey), "a key that is not a text");
    }

    private static List<Object> listOf(Object... values) {
        final List<Object> list = new ArrayList<>();
        for (Object value : values) list.add(value);
        return list;
    }
}
