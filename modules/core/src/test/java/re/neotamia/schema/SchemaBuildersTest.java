package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The builders of the model: every method is found again in the matching accessor, the defaults are the ones
 * of the data model, the metadata are copied, and the built objects are immutable, distinct and structurally
 * comparable.
 */
class SchemaBuildersTest {

    @Test
    void findsEveryBuilderMethodInTheAccessorOfTheShape() {
        final StringSchema text = Schemas.string()
                .minLength(1)
                .maxLength(10)
                .pattern("^[a-z]+$")
                .format(StringFormat.EMAIL)
                .title("t")
                .description("d")
                .markdownDescription("**d**")
                .defaultValue("a")
                .examples("a", "b")
                .nullable(true)
                .extension("x-vendor", 1)
                .build();
        assertEquals(OptionalInt.of(1), text.minLength());
        assertEquals(OptionalInt.of(10), text.maxLength());
        assertEquals(Optional.of("^[a-z]+$"), text.pattern());
        assertEquals(Optional.of(StringFormat.EMAIL), text.format());
        assertEquals(Optional.of("t"), text.metadata().title());
        assertEquals(Optional.of("d"), text.metadata().description());
        assertEquals(Optional.of("**d**"), text.metadata().markdownDescription());
        assertEquals("a", text.metadata().defaultValue());
        assertEquals(List.of("a", "b"), text.metadata().examples());
        assertTrue(text.nullable());
        assertEquals(Map.of("x-vendor", 1), text.metadata().extensions());

        final IntegerSchema integer = Schemas.integer()
                .minimum(1L)
                .maximum(BigInteger.TEN)
                .exclusiveMinimum(0L)
                .exclusiveMaximum(BigInteger.valueOf(11))
                .multipleOf(2L)
                .build();
        assertEquals(Optional.of(BigInteger.ONE), integer.minimum());
        assertEquals(Optional.of(BigInteger.TEN), integer.maximum());
        assertEquals(Optional.of(BigInteger.ZERO), integer.exclusiveMinimum());
        assertEquals(Optional.of(BigInteger.valueOf(11)), integer.exclusiveMaximum());
        assertEquals(Optional.of(BigInteger.valueOf(2)), integer.multipleOf());

        final IntegerSchema ranged = Schemas.integer().range(1, 65535).build();
        assertEquals(Optional.of(BigInteger.ONE), ranged.minimum());
        assertEquals(Optional.of(BigInteger.valueOf(65535)), ranged.maximum());

        final NumberSchema number = Schemas.number()
                .minimum(0.5d)
                .maximum(new BigDecimal("1.5"))
                .exclusiveMinimum(0.0d)
                .exclusiveMaximum(new BigDecimal("2.0"))
                .multipleOf(0.5d)
                .build();
        assertEquals(Optional.of(new BigDecimal("0.5")), number.minimum());
        assertEquals(Optional.of(new BigDecimal("1.5")), number.maximum());
        assertEquals(Optional.of(new BigDecimal("0.0")), number.exclusiveMinimum());
        assertEquals(Optional.of(new BigDecimal("2.0")), number.exclusiveMaximum());
        assertEquals(Optional.of(new BigDecimal("0.5")), number.multipleOf());

        final NumberSchema rangedNumber = Schemas.number().range(0.0d, 10.0d).build();
        assertEquals(Optional.of(new BigDecimal("0.0")), rangedNumber.minimum());
        assertEquals(Optional.of(new BigDecimal("10.0")), rangedNumber.maximum());

        final EnumSchema enumeration = Schemas.enumOf("easy", "normal", "hard").build();
        assertEquals(List.of("easy", "normal", "hard"), enumeration.values());
        assertEquals(2, Schemas.enumOf(List.of(1, 2)).build().values().size());

        final ObjectSchema object = Schemas.object()
                .property("host", Schemas.string())
                .property("port", Schemas.integer().range(1, 65535).build())
                .allowExtra("$schema")
                .build();
        assertEquals(2, object.properties().size());
        assertInstanceOf(ObjectSchema.Additional.Closed.class, object.additional());
        assertEquals(List.of("$schema"), new ArrayList<>(object.extraNames()));

        final ObjectSchema open = Schemas.object().open().build();
        assertInstanceOf(ObjectSchema.Additional.Open.class, open.additional());

        final ObjectSchema typed =
                Schemas.object().additional(Schemas.string().build()).build();
        final ObjectSchema.Additional.Typed additional =
                assertInstanceOf(ObjectSchema.Additional.Typed.class, typed.additional());
        assertEquals(Schemas.string().build(), additional.schema());

        final ArraySchema list =
                Schemas.list(Schemas.string()).minItems(1).maxItems(3).build();
        assertEquals(Schemas.string().build(), list.items());
        assertEquals(OptionalInt.of(1), list.minItems());
        assertEquals(OptionalInt.of(3), list.maxItems());
        assertFalse(list.unique());

        final TupleSchema tuple = Schemas.tuple(
                        Schemas.string().build(), Schemas.integer().build())
                .build();
        assertEquals(2, tuple.items().size());

        final MapSchema dictionary =
                Schemas.map(Schemas.string()).minEntries(1).maxEntries(2).build();
        assertEquals(Schemas.string().build(), dictionary.values());
        assertEquals(OptionalInt.of(1), dictionary.minEntries());
        assertEquals(OptionalInt.of(2), dictionary.maxEntries());

        final MapSchema upperBound = Schemas.map(Schemas.string()).maxEntries(2).build();
        assertEquals(OptionalInt.empty(), upperBound.minEntries(), "a dictionary with an upper bound only");
        assertEquals(OptionalInt.of(2), upperBound.maxEntries(), "keeps the one it was given");

        final MapSchema lowerBound = Schemas.map(Schemas.string()).minEntries(1).build();
        assertEquals(OptionalInt.of(1), lowerBound.minEntries(), "a dictionary with a lower bound only");
        assertEquals(OptionalInt.empty(), lowerBound.maxEntries(), "has no upper bound");

        final ArraySchema boundedList =
                Schemas.list(Schemas.string()).minItems(1).build();
        assertEquals(OptionalInt.of(1), boundedList.minItems(), "a list with a lower bound only");
        assertEquals(OptionalInt.empty(), boundedList.maxItems(), "has no upper bound");

        final ArraySchema set = Schemas.set(Schemas.string().build()).build();
        assertTrue(set.unique(), "a set takes an already built shape and marks it unique");
        assertEquals(Schemas.string().build(), set.items(), "and keeps it as its items");

        final MapSchema builtValues = Schemas.map(Schemas.string().build()).build();
        assertEquals(Schemas.string().build(), builtValues.values(), "a dictionary takes a built shape too");

        assertInstanceOf(
                ObjectSchema.Additional.Closed.class,
                Schemas.object().open().closed().build().additional(),
                "closed() brings an open object back to the default");

        final RefSchema reference = Schemas.ref("Server").build();
        assertEquals("Server", reference.name());
    }

    @Test
    void findsTheExactBoundAndMultipleMethodsOfTheNumericShapes() {
        final IntegerSchema integer = Schemas.integer()
                .exclusiveMinimum(BigInteger.ONE)
                .multipleOf(BigInteger.TEN)
                .build();
        assertEquals(Optional.of(BigInteger.ONE), integer.exclusiveMinimum(), "the exact lower bound");
        assertEquals(Optional.of(BigInteger.TEN), integer.multipleOf(), "the exact multiple");
        assertEquals(Optional.empty(), integer.minimum(), "and no inclusive bound was declared");

        final NumberSchema number = Schemas.number()
                .exclusiveMinimum(new BigDecimal("0.5"))
                .multipleOf(new BigDecimal("0.25"))
                .build();
        assertEquals(Optional.of(new BigDecimal("0.5")), number.exclusiveMinimum(), "the exact lower bound");
        assertEquals(Optional.of(new BigDecimal("0.25")), number.multipleOf(), "the exact multiple");
        assertEquals(Optional.empty(), number.minimum(), "and no inclusive bound was declared");
    }

    @Test
    void comparesTheNumericShapesFieldByFieldAndRoundTripsThroughToBuilder() {
        final NumberSchema number = Schemas.number()
                .minimum(0.0d)
                .maximum(10.0d)
                .exclusiveMinimum(-1.0d)
                .exclusiveMaximum(11.0d)
                .multipleOf(0.5d)
                .title("t")
                .build();

        assertEquals(number, number.toBuilder().build(), "toBuilder() then build() gives an equal shape");
        assertEquals(number.hashCode(), number.toBuilder().build().hashCode(), "the hash code is structural");
        assertTrue(number.toString().contains("multipleOf"), "the rendering names the keywords");
        assertEquals(number, number, "a shape is equal to itself");
        assertFalse(number.equals(Schemas.integer().build()), "a decimal shape is not an integer shape");
        assertFalse(number.equals("NumberSchema"), "nor a value of another type");
        assertNotEquals(number, number.toBuilder().nullable(true).build(), "the nullability is compared");
        assertNotEquals(number, number.toBuilder().title("u").build(), "so are the metadata");
        assertNotEquals(number, number.toBuilder().minimum(1.0d).build(), "and each bound");
        assertNotEquals(number, number.toBuilder().maximum(9.0d).build(), "the upper one too");
        assertNotEquals(number, number.toBuilder().exclusiveMinimum(-2.0d).build(), "and the exclusive lower bound");
        assertNotEquals(number, number.toBuilder().exclusiveMaximum(12.0d).build(), "and each exclusive bound");
        assertNotEquals(number, number.toBuilder().multipleOf(2.0d).build(), "and the multiple");

        final IntegerSchema integer = Schemas.integer()
                .minimum(0L)
                .maximum(10L)
                .exclusiveMinimum(-1L)
                .exclusiveMaximum(11L)
                .multipleOf(2L)
                .title("t")
                .build();

        assertEquals(integer, integer.toBuilder().build(), "toBuilder() then build() gives an equal shape");
        assertEquals(integer.hashCode(), integer.toBuilder().build().hashCode(), "the hash code is structural");
        assertTrue(integer.toString().contains("multipleOf"), "the rendering names the keywords");
        assertEquals(integer, integer, "a shape is equal to itself");
        assertFalse(integer.equals(Schemas.number().build()), "an integer shape is not a decimal shape");
        assertFalse(integer.equals("IntegerSchema"), "nor a value of another type");
        assertNotEquals(integer, integer.toBuilder().nullable(true).build(), "the nullability is compared");
        assertNotEquals(integer, integer.toBuilder().title("u").build(), "so are the metadata");
        assertNotEquals(integer, integer.toBuilder().minimum(1L).build(), "and each bound");
        assertNotEquals(integer, integer.toBuilder().maximum(9L).build(), "the upper one too");
        assertNotEquals(integer, integer.toBuilder().exclusiveMinimum(-2L).build(), "and the exclusive lower bound");
        assertNotEquals(integer, integer.toBuilder().exclusiveMaximum(12L).build(), "and each exclusive bound");
        assertNotEquals(integer, integer.toBuilder().multipleOf(4L).build(), "and the multiple");
    }

    @Test
    void comparesTheTextAndTheScalarShapesStructurally() {
        final StringSchema text = Schemas.string()
                .minLength(1)
                .maxLength(4)
                .pattern("^[a-z]+$")
                .format(StringFormat.EMAIL)
                .build();
        assertStructuralContract(
                text,
                text.toBuilder().build(),
                text.toBuilder().nullable(true).build(),
                text.toBuilder().title("t").build(),
                text.toBuilder().minLength(2).build(),
                text.toBuilder().maxLength(5).build(),
                text.toBuilder().pattern("^[a-z]*$").build(),
                text.toBuilder().format(StringFormat.URI).build());

        final BooleanSchema flag = Schemas.bool().build();
        assertStructuralContract(
                flag,
                flag.toBuilder().build(),
                flag.toBuilder().nullable(true).build(),
                flag.toBuilder().title("t").build());

        final AnySchema any = Schemas.any().build();
        assertStructuralContract(
                any, any.toBuilder().build(), any.toBuilder().title("t").build());

        final NullSchema nul = Schemas.nul().build();
        assertStructuralContract(
                nul, nul.toBuilder().build(), nul.toBuilder().title("t").build());
    }

    @Test
    void comparesTheContainerShapesStructurally() {
        final ArraySchema list =
                Schemas.list(Schemas.string()).minItems(1).maxItems(3).build();
        assertStructuralContract(
                list,
                list.toBuilder().build(),
                list.toBuilder().nullable(true).build(),
                list.toBuilder().unique(true).build(),
                list.toBuilder().title("t").build(),
                Schemas.list(Schemas.integer()).minItems(1).maxItems(3).build(),
                list.toBuilder().minItems(2).build(),
                list.toBuilder().maxItems(4).build());

        final TupleSchema tuple = Schemas.tuple(
                        Schemas.string().build(), Schemas.integer().build())
                .build();
        assertStructuralContract(
                tuple,
                tuple.toBuilder().build(),
                tuple.toBuilder().nullable(true).build(),
                tuple.toBuilder().title("t").build(),
                Schemas.tuple(Schemas.string().build(), Schemas.bool().build()).build());

        final MapSchema dictionary =
                Schemas.map(Schemas.string()).minEntries(1).maxEntries(3).build();
        assertStructuralContract(
                dictionary,
                dictionary.toBuilder().build(),
                dictionary.toBuilder().nullable(true).build(),
                dictionary.toBuilder().title("t").build(),
                Schemas.map(Schemas.integer()).minEntries(1).maxEntries(3).build(),
                dictionary.toBuilder().minEntries(2).build(),
                dictionary.toBuilder().maxEntries(4).build());

        final EnumSchema enumeration = Schemas.enumOf("easy", "normal").build();
        assertStructuralContract(
                enumeration,
                enumeration.toBuilder().build(),
                enumeration.toBuilder().nullable(true).build(),
                enumeration.toBuilder().title("t").build(),
                Schemas.enumOf("easy", "hard").build());

        final RefSchema reference = Schemas.ref("Server").build();
        assertStructuralContract(
                reference,
                reference.toBuilder().build(),
                reference.toBuilder().nullable(true).build(),
                reference.toBuilder().title("t").build(),
                Schemas.ref("Client").build());

        final ObjectSchema object = Schemas.object()
                .property("a", Schemas.string())
                .allowExtra("$schema")
                .build();
        assertStructuralContract(
                object,
                object.toBuilder().build(),
                object.toBuilder().nullable(true).build(),
                object.toBuilder().title("t").build(),
                object.toBuilder().property("b", Schemas.string()).build(),
                Schemas.object().property("a", Schemas.string()).open().build(),
                object.toBuilder().allowExtra("$id").build());
    }

    /**
     * Asserts the contract every shape shares: a round trip through {@code toBuilder()}, a structural hash
     * code, a rendering that names the shape, and one broken equality per field {@code equals} compares, in
     * the order it compares them.
     */
    private static void assertStructuralContract(Schema shape, Schema sameValues, Schema... differences) {
        assertEquals(shape, sameValues, "toBuilder() then build() gives an equal shape");
        assertEquals(shape.hashCode(), sameValues.hashCode(), "the hash code is structural");
        assertEquals(shape, shape, "a shape is equal to itself");
        assertFalse(shape.equals(null), "and to no null");
        assertFalse(shape.equals("not a shape"), "nor to a value of another type");
        assertTrue(
                shape.toString().startsWith(shape.getClass().getSimpleName() + "{"),
                "the rendering names the shape: " + shape);
        for (Schema difference : differences) {
            assertNotEquals(shape, difference, "a single changed field breaks the equality: " + difference);
        }
    }

    @Test
    void comparesTheMetadataFieldByField() {
        assertMetadataContract();
    }

    /**
     * Asserts that {@code Metadata.equals} compares every field it holds: the full metadata equals itself, a
     * field that is left out or changed at a given position breaks the equality there, and no two of them
     * share a hash code by accident.
     */
    private static void assertMetadataContract() {
        final Metadata full = metadata(b -> b.title("t")
                .description("d")
                .markdownDescription("m")
                .defaultValue("v")
                .examples("e")
                .deprecated("Dep.")
                .extension("x-a", 1));

        assertEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "the same calls give equal metadata");
        assertEquals(full, full, "metadata is equal to itself");
        assertFalse(full.equals(null), "and to no null");
        assertFalse(full.equals("not metadata"), "nor to a value of another type");
        assertTrue(full.toString().contains("Dep."), "the rendering names the fields: " + full);

        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "a metadata without a default value");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("e")
                        .extension("x-a", 1)),
                "a metadata that is not deprecated");
        assertNotEquals(
                full,
                metadata(b -> b.description("d")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "a metadata without a title");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "a metadata without a description");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .defaultValue("v")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "a metadata without a markdown description");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .defaultValue("w")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "a metadata with another default value");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("f")
                        .deprecated("Dep.")
                        .extension("x-a", 1)),
                "a metadata with other examples");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("e")
                        .deprecated("Other.")
                        .extension("x-a", 1)),
                "a metadata with another deprecation message");
        assertNotEquals(
                full,
                metadata(b -> b.title("t")
                        .description("d")
                        .markdownDescription("m")
                        .defaultValue("v")
                        .examples("e")
                        .deprecated("Dep.")
                        .extension("x-b", 1)),
                "a metadata with another extension");
    }

    private static Metadata metadata(java.util.function.Consumer<StringSchema.Builder> shape) {
        final StringSchema.Builder builder = Schemas.string();
        shape.accept(builder);
        return builder.build().metadata();
    }

    @Test
    void appliesTheDefaultsOfTheDataModel() {
        assertFalse(Schemas.string().build().nullable(), "a shape never accepts null by default");
        assertInstanceOf(
                ObjectSchema.Additional.Closed.class,
                Schemas.object().build().additional(),
                "an object is closed by default");
        assertFalse(Schemas.list(Schemas.string()).build().unique(), "a list is not a set by default");
        assertTrue(Schemas.set(Schemas.string()).build().unique(), "a set is a unique list");
        assertTrue(Schemas.nul().build().nullable(), "a null shape always accepts null");
        assertTrue(Schemas.nul().nullable(false).build().nullable(), "even when the builder says otherwise");
    }

    @Test
    void tracksThePresenceOfTheDefaultValue() {
        final StringSchema withoutDefault = Schemas.string().build();
        assertFalse(withoutDefault.metadata().hasDefault(), "no default");

        final StringSchema withNull =
                Schemas.string().nullable(true).defaultValue(null).build();
        assertTrue(withNull.metadata().hasDefault(), "a null default is a default");
        assertEquals(null, withNull.metadata().defaultValue());

        final StringSchema withValue = Schemas.string().defaultValue("a").build();
        assertTrue(withValue.metadata().hasDefault());
        assertEquals("a", withValue.metadata().defaultValue());
    }

    @Test
    void recordsTheDeprecationWithItsDefaultMessage() {
        final StringSchema plain = Schemas.string().deprecated().build();
        assertTrue(plain.metadata().deprecated());
        assertEquals(Optional.of("Deprecated."), plain.metadata().deprecationMessage());

        final StringSchema withMessage = Schemas.string().deprecated("Use x.").build();
        assertTrue(withMessage.metadata().deprecated());
        assertEquals(Optional.of("Use x."), withMessage.metadata().deprecationMessage());

        assertFalse(Schemas.string().build().metadata().deprecated(), "not deprecated by default");
        assertEquals(Optional.empty(), Schemas.string().build().metadata().deprecationMessage());
    }

    @Test
    void keepsTheOrderOfTheExtensions() {
        final StringSchema shape =
                Schemas.string().extension("x-b", 1).extension("x-a", 2).build();

        assertEquals(
                List.of("x-b", "x-a"),
                new ArrayList<>(shape.metadata().extensions().keySet()));
    }

    @Test
    void copiesTheCollectionsOfTheArguments() {
        final List<Object> values = new ArrayList<>(List.of("a"));
        final Map<String, Object> extension = new LinkedHashMap<>();
        extension.put("k", "v");

        final StringSchema shape = Schemas.string()
                .examples("a")
                .defaultValue(values)
                .extension("x-vendor", extension)
                .build();
        values.add("b");
        extension.put("other", "value");

        assertEquals(List.of("a"), shape.metadata().examples(), "the examples are a copy");
        assertEquals(List.of("a"), shape.metadata().defaultValue(), "the default value is a copy");
        assertEquals(Map.of("k", "v"), shape.metadata().extensions().get("x-vendor"), "the extension is a copy");
        assertThrows(
                UnsupportedOperationException.class,
                () -> shape.metadata().examples().add("c"),
                "the accessor returns an unmodifiable list");
        final ObjectSchema object =
                Schemas.object().property("a", Schemas.string()).build();
        assertThrows(
                UnsupportedOperationException.class,
                () -> object.properties().put("x", Schemas.string().build()),
                "the properties are unmodifiable");
    }

    @Test
    void neverReturnsASharedInstance() {
        final StringSchema.Builder builder = Schemas.string().minLength(1);

        final StringSchema first = builder.build();
        final StringSchema second = builder.build();
        assertEquals(first, second, "the two are equal");
        assertNotSame(first, second, "but they are distinct instances");

        final ObjectSchema.Builder object =
                Schemas.object().property("a", builder).property("b", builder);
        final ObjectSchema built = object.build();
        assertNotSame(
                built.properties().get("a"), built.properties().get("b"), "each property call builds its own shape");
        assertSame(
                built.properties().get("a"),
                object.build().properties().get("a"),
                "the document itself is immutable: a second build() reuses the shapes it was built from");

        final StringSchema.Builder items = Schemas.string().minLength(1);
        assertNotSame(
                Schemas.list(items).build().items(),
                Schemas.list(items).build().items(),
                "each list call builds its own item shape");
        assertNotSame(
                Schemas.set(items).build().items(),
                Schemas.set(items).build().items(),
                "each set call builds its own item shape");
        assertNotSame(
                Schemas.map(items).build().values(),
                Schemas.map(items).build().values(),
                "each map call builds its own value shape");
        assertEquals(
                Schemas.list(items).build().items(),
                Schemas.list(items).build().items(),
                "and the shapes they build are equal");
    }

    @Test
    void comparesStructurallyAndRoundTripsThroughToBuilder() {
        final ObjectSchema shape = Schemas.object()
                .property("a", Schemas.string().minLength(1))
                .title("t")
                .build();

        assertEquals(shape, shape.toBuilder().build(), "toBuilder() then build() gives an equal shape");
        assertEquals(shape.hashCode(), shape.toBuilder().build().hashCode(), "the hash code is structural");
        assertEquals(shape, shape.toBuilder().build(), "equals is structural");
        assertTrue(shape.toString().contains("a"), "the rendering names the properties");
        assertEquals(
                Schemas.list(Schemas.string()).build(),
                Schemas.list(Schemas.string().build()).build(),
                "a builder argument is built on the spot");
    }

    @Test
    void hashesTheFreeAndTheNullShapeLikeTheirEquality() {
        final AnySchema any = Schemas.any().build();
        final NullSchema nul = Schemas.nul().build();

        assertEquals(any, any.toBuilder().build(), "toBuilder() then build() gives an equal free shape");
        assertEquals(
                any.hashCode(),
                any.toBuilder().build().hashCode(),
                "the hash code hashes what equality compares, not a flag equality ignores");
        assertEquals(nul, nul.toBuilder().build(), "toBuilder() then build() gives an equal null shape");
        assertEquals(nul.hashCode(), nul.toBuilder().build().hashCode(), "so the hash codes of the null shape agree");

        final SchemaDocument first = SchemaDocument.of(any);
        final SchemaDocument second = SchemaDocument.of(any.toBuilder().build());
        assertEquals(first, second, "the two documents are equal");
        assertEquals(first.hashCode(), second.hashCode(), "and so are their hash codes");
    }

    @Test
    void tracksTheDuplicateNamesOfACopiedObject() {
        final ObjectSchema shape =
                Schemas.object().property("a", Schemas.string()).build();

        assertEquals(shape, shape.toBuilder().build(), "the round trip keeps the shape");
        assertEquals(
                2,
                shape.toBuilder()
                        .property("b", Schemas.integer())
                        .build()
                        .properties()
                        .size(),
                "a new name is added to the copy");
        assertThrows(
                InvalidSchemaException.class,
                () -> shape.toBuilder().property("a", Schemas.integer()).build(),
                "re-declaring a copied property is refused, as on a fresh builder");
        assertThrows(
                InvalidSchemaException.class,
                () -> shape.toBuilder()
                        .property("a", Schemas.integer())
                        .property("a", Schemas.integer())
                        .build(),
                "and declaring it twice in a row is refused too");
    }

    @Test
    void keepsTheStateOfAShapeWhenADeprecationIsRefused() {
        final StringSchema.Builder builder = Schemas.string();

        assertThrows(NullPointerException.class, () -> builder.deprecated(null));

        final Metadata metadata = builder.build().metadata();
        assertFalse(metadata.deprecated(), "the refused call does not mark the shape deprecated");
        assertTrue(metadata.deprecationMessage().isEmpty(), "and it leaves no message behind");
    }

    @Test
    void refusesANullArgument() {
        assertThrows(NullPointerException.class, () -> Schemas.string().title(null));
        assertThrows(NullPointerException.class, () -> Schemas.string().description(null));
        assertThrows(NullPointerException.class, () -> Schemas.string().markdownDescription(null));
        assertThrows(NullPointerException.class, () -> Schemas.string().extension(null, 1));
        assertThrows(NullPointerException.class, () -> Schemas.string().deprecated(null));
        assertThrows(NullPointerException.class, () -> Schemas.string().pattern(null));
        assertThrows(NullPointerException.class, () -> Schemas.string().format(null));
        assertThrows(NullPointerException.class, () -> Schemas.object().property(null, Schemas.string()));
        assertThrows(NullPointerException.class, () -> Schemas.object().property("a", (Schema) null));
        assertThrows(NullPointerException.class, () -> Schemas.list((Schema) null));
        assertThrows(NullPointerException.class, () -> Schemas.map((Schema) null));
        assertThrows(NullPointerException.class, () -> Schemas.ref(null));
        assertThrows(NullPointerException.class, () -> Schemas.integer().minimum((BigInteger) null));
        assertThrows(NullPointerException.class, () -> Schemas.number().minimum((BigDecimal) null));
    }
}
