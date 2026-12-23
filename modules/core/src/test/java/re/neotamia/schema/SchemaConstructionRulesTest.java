package re.neotamia.schema;

import org.junit.jupiter.api.Test;
import re.neotamia.schema.testing.JsonFixtures;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The construction rules of the data model: one case per rule, refused at {@code build()} with an {@link InvalidSchemaException} whose message says why (FR-006
 * and the edge cases of the specification).
 */
class SchemaConstructionRulesTest {

    /**
     * Where the bundled meta-schemas live, the documents a validator of either dialect reads: {@code draft-07/schema.json} and every file of {@code 2020-12/}.
     */
    private static final String META_SCHEMAS = "metaschemas";

    @Test
    void refusesAnInconsistentTextShape() {
        assertRefused(() -> Schemas.string().minLength(-1).build(), "a negative minimum length");
        assertRefused(() -> Schemas.string().maxLength(-1).build(), "a negative maximum length");
        assertRefused(() -> Schemas.string().minLength(5).maxLength(4).build(), "min > max");
        assertRefused(() -> Schemas.string().pattern("[a-").build(), "an invalid pattern");
    }

    @Test
    void refusesAPatternOutsideTheWhitelistAndNamesTheConstruct() {
        final InvalidSchemaException unsupported = assertThrows(InvalidSchemaException.class, () -> Schemas.string().pattern("\\A").build());
        assertTrue(unsupported.getMessage().contains("\\A"), "the message names the construct: " + unsupported);

        final InvalidSchemaException possessive = assertThrows(InvalidSchemaException.class, () -> Schemas.string().pattern("a*+").build());
        assertTrue(possessive.getMessage().contains("+"), "the message names the construct: " + possessive);

        assertEquals("pattern", unsupported.location(), "the location designates the pattern");
    }

    @Test
    void refusesALocalFormatWithAnExplicitPattern() {
        assertRefused(() -> Schemas.string().format(StringFormat.LOCAL_DATE_TIME).pattern("^x$").build(), "a local format and a pattern");
        assertRefused(() -> Schemas.string().pattern("^x$").format(StringFormat.LOCAL_TIME).build(), "a pattern and a local format");
    }

    @Test
    void refusesAnEmptyIntervalOfIntegers() {
        assertRefused(() -> Schemas.integer().minimum(5).exclusiveMaximum(5).build(), "min 5, exclusiveMax 5");
        assertRefused(() -> Schemas.integer().minimum(6).maximum(5).build(), "min 6, max 5");
        assertRefused(() -> Schemas.integer().exclusiveMinimum(5).maximum(5).build(), "exclusiveMin 5, max 5");
        assertRefused(() -> Schemas.integer().exclusiveMinimum(5).exclusiveMaximum(6).build(), "exclusiveMin 5, exclusiveMax 6: no integer between them");
    }

    @Test
    void refusesAnInvalidMultiplierOfAnInteger() {
        assertRefused(() -> Schemas.integer().multipleOf(0).build(), "a multiple of zero");
        assertRefused(() -> Schemas.integer().multipleOf(-3).build(), "a negative multiple");
    }

    @Test
    void refusesAnIntervalThatAnExclusiveBoundLeavesEmpty() {
        assertRefused(() -> Schemas.integer().minimum(5).exclusiveMinimum(5).maximum(5).build(),
                "an exclusive minimum equal to the inclusive one empties 5..5");
        assertRefused(() -> Schemas.integer().minimum(5).maximum(5).exclusiveMaximum(5).build(),
                "an exclusive maximum equal to the inclusive one empties 5..5");
        assertRefused(() -> Schemas.number().minimum(5.0d).exclusiveMinimum(5.0d).maximum(5.0d).build(),
                "an exclusive minimum equal to the inclusive one empties 5..5");
        assertRefused(() -> Schemas.number().minimum(5.0d).maximum(5.0d).exclusiveMaximum(5.0d).build(),
                "an exclusive maximum equal to the inclusive one empties 5..5");
        assertRefused(() -> Schemas.number().exclusiveMinimum(5.0d).exclusiveMaximum(5.0d).build(), "two exclusive bounds that name the same value");
    }

    @Test
    void keepsTheBoundThatWasDeclaredAndTheIntervalThatKeepsACandidate() {
        final IntegerSchema lowerOnly = Schemas.integer().exclusiveMinimum(5).build();
        assertEquals(Optional.of(BigInteger.valueOf(5)), lowerOnly.exclusiveMinimum(), "the exclusive bound");
        assertEquals(Optional.empty(), lowerOnly.minimum(), "it is not an inclusive one");

        final IntegerSchema upperOnly = Schemas.integer().exclusiveMaximum(8).build();
        assertEquals(Optional.of(BigInteger.valueOf(8)), upperOnly.exclusiveMaximum(), "the exclusive bound");

        final IntegerSchema wide = Schemas.integer().exclusiveMinimum(5).exclusiveMaximum(8).build();
        assertEquals(Optional.of(BigInteger.valueOf(5)), wide.exclusiveMinimum(), "5 and 8 leave 6 and 7");
        assertEquals(Optional.of(BigInteger.valueOf(8)), wide.exclusiveMaximum(), "and the interval is kept");

        final IntegerSchema halfOpen = Schemas.integer().exclusiveMinimum(5).maximum(9).build();
        assertEquals(Optional.of(BigInteger.valueOf(9)), halfOpen.maximum(), "an inclusive upper bound");
        assertEquals(Optional.empty(), halfOpen.exclusiveMaximum(), "with no exclusive twin");

        final IntegerSchema closed = Schemas.integer().minimum(1).maximum(3).build();
        assertEquals(Optional.of(BigInteger.ONE), closed.minimum(), "a closed interval is kept as such");
        assertEquals(Optional.of(BigInteger.valueOf(3)), closed.maximum(), "on both sides");

        final IntegerSchema point = Schemas.integer().minimum(5).maximum(5).build();
        assertEquals(Optional.of(BigInteger.valueOf(5)), point.minimum(), "a closed interval of one number");
        assertEquals(Optional.of(BigInteger.valueOf(5)), point.maximum(), "is not empty");

        final NumberSchema decimalPoint = Schemas.number().minimum(5.0d).maximum(5.0d).build();
        assertEquals(Optional.of(new BigDecimal("5.0")), decimalPoint.minimum(), "and neither is its decimal twin");
        assertEquals(Optional.of(new BigDecimal("5.0")), decimalPoint.maximum(), "on both sides");
    }

    @Test
    void refusesTheSameRulesForADecimalShape() {
        assertRefused(() -> Schemas.number().minimum(5.0d).exclusiveMaximum(5.0d).build(), "min 5, exclusiveMax 5");
        assertRefused(() -> Schemas.number().minimum(6.0d).maximum(5.0d).build(), "min 6, max 5");
        assertRefused(() -> Schemas.number().multipleOf(0.0d).build(), "a multiple of zero");
        assertRefused(() -> Schemas.number().multipleOf(-0.5d).build(), "a negative multiple");
        assertRefused(() -> Schemas.number().minimum(Double.NaN).build(), "NaN as a bound");
        assertRefused(() -> Schemas.number().maximum(Double.POSITIVE_INFINITY).build(), "an infinity as a bound");
    }

    @Test
    void letsTheLastCallOfASetterWithdrawTheErrorOfAnEarlierOne() {
        assertEquals(Optional.of(BigDecimal.ONE), Schemas.number().minimum(Double.NaN).minimum(1.0).build().minimum().map(BigDecimal::stripTrailingZeros),
                "a valid double replaces NaN");
        assertEquals(Optional.of(BigDecimal.TWO), Schemas.number().maximum(Double.POSITIVE_INFINITY).maximum(BigDecimal.TWO).build().maximum(),
                "and so does a valid BigDecimal");
        assertEquals(Optional.of(BigDecimal.ZERO), Schemas.number().exclusiveMinimum(Double.NaN).exclusiveMinimum(BigDecimal.ZERO).build().exclusiveMinimum(),
                "an exclusive lower bound");
        assertEquals(Optional.of(BigDecimal.TEN),
                Schemas.number().exclusiveMaximum(Double.NEGATIVE_INFINITY).exclusiveMaximum(BigDecimal.TEN).build().exclusiveMaximum(),
                "an exclusive upper one");
        assertEquals(Optional.of(BigDecimal.ONE), Schemas.number().multipleOf(Double.NaN).multipleOf(BigDecimal.ONE).build().multipleOf(), "a multiple");

        final InvalidSchemaException other = assertThrows(InvalidSchemaException.class,
                () -> Schemas.number().minimum(Double.NaN).maximum(Double.NaN).maximum(1.0).build(), "another setter does not withdraw it");
        assertEquals("minimum", other.location());
        final InvalidSchemaException last = assertThrows(InvalidSchemaException.class, () -> Schemas.number().minimum(1.0).minimum(Double.NaN).build(),
                "a NaN after a valid value is the last call");
        assertEquals("minimum", last.location());
    }

    @Test
    void throwsAFreshExceptionOnEachBuildOfARecordedError() {
        final NumberSchema.Builder builder = Schemas.number().minimum(Double.NaN);

        final InvalidSchemaException first = assertThrows(InvalidSchemaException.class, builder::build);
        final InvalidSchemaException second = assertThrows(InvalidSchemaException.class, builder::build);

        assertNotSame(first, second, "each build() throws its own exception, whose stack trace points at it");
        assertEquals(first.getMessage(), second.getMessage());
        assertEquals(first.location(), second.location());
        assertTrue(Stream.of(second.getStackTrace()).anyMatch(frame -> "build".equals(frame.getMethodName())), "the stack trace goes through build()");
        assertTrue(Stream.of(second.getStackTrace()).noneMatch(frame -> "minimum".equals(frame.getMethodName())), "not through the setter");
    }

    @Test
    void keepsTheErrorOfAPropertyDeclaredAgain() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.object().property("a", Schemas.integer().minimum(2).maximum(1)).property("a", Schemas.integer()).build(),
                "declaring a name again is the duplicate of the contract, not a correction");

        assertEquals("properties.a.minimum", failure.location(), "the first error is the one reported");
    }

    @Test
    void refusesANumberTooLongToWrite() {
        final BigDecimal billionDigits = new BigDecimal("1E+1000000000");
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            assertLocated("minimum", () -> Schemas.number().minimum(billionDigits).build());
            assertLocated("maximum", () -> Schemas.number().maximum(billionDigits).build());
            assertLocated("exclusiveMinimum", () -> Schemas.number().exclusiveMinimum(billionDigits.negate()).build());
            assertLocated("exclusiveMaximum", () -> Schemas.number().exclusiveMaximum(billionDigits).build());
            assertLocated("multipleOf", () -> Schemas.number().multipleOf(billionDigits).build());
            assertLocated("defaultValue", () -> Schemas.any().defaultValue(billionDigits).build());
            assertLocated("defaultValue.limits[]", () -> Schemas.any().defaultValue(Map.of("limits", List.of(billionDigits))).build());
            assertLocated("examples", () -> Schemas.any().examples(billionDigits).build());
            assertLocated("extension.x-max", () -> Schemas.any().extension("x-max", billionDigits).build());
            assertLocated("values", () -> Schemas.enumOf(1, billionDigits).build());
            assertLocated("maximum", () -> Schemas.integer().maximum(BigInteger.ONE.shiftLeft(1_000_000)).build());
        }, "the digits are counted, never materialised");

        final BigInteger tenThousandDigits = BigInteger.TEN.pow(9_999);
        assertEquals(Optional.of(tenThousandDigits), Schemas.integer().maximum(tenThousandDigits).build().maximum(), "10 000 digits are written");
        assertLocated("minimum", () -> Schemas.integer().minimum(BigInteger.TEN.pow(10_000).negate()).build());
        assertEquals(Optional.of(new BigDecimal("1E+9999")), Schemas.number().maximum(new BigDecimal("1E+9999")).build().maximum(),
                "a whole decimal counts its trailing zeros: 1E+9999 has 10 000 digits");
        assertLocated("maximum", () -> Schemas.number().maximum(new BigDecimal("1E+10000")).build());
        assertLocated("minimum", () -> Schemas.number().minimum(new BigDecimal("0." + "3".repeat(10_001))).build());
        assertEquals(Optional.of(new BigDecimal("1E-1000000000")), Schemas.number().minimum(new BigDecimal("1E-1000000000")).build().minimum(),
                "a tiny value has one significant digit, written in scientific notation");
    }

    @Test
    void refusesAnInconsistentEnumeration() {
        assertRefused(() -> Schemas.enumOf().build(), "no value");
        assertRefused(() -> Schemas.enumOf(List.of()).build(), "an empty list of values");
        assertRefused(() -> Schemas.enumOf(1, 1.0d).build(), "two values equal in the sense of JSON");
        assertRefused(() -> Schemas.enumOf(listOf("a", null)).build(), "a null value");
        assertRefused(() -> Schemas.enumOf(Map.of("a", 1)).build(), "a non-scalar value");
        assertRefused(() -> Schemas.enumOf((Object) List.of(1)).build(), "a non-scalar value, in a list");
    }

    @Test
    void refusesAnInconsistentObject() {
        assertRefused(() -> Schemas.object().property("a", Schemas.string()).property("a", Schemas.integer()).build(), "the same property name twice");
        assertRefused(() -> Schemas.object().open().allowExtra("$schema").build(), "an extra name on an open object");
        assertRefused(() -> Schemas.object().additional(Schemas.string().build()).allowExtra("x").build(), "an extra name on a typed object");
        assertRefused(() -> Schemas.object().property("a", Schemas.string()).allowExtra("a").build(), "an extra name that is already a property");
    }

    @Test
    void refusesAnInconsistentContainer() {
        assertRefused(() -> Schemas.list(Schemas.string()).minItems(5).maxItems(4).build(), "minItems > maxItems");
        assertRefused(() -> Schemas.list(Schemas.string()).minItems(-1).build(), "a negative minItems");
        assertRefused(() -> Schemas.list(Schemas.string()).maxItems(-1).build(), "a negative maxItems");
        assertRefused(() -> Schemas.map(Schemas.string()).minEntries(5).maxEntries(4).build(), "minEntries > maxEntries");
        assertRefused(() -> Schemas.map(Schemas.string()).minEntries(-1).build(), "a negative minEntries");
        assertRefused(() -> Schemas.map(Schemas.string()).maxEntries(-1).build(), "a negative maxEntries");
        assertRefused(() -> Schemas.tuple().build(), "a tuple without any item");
    }

    @Test
    void acceptsAnEnumerationOfBooleans() {
        final EnumSchema flags = Schemas.enumOf(true, false).build();
        assertEquals(List.of(true, false), flags.values(), "a boolean is a scalar of the model");
    }

    @Test
    void refusesAnInvalidDefinitionName() {
        assertRefused(() -> Schemas.ref("a/b").build(), "a slash in a definition name");
        assertRefused(() -> Schemas.ref("").build(), "an empty definition name");
        assertRefused(() -> Schemas.ref("a b").build(), "a space in a definition name");
    }

    @Test
    void refusesEveryStandardKeywordOfBothDialectsAsAnExtension() throws IOException, URISyntaxException {
        final List<String> standardKeywords = standardKeywords();
        assertTrue(standardKeywords.containsAll(List.of("required", "const", "prefixItems", "$dynamicRef", "dependencies", "markdownDescription")),
                "the meta-schemas of both dialects were read: " + standardKeywords);

        final List<String> accepted = new ArrayList<>();
        for (String keyword : standardKeywords) {
            try {
                Schemas.string().extension(keyword, 1).build();
                accepted.add(keyword);
            } catch (InvalidSchemaException expected) {
                // the keyword is reserved, as it must be
            }
        }

        assertEquals(List.of(), accepted, "a standard keyword is never written by an extension");
        assertEquals(1, Schemas.string().extension("x-vendor", 1).build().metadata().extensions().size(), "a vendor keyword passes through");
    }

    @Test
    void refusesAnInconsistentExtension() {
        assertRefused(() -> Schemas.string().extension("$foo", 1).build(), "an extension that starts with `$`");
        assertRefused(() -> Schemas.string().extension("type", "string").build(), "a reserved keyword");
        assertRefused(() -> Schemas.string().extension("definitions", Map.of()).build(), "a reserved keyword");
        assertRefused(() -> Schemas.string().extension("x-vendor", new Object()).build(), "a value outside the model");
    }

    @Test
    void refusesAValueOutsideTheModelInTheMetadata() {
        assertRefused(() -> Schemas.string().defaultValue(new Object()).build(), "an arbitrary object");
        assertRefused(() -> Schemas.string().defaultValue(Double.NaN).build(), "NaN");
        assertRefused(() -> Schemas.string().examples(new Object()).build(), "an arbitrary object in the examples");

        final List<Object> cyclic = new ArrayList<>();
        cyclic.add(cyclic);
        assertRefused(() -> Schemas.string().defaultValue(cyclic).build(), "a cyclic value");
        assertRefused(() -> Schemas.string().examples(cyclic).build(), "a cyclic value in the examples");
    }

    @Test
    void keepsTheDeepLocationOfADefaultValueAndSaysItOnce() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> Schemas.string().defaultValue(Map.of("a", new Object())).build());

        assertEquals("defaultValue.a", failure.location(), "the location goes down to the faulty value");
        assertEquals(1, failure.getMessage().split("defaultValue\\.a", -1).length - 1,
                "and it is said once, not repeated by the message: " + failure.getMessage());
    }

    @Test
    void acceptsAConsistentModel() {
        final SchemaDocument document = SchemaDocument.builder()
                .define("Server", Schemas.object().property("host", Schemas.string().minLength(1)).property("port", Schemas.integer().range(1, 65535)))
                .root(Schemas.object().property("servers", Schemas.list(Schemas.ref("Server"))).property("difficulty", Schemas.enumOf("easy", "normal"))
                        .property("ratio", Schemas.number().minimum(new BigDecimal("0.5"))).property("toggles", Schemas.set(Schemas.bool()))
                        .property("pair", Schemas.tuple(Schemas.string().build(), Schemas.integer().build())).property("labels", Schemas.map(Schemas.string()))
                        .property("anything", Schemas.any()).property("nothing", Schemas.nul()).allowExtra("$schema"))
                .build();

        assertTrue(document.definitions().containsKey("Server"));
    }

    /**
     * The keywords of both dialects, read from the bundled meta-schemas so that a refreshed meta-schema with a new keyword turns this test red until the model
     * reserves it: the names of the {@code properties} of every file, the {@code $} keywords the files use themselves ({@code $vocabulary},
     * {@code $dynamicAnchor}…), and the two keywords NTSchema writes itself.
     */
    private static List<String> standardKeywords() throws IOException, URISyntaxException {
        final Path root = Path.of(SchemaConstructionRulesTest.class.getClassLoader().getResource(META_SCHEMAS).toURI());
        final SortedSet<String> keywords = new TreeSet<>(List.of("markdownDescription", "deprecationMessage"));
        final List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            files = walk.filter(file -> file.toString().endsWith(".json")).sorted().toList();
        }
        assertTrue(files.size() >= 2, "both dialects are bundled: " + files);
        for (Path file : files) {
            final Map<String, Object> metaSchema = JsonFixtures.read(META_SCHEMAS + "/" + root.relativize(file).toString().replace(File.separatorChar, '/'));
            metaSchema.keySet().stream().filter(keyword -> keyword.startsWith("$")).forEach(keywords::add);
            if (metaSchema.get("properties") instanceof Map<?, ?> properties) {
                properties.keySet().forEach(keyword -> keywords.add((String) keyword));
            }
        }
        return List.copyOf(keywords);
    }

    private static void assertLocated(String location, Runnable build) {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, build::run, location);
        assertEquals(location, failure.location());
        assertTrue(failure.getMessage().contains("10000 digits"), "the message gives the bound: " + failure.getMessage());
    }

    private static void assertRefused(Runnable build, String reason) {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, build::run, reason);
        assertTrue(failure.getMessage() != null && failure.getMessage().contains(": "), reason + " -> the message says where and why: " + failure.getMessage());
        assertTrue(failure.location() != null && !failure.location().isEmpty(), reason + " -> a location");
    }

    private static List<Object> listOf(Object... values) {
        final List<Object> list = new ArrayList<>();
        for (Object value : values) list.add(value);
        return list;
    }
}
