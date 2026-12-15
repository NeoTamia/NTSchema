package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The construction rules of the data model: one case per rule, refused at {@code build()} with an
 * {@link InvalidSchemaException} whose message says why (FR-006 and the edge cases of the specification).
 */
class SchemaConstructionRulesTest {

    /**
     * The keywords of both dialects: every name of the {@code properties} of the bundled meta-schemas, which
     * are the documents a validator of either dialect reads.
     */
    private static final List<String> STANDARD_KEYWORDS = List.of(
            "additionalItems",
            "additionalProperties",
            "allOf",
            "anyOf",
            "const",
            "contains",
            "contentEncoding",
            "contentMediaType",
            "contentSchema",
            "default",
            "definitions",
            "dependencies",
            "dependentRequired",
            "dependentSchemas",
            "deprecated",
            "description",
            "else",
            "enum",
            "examples",
            "exclusiveMaximum",
            "exclusiveMinimum",
            "format",
            "if",
            "items",
            "maxContains",
            "maxItems",
            "maxLength",
            "maxProperties",
            "maximum",
            "minContains",
            "minItems",
            "minLength",
            "minProperties",
            "minimum",
            "multipleOf",
            "not",
            "oneOf",
            "pattern",
            "patternProperties",
            "prefixItems",
            "properties",
            "propertyNames",
            "readOnly",
            "required",
            "then",
            "title",
            "type",
            "unevaluatedItems",
            "unevaluatedProperties",
            "uniqueItems",
            "writeOnly");

    @Test
    void refusesAnInconsistentTextShape() {
        assertRefused(() -> Schemas.string().minLength(-1).build(), "a negative minimum length");
        assertRefused(() -> Schemas.string().maxLength(-1).build(), "a negative maximum length");
        assertRefused(() -> Schemas.string().minLength(5).maxLength(4).build(), "min > max");
        assertRefused(() -> Schemas.string().pattern("[a-").build(), "an invalid pattern");
    }

    @Test
    void refusesAPatternOutsideTheWhitelistAndNamesTheConstruct() {
        final InvalidSchemaException unsupported = assertThrows(
                InvalidSchemaException.class,
                () -> Schemas.string().pattern("\\A").build());
        assertTrue(unsupported.getMessage().contains("\\A"), "the message names the construct: " + unsupported);

        final InvalidSchemaException possessive = assertThrows(
                InvalidSchemaException.class,
                () -> Schemas.string().pattern("a*+").build());
        assertTrue(possessive.getMessage().contains("+"), "the message names the construct: " + possessive);

        assertEquals("pattern", unsupported.location(), "the location designates the pattern");
    }

    @Test
    void refusesALocalFormatWithAnExplicitPattern() {
        assertRefused(
                () -> Schemas.string()
                        .format(StringFormat.LOCAL_DATE_TIME)
                        .pattern("^x$")
                        .build(),
                "a local format and a pattern");
        assertRefused(
                () -> Schemas.string()
                        .pattern("^x$")
                        .format(StringFormat.LOCAL_TIME)
                        .build(),
                "a pattern and a local format");
    }

    @Test
    void refusesAnEmptyIntervalOfIntegers() {
        assertRefused(() -> Schemas.integer().minimum(5).exclusiveMaximum(5).build(), "min 5, exclusiveMax 5");
        assertRefused(() -> Schemas.integer().minimum(6).maximum(5).build(), "min 6, max 5");
        assertRefused(() -> Schemas.integer().exclusiveMinimum(5).maximum(5).build(), "exclusiveMin 5, max 5");
        assertRefused(
                () -> Schemas.integer().exclusiveMinimum(5).exclusiveMaximum(6).build(),
                "exclusiveMin 5, exclusiveMax 6: no integer between them");
    }

    @Test
    void refusesAnInvalidMultiplierOfAnInteger() {
        assertRefused(() -> Schemas.integer().multipleOf(0).build(), "a multiple of zero");
        assertRefused(() -> Schemas.integer().multipleOf(-3).build(), "a negative multiple");
    }

    @Test
    void refusesAnIntervalThatAnExclusiveBoundLeavesEmpty() {
        assertRefused(
                () -> Schemas.integer()
                        .minimum(5)
                        .exclusiveMinimum(5)
                        .maximum(5)
                        .build(),
                "an exclusive minimum equal to the inclusive one empties 5..5");
        assertRefused(
                () -> Schemas.integer()
                        .minimum(5)
                        .maximum(5)
                        .exclusiveMaximum(5)
                        .build(),
                "an exclusive maximum equal to the inclusive one empties 5..5");
        assertRefused(
                () -> Schemas.number()
                        .minimum(5.0d)
                        .exclusiveMinimum(5.0d)
                        .maximum(5.0d)
                        .build(),
                "an exclusive minimum equal to the inclusive one empties 5..5");
        assertRefused(
                () -> Schemas.number()
                        .minimum(5.0d)
                        .maximum(5.0d)
                        .exclusiveMaximum(5.0d)
                        .build(),
                "an exclusive maximum equal to the inclusive one empties 5..5");
        assertRefused(
                () -> Schemas.number()
                        .exclusiveMinimum(5.0d)
                        .exclusiveMaximum(5.0d)
                        .build(),
                "two exclusive bounds that name the same value");
    }

    @Test
    void keepsTheBoundThatWasDeclaredAndTheIntervalThatKeepsACandidate() {
        final IntegerSchema lowerOnly = Schemas.integer().exclusiveMinimum(5).build();
        assertEquals(Optional.of(BigInteger.valueOf(5)), lowerOnly.exclusiveMinimum(), "the exclusive bound");
        assertEquals(Optional.empty(), lowerOnly.minimum(), "it is not an inclusive one");

        final IntegerSchema upperOnly = Schemas.integer().exclusiveMaximum(8).build();
        assertEquals(Optional.of(BigInteger.valueOf(8)), upperOnly.exclusiveMaximum(), "the exclusive bound");

        final IntegerSchema wide =
                Schemas.integer().exclusiveMinimum(5).exclusiveMaximum(8).build();
        assertEquals(Optional.of(BigInteger.valueOf(5)), wide.exclusiveMinimum(), "5 and 8 leave 6 and 7");
        assertEquals(Optional.of(BigInteger.valueOf(8)), wide.exclusiveMaximum(), "and the interval is kept");

        final IntegerSchema halfOpen =
                Schemas.integer().exclusiveMinimum(5).maximum(9).build();
        assertEquals(Optional.of(BigInteger.valueOf(9)), halfOpen.maximum(), "an inclusive upper bound");
        assertEquals(Optional.empty(), halfOpen.exclusiveMaximum(), "with no exclusive twin");

        final IntegerSchema closed = Schemas.integer().minimum(1).maximum(3).build();
        assertEquals(Optional.of(BigInteger.ONE), closed.minimum(), "a closed interval is kept as such");
        assertEquals(Optional.of(BigInteger.valueOf(3)), closed.maximum(), "on both sides");

        final IntegerSchema point = Schemas.integer().minimum(5).maximum(5).build();
        assertEquals(Optional.of(BigInteger.valueOf(5)), point.minimum(), "a closed interval of one number");
        assertEquals(Optional.of(BigInteger.valueOf(5)), point.maximum(), "is not empty");

        final NumberSchema decimalPoint =
                Schemas.number().minimum(5.0d).maximum(5.0d).build();
        assertEquals(Optional.of(new BigDecimal("5.0")), decimalPoint.minimum(), "and neither is its decimal twin");
        assertEquals(Optional.of(new BigDecimal("5.0")), decimalPoint.maximum(), "on both sides");
    }

    @Test
    void refusesTheSameRulesForADecimalShape() {
        assertRefused(
                () -> Schemas.number().minimum(5.0d).exclusiveMaximum(5.0d).build(), "min 5, exclusiveMax 5");
        assertRefused(() -> Schemas.number().minimum(6.0d).maximum(5.0d).build(), "min 6, max 5");
        assertRefused(() -> Schemas.number().multipleOf(0.0d).build(), "a multiple of zero");
        assertRefused(() -> Schemas.number().multipleOf(-0.5d).build(), "a negative multiple");
        assertRefused(() -> Schemas.number().minimum(Double.NaN).build(), "NaN as a bound");
        assertRefused(() -> Schemas.number().maximum(Double.POSITIVE_INFINITY).build(), "an infinity as a bound");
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
        assertRefused(
                () -> Schemas.object()
                        .property("a", Schemas.string())
                        .property("a", Schemas.integer())
                        .build(),
                "the same property name twice");
        assertRefused(() -> Schemas.object().open().allowExtra("$schema").build(), "an extra name on an open object");
        assertRefused(
                () -> Schemas.object()
                        .additional(Schemas.string().build())
                        .allowExtra("x")
                        .build(),
                "an extra name on a typed object");
        assertRefused(
                () -> Schemas.object()
                        .property("a", Schemas.string())
                        .allowExtra("a")
                        .build(),
                "an extra name that is already a property");
    }

    @Test
    void refusesAnInconsistentContainer() {
        assertRefused(
                () -> Schemas.list(Schemas.string()).minItems(5).maxItems(4).build(), "minItems > maxItems");
        assertRefused(() -> Schemas.list(Schemas.string()).minItems(-1).build(), "a negative minItems");
        assertRefused(() -> Schemas.list(Schemas.string()).maxItems(-1).build(), "a negative maxItems");
        assertRefused(
                () -> Schemas.map(Schemas.string()).minEntries(5).maxEntries(4).build(), "minEntries > maxEntries");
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
    void refusesEveryStandardKeywordOfBothDialectsAsAnExtension() {
        final List<String> accepted = new ArrayList<>();
        for (String keyword : STANDARD_KEYWORDS) {
            try {
                Schemas.string().extension(keyword, 1).build();
                accepted.add(keyword);
            } catch (InvalidSchemaException expected) {
                // the keyword is reserved, as it must be
            }
        }

        assertEquals(List.of(), accepted, "a standard keyword is never written by an extension");
        assertEquals(
                1,
                Schemas.string()
                        .extension("x-vendor", 1)
                        .build()
                        .metadata()
                        .extensions()
                        .size(),
                "a vendor keyword passes through");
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
        final InvalidSchemaException failure = assertThrows(
                InvalidSchemaException.class,
                () -> Schemas.string().defaultValue(Map.of("a", new Object())).build());

        assertEquals("defaultValue.a", failure.location(), "the location goes down to the faulty value");
        assertEquals(
                1,
                failure.getMessage().split("defaultValue\\.a", -1).length - 1,
                "and it is said once, not repeated by the message: " + failure.getMessage());
    }

    @Test
    void acceptsAConsistentModel() {
        final SchemaDocument document = SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1))
                                .property("port", Schemas.integer().range(1, 65535)))
                .root(Schemas.object()
                        .property("servers", Schemas.list(Schemas.ref("Server")))
                        .property("difficulty", Schemas.enumOf("easy", "normal"))
                        .property("ratio", Schemas.number().minimum(new BigDecimal("0.5")))
                        .property("toggles", Schemas.set(Schemas.bool()))
                        .property(
                                "pair",
                                Schemas.tuple(
                                        Schemas.string().build(),
                                        Schemas.integer().build()))
                        .property("labels", Schemas.map(Schemas.string()))
                        .property("anything", Schemas.any())
                        .property("nothing", Schemas.nul())
                        .allowExtra("$schema"))
                .build();

        assertTrue(document.definitions().containsKey("Server"));
    }

    private static void assertRefused(Runnable build, String reason) {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, build::run, reason);
        assertTrue(
                failure.getMessage() != null && failure.getMessage().contains(": "),
                reason + " -> the message says where and why: " + failure.getMessage());
        assertTrue(failure.location() != null && !failure.location().isEmpty(), reason + " -> a location");
    }

    private static List<Object> listOf(Object... values) {
        final List<Object> list = new ArrayList<>();
        for (Object value : values) list.add(value);
        return list;
    }
}
