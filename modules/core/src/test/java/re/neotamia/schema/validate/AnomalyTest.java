package re.neotamia.schema.validate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

/**
 * The anomaly: its fields, its defaults, the copies it returns, and the rendering of the found value (report-format contract "Anomaly" and "Rendering of the
 * found value"; data-model.md {@code Anomaly}).
 */
class AnomalyTest {

    @Test
    void carriesTheFieldsOfTheContract() {
        final Anomaly anomaly = Anomaly.builder(Path.root().key("servers").index(2).key("port"), Category.WRONG_TYPE).expected("integer").found("\"abc\"")
                .build();

        assertEquals(Path.of("servers", 2, "port"), anomaly.path());
        assertEquals(Category.WRONG_TYPE, anomaly.category());
        assertEquals(Severity.ERROR, anomaly.severity(), "the default severity is the one of the category");
        assertEquals("integer", anomaly.expected());
        assertEquals("\"abc\"", anomaly.found());
        assertTrue(!anomaly.message().isEmpty(), "the message is generated when it is not given");
        assertTrue(anomaly.message().contains("integer"), "the generated message recalls the expectation");
    }

    @Test
    void takesTheSeverityOfTheCategoryUnlessItIsGiven() {
        final Anomaly warning = Anomaly.builder(Path.of("port"), Category.DECIMAL_FOR_INTEGER).expected("integer").foundValue(25565.0).build();
        final Anomaly forced = Anomaly.builder(Path.of("port"), Category.DECIMAL_FOR_INTEGER).severity(Severity.ERROR).foundValue(25565.0).build();

        assertEquals(Severity.WARNING, warning.severity(), "the severity of the category");
        assertEquals(Severity.ERROR, forced.severity(), "the severity of the builder wins");
    }

    @Test
    void acceptsAnEmptyExpectedAndAGivenMessage() {
        final Anomaly anomaly = Anomaly.builder(Path.root(), Category.of("test:custom", Severity.WARNING)).expected("").found("\"x\"")
                .message("A check of the integrator.").build();

        assertEquals("", anomaly.expected());
        assertEquals("A check of the integrator.", anomaly.message());
    }

    @Test
    void generatesAMessageOnOneLine() {
        final Anomaly anomaly = Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("a\nb").found("c\r\nd").build();

        assertEquals("Expected a b, found c d.", anomaly.message(), "the line breaks of expected and found become spaces");
        assertEquals("a\nb", anomaly.expected(), "the fields keep their text");
        assertEquals("c\r\nd", anomaly.found());
        assertEquals("Found c d.", Anomaly.builder(Path.root(), Category.WRONG_TYPE).found("c\nd").build().message());
        assertEquals("Unknown key c d.", Anomaly.builder(Path.root(), Category.UNKNOWN_KEY).found("c\nd").build().message());
        assertEquals("ERROR $ [pattern-mismatch] Expected match for a b, found \"x\".\n",
                Validator.of(SchemaDocument.of(Schemas.string().pattern("a\nb").build())).validate("x").format(), "one line per anomaly");
    }

    @Test
    void refusesAReportWithoutPathOrMessage() {
        assertThrows(NullPointerException.class, () -> Anomaly.builder(null, Category.WRONG_TYPE));
        assertThrows(NullPointerException.class, () -> Anomaly.builder(Path.root(), null));
        assertThrows(IllegalArgumentException.class, () -> Anomaly.builder(Path.root(), Category.WRONG_TYPE).found("\"\"").message("").build(),
                "an empty message");
    }

    @Test
    void refusesAnAnomalyWithoutAFoundValue() {
        assertThrows(IllegalStateException.class, () -> Anomaly.builder(Path.root(), Category.WRONG_TYPE).expected("integer").build(),
                "the found value is mandatory in the report format");
    }

    @Test
    void movesTheTargetOfACycleWithThePath() {
        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        final Validator validator = Validator.of(SchemaDocument.of(Schemas.object().property("a", Schemas.list(Schemas.any())).build()));
        final Map<String, Object> data = new LinkedHashMap<>();
        data.put("a", cyclic);

        final Anomaly anomaly = validator.validate(data).prefixed(Path.of("config", 2)).anomalies().getFirst();

        assertEquals("$.config[2].a[0]", anomaly.path().toString());
        assertEquals(Optional.of(Path.of("config", 2, "a")), anomaly.cycleTarget());
        assertEquals("list (cycle to $.config[2].a)", anomaly.found(), "the target moves with the path");
        assertEquals("Expected acyclic value, found list (cycle to $.config[2].a).", anomaly.message(), "and so does the generated message");
        assertEquals(Optional.of(Path.of("config", 2, "a")), anomaly.withSeverity(Severity.WARNING).cycleTarget(), "a copy keeps the target");
    }

    @Test
    void keepsAGivenMessageAndForgetsACycleReplacedByAnotherValue() {
        final Anomaly given = Anomaly.builder(Path.of("b"), Category.CYCLIC_VALUE).expected("acyclic value").foundCycle("object", Path.root())
                .message("A cycle of the integrator.").build();

        final Anomaly moved = given.prefixed(Path.of("x"));

        assertEquals("object (cycle to $.x)", moved.found());
        assertEquals("A cycle of the integrator.", moved.message(), "a given message is the integrator's own");
        final Anomaly replaced = Anomaly.builder(Path.root(), Category.CYCLIC_VALUE).foundCycle("list", Path.of("a")).found("list (1 item)").build();
        assertEquals(Optional.empty(), replaced.cycleTarget(), "a found value set afterwards is no cycle");
        assertEquals("list (1 item)", replaced.prefixed(Path.of("x")).found());
        assertEquals(Optional.empty(), Anomaly.builder(Path.root(), Category.WRONG_TYPE).foundValue(1).build().cycleTarget());
        assertThrows(NullPointerException.class, () -> Anomaly.builder(Path.root(), Category.CYCLIC_VALUE).foundCycle(null, Path.root()));
        assertThrows(NullPointerException.class, () -> Anomaly.builder(Path.root(), Category.CYCLIC_VALUE).foundCycle("list", null));
    }

    @Test
    void returnsACopyOfItself() {
        final Anomaly anomaly = Anomaly.builder(Path.of("a"), Category.WRONG_TYPE).expected("integer").foundValue("abc").build();

        final Anomaly downgraded = anomaly.withSeverity(Severity.WARNING);
        assertEquals(Severity.WARNING, downgraded.severity());
        assertEquals(Severity.ERROR, anomaly.severity(), "the original is not modified");
        assertEquals(anomaly.path(), downgraded.path());
        assertEquals(anomaly.category(), downgraded.category());
        assertEquals(anomaly.expected(), downgraded.expected());
        assertEquals(anomaly.found(), downgraded.found());
        assertEquals(anomaly.message(), downgraded.message());

        final Anomaly moved = anomaly.prefixed(Path.of("servers", 0));
        assertEquals(Path.of("servers", 0, "a"), moved.path());
        assertEquals(Path.of("a"), anomaly.path(), "the original is not modified");
        assertEquals(anomaly.category(), moved.category());
        assertEquals(anomaly.message(), moved.message());
    }

    @Test
    void rendersTheRowsOfTheContract() {
        assertEquals("null", Anomaly.render(null));
        assertEquals("true", Anomaly.render(true));
        assertEquals("false", Anomaly.render(Boolean.FALSE));
        assertEquals("9223372036854775807", Anomaly.render(Long.MAX_VALUE));
        assertEquals("1234567890123456789012", Anomaly.render(new BigInteger("1234567890123456789012")));
        assertEquals("1", Anomaly.render((byte) 1));
        assertEquals("25565.0", Anomaly.render(25565.0));
        assertEquals("1.0E+20", Anomaly.render(1e20));
        assertEquals("0.3", Anomaly.render(0.3f), "a Float goes through Float.toString");
        assertEquals("1.00", Anomaly.render(new BigDecimal("1.00")));
        assertEquals("\"abc\"", Anomaly.render("abc"));
        assertEquals("object (2 entries)", Anomaly.render(mapOf("host", "localhost", "port", 25565)));
        assertEquals("object (0 entries)", Anomaly.render(new LinkedHashMap<>()));
        assertEquals("list (3 items)", Anomaly.render(listOf(1, 2, 3)));
        assertEquals("list (0 items)", Anomaly.render(new ArrayList<>()));
        assertEquals("list (1 item)", Anomaly.render(listOf(1)), "the singular for one item");
        assertEquals("object (1 entry)", Anomaly.render(mapOf("host", "localhost")), "and for one entry");
        assertEquals("<java.time.LocalDate>", Anomaly.render(LocalDate.of(2026, 1, 1)));
        assertEquals("<java.lang.StringBuilder>", Anomaly.render(new StringBuilder()));
    }

    @Test
    void rendersAHugeNumberByItsSize() {
        final BigInteger limit = BigInteger.TEN.pow(64);
        assertEquals("9".repeat(64), Anomaly.render(limit.subtract(BigInteger.ONE)), "64 digits are rendered in full");
        assertEquals("-" + "9".repeat(64), Anomaly.render(limit.subtract(BigInteger.ONE).negate()));
        assertEquals("<integer of 213 bits>", Anomaly.render(limit), "65 digits are not");
        assertEquals("<negative integer of 213 bits>", Anomaly.render(limit.negate()));
        assertEquals("<integer of 300 bits>", Anomaly.render(BigInteger.TWO.pow(299)), "the bit length is enough to tell");
        assertEquals("9.99E+2147483647", Anomaly.render(new BigDecimal(BigInteger.valueOf(999), -2147483645)), "a short unscaled value, whatever its exponent");
        assertEquals("<decimal of 213 bits, scale 3>", Anomaly.render(new BigDecimal(limit, 3)));
        assertEquals("<negative decimal of 213 bits, scale -2>", Anomaly.render(new BigDecimal(limit.negate(), -2)));

        final BigInteger huge = BigInteger.ONE.shiftLeft(1 << 23);
        final String rendered = assertTimeoutPreemptively(Duration.ofSeconds(1), () -> Anomaly.render(huge), "the digits are never written out");
        assertEquals("<integer of 8388609 bits>", rendered);
        final Anomaly anomaly = Anomaly.builder(Path.root(), Category.OUT_OF_RANGE).expected("<= 1").foundValue(huge).build();
        assertEquals("Expected <= 1, found <integer of 8388609 bits>.", anomaly.message());
    }

    @Test
    void rendersANonFiniteNumberWithoutConvertingIt() {
        assertEquals("NaN", Anomaly.render(Double.NaN));
        assertEquals("Infinity", Anomaly.render(Double.POSITIVE_INFINITY));
        assertEquals("-Infinity", Anomaly.render(Double.NEGATIVE_INFINITY));
        assertEquals("NaN", Anomaly.render(Float.NaN));
        assertEquals("Infinity", Anomaly.render(Float.POSITIVE_INFINITY));
        assertEquals("-Infinity", Anomaly.render(Float.NEGATIVE_INFINITY));
    }

    @Test
    void rendersEveryIntegerTypeAndTheNumbersOutsideTheModel() {
        assertEquals("1", Anomaly.render((byte) 1));
        assertEquals("2", Anomaly.render((short) 2));
        assertEquals("3", Anomaly.render(3));
        assertEquals("4", Anomaly.render(4L));
        assertEquals("9223372036854775808", Anomaly.render(new BigInteger("9223372036854775808")));
        assertEquals("<java.util.concurrent.atomic.AtomicInteger>", Anomaly.render(new AtomicInteger(1)),
                "a Number the model does not hold is rendered as its class");
    }

    @Test
    void escapesATextAsJson() {
        assertEquals("\"a\\\"b\"", Anomaly.render("a\"b"));
        assertEquals("\"a\\\\b\"", Anomaly.render("a\\b"));
        assertEquals("\"a\\nb\\tc\"", Anomaly.render("a\nb\tc"));
        assertEquals("\"\\u0001\"", Anomaly.render("\u0001"));
        assertEquals("\"\\ud800\"", Anomaly.render("\ud800"), "an isolated surrogate is escaped");
    }

    @Test
    void truncatesATextBeyondSixtyFourCodePoints() {
        final String sixtyFour = "x".repeat(64);

        assertEquals("\"" + sixtyFour + "\"", Anomaly.render(sixtyFour), "sixty-four code points are not truncated");
        assertEquals("\"" + sixtyFour + "…\"", Anomaly.render(sixtyFour + "y"));
        assertEquals("\"" + "😀".repeat(64) + "…\"", Anomaly.render("😀".repeat(65)), "the truncation counts code points, not UTF-16 units");
        assertEquals("\"" + "😀".repeat(64) + "\"", Anomaly.render("😀".repeat(64)), "sixty-four supplementary characters are not truncated");
    }

    @Test
    void rendersTheFoundValueOfAValue() {
        final Anomaly anomaly = Anomaly.builder(Path.root(), Category.WRONG_TYPE).foundValue(12).build();

        assertEquals("12", anomaly.found());
        assertEquals(Anomaly.render(12), anomaly.found());
    }

    private static Map<String, Object> mapOf(Object... entries) {
        final Map<String, Object> map = new LinkedHashMap<>();
        for (int index = 0; index < entries.length; index += 2) {
            map.put((String) entries[index], entries[index + 1]);
        }
        return map;
    }

    private static List<Object> listOf(Object... items) {
        final List<Object> list = new ArrayList<>();
        for (Object item : items) list.add(item);
        return list;
    }
}
