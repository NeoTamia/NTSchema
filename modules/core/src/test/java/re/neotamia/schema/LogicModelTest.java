package re.neotamia.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.internal.ModelGraph;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.SchemaWriter;

/**
 * The logic of every shape (research.md R2; data-model.md {@code Schema.logic}, {@code Logic.allOf}, {@code Logic.anyOf}, {@code Logic.oneOf},
 * {@code Logic.not}, {@code Logic.condition}, {@code Logic.then}, {@code Logic.otherwise}): the model, its construction rules and its writing.
 */
class LogicModelTest {

    @Test
    void appendsTheListsAndKeepsTheLastShapeOfTheOthers() {
        final StringSchema first = Schemas.string().minLength(1).build();
        final StringSchema second = Schemas.string().maxLength(9).build();
        final Schema third = Schemas.string().pattern("^a").build();
        final StringSchema schema = Schemas.string().allOf(first).allOf(second, third).anyOf(first).anyOf(second).oneOf(third).oneOf(first, second).not(first)
                .not(second).when(first).when(third).then(first).then(second).otherwise(third).otherwise(first).build();
        final Logic logic = schema.logic();

        assertEquals(List.of(first, second, third), logic.allOf(), "each call of allOf appends");
        assertEquals(List.of(first, second), logic.anyOf());
        assertEquals(List.of(third, first, second), logic.oneOf());
        assertEquals(Optional.of(second), logic.not(), "the last call of not wins");
        assertEquals(Optional.of(third), logic.condition());
        assertEquals(Optional.of(second), logic.then());
        assertEquals(Optional.of(first), logic.otherwise());
        assertFalse(logic.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> logic.allOf().add(first), "an unmodifiable list");
    }

    @Test
    void keepsThenAndOtherwiseWithoutACondition() {
        final Schema shape = Schemas.string().build();
        final Logic thenAlone = Schemas.any().then(shape).build().logic();
        final Logic otherwiseAlone = Schemas.any().otherwise(shape).build().logic();
        final Logic conditionAlone = Schemas.any().when(shape).build().logic();

        assertEquals(Optional.empty(), thenAlone.condition(), "then without when is kept, as JSON Schema ignores it rather than refusing it");
        assertEquals(Optional.of(shape), thenAlone.then());
        assertEquals(Optional.of(shape), otherwiseAlone.otherwise());
        assertEquals(Optional.of(shape), conditionAlone.condition());
        assertEquals(Optional.empty(), conditionAlone.then());
    }

    @Test
    void anEmptyLogicHoldsNothing() {
        final Logic empty = Logic.empty();

        assertTrue(empty.isEmpty());
        assertEquals(List.of(), empty.allOf());
        assertEquals(List.of(), empty.anyOf());
        assertEquals(List.of(), empty.oneOf());
        assertEquals(Optional.empty(), empty.not());
        assertEquals(Optional.empty(), empty.condition());
        assertEquals(Optional.empty(), empty.then());
        assertEquals(Optional.empty(), empty.otherwise());
        assertEquals(empty, Schemas.string().build().logic(), "a shape without logic has the empty one");
        assertEquals("Logic{}", empty.toString());
    }

    @Test
    void everyShapeOfSpec001HasNoLogic() {
        for (SchemaDocument document : SampleModels.all().values()) {
            for (ModelGraph.Node node : ModelGraph.of(document).shapes()) {
                assertEquals(Logic.empty(), node.schema().logic(), () -> "the shape at " + node.location());
            }
        }
    }

    @Test
    void everyKindOfShapeCarriesLogic() {
        final Schema part = Schemas.string().build();
        final List<SchemaBuilder<?, ?>> builders = List.of(Schemas.string(), Schemas.integer(), Schemas.number(), Schemas.bool(), Schemas.nul(),
                Schemas.enumOf("a"), Schemas.object(), Schemas.list(Schemas.string()), Schemas.tuple(Schemas.string().build()), Schemas.map(Schemas.string()),
                Schemas.any());
        for (SchemaBuilder<?, ?> builder : builders) {
            final Schema schema = builder.anyOf(part).build();
            assertEquals(List.of(part), schema.logic().anyOf(), () -> schema.getClass().getSimpleName());
        }
    }

    @Test
    void refusesLogicOnAReference() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").allOf(Schemas.string()).build());

        assertEquals("allOf", failure.location());
        assertEquals("allOf: a reference carries no logic: write allOf(ref, shape) on another shape", failure.getMessage());
        assertEquals("then", assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").then(Schemas.string()).build()).location(),
                "the first keyword of the logic, in writing order");
        assertEquals(Logic.empty(), Schemas.ref("A").build().logic());
        final Schema part = Schemas.string().build();
        assertEquals("anyOf", assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").anyOf(part).not(part).build()).location());
        assertEquals("oneOf", assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").oneOf(part).build()).location());
        assertEquals("not", assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").not(part).build()).location());
        assertEquals("if", assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").when(part).build()).location());
        assertEquals("else", assertThrows(InvalidSchemaException.class, () -> Schemas.ref("A").otherwise(part).build()).location());
    }

    @Test
    void comparesEachPartOfTheLogic() {
        final Schema a = Schemas.string().build();
        final Schema b = Schemas.integer().build();
        final List<Logic> logics = List.of(Schemas.any().allOf(a).build().logic(), Schemas.any().anyOf(a).build().logic(),
                Schemas.any().oneOf(a).build().logic(), Schemas.any().not(a).build().logic(), Schemas.any().when(a).build().logic(),
                Schemas.any().then(a).build().logic(), Schemas.any().otherwise(a).build().logic());
        for (int left = 0; left < logics.size(); left++) {
            for (int right = 0; right < logics.size(); right++) {
                assertEquals(left == right, logics.get(left).equals(logics.get(right)), left + " " + right);
            }
        }
        final Logic all = Schemas.any().allOf(a, b).anyOf(a).oneOf(a).not(a).when(a).then(a).otherwise(b).build().logic();
        assertTrue(all.equals(all));
        assertEquals("Logic{allOf=2, anyOf=1, oneOf=1, not, if, then, else}", all.toString());
        assertNotEquals(all, Schemas.any().allOf(a, b).anyOf(a).oneOf(a).not(a).when(a).then(a).otherwise(a).build().logic());
    }

    @Test
    void prefixesTheLocationOfANestedBuilder() {
        assertEquals("allOf[1].minLength",
                assertThrows(InvalidSchemaException.class, () -> Schemas.any().allOf(Schemas.string()).allOf(Schemas.string().minLength(-1)).build())
                        .location(),
                "the index counts the shapes of every call");
        assertEquals("anyOf[0].maxLength", location(Schemas.any().anyOf(Schemas.string().maxLength(-1))));
        assertEquals("oneOf[2].minimum", location(Schemas.any().oneOf(Schemas.string(), Schemas.string()).oneOf(Schemas.number().minimum(Double.NaN))));
        assertEquals("not.minLength", location(Schemas.any().not(Schemas.string().minLength(-1))));
        assertEquals("if.minLength", location(Schemas.any().when(Schemas.string().minLength(-1))));
        assertEquals("then.properties.volume.minimum", location(Schemas.any().then(Schemas.object().property("volume", Schemas.number().minimum(Double.NaN)))));
        assertEquals("else.maxLength", location(Schemas.any().otherwise(Schemas.string().maxLength(-1))));
        assertEquals("definitions.A.allOf[0].minLength",
                assertThrows(InvalidSchemaException.class,
                        () -> SchemaDocument.builder().define("A", Schemas.any().allOf(Schemas.string().minLength(-1))).root(Schemas.ref("A")).build())
                        .location(),
                "and the place of the shape prefixes it in turn");
    }

    @Test
    void aLaterValidShapeReplacesAnInvalidOne() {
        final Schema valid = Schemas.string().build();

        assertEquals(Optional.of(valid), Schemas.any().not(Schemas.string().minLength(-1)).not(valid).build().logic().not(), "the last call of not wins");
        assertTrue(Schemas.any().when(Schemas.string().minLength(-1)).when(valid).build().logic().condition().isPresent());
        assertTrue(Schemas.any().then(Schemas.string().minLength(-1)).then(valid).build().logic().then().isPresent());
        assertTrue(Schemas.any().otherwise(Schemas.string().minLength(-1)).otherwise(valid).build().logic().otherwise().isPresent());
    }

    @Test
    void comparesAndCopiesTheLogic() {
        final ObjectSchema schema = Schemas.object().property("type", Schemas.string()).oneOf(Schemas.object().open(), Schemas.object().open().minProperties(1))
                .when(Schemas.object().open()).build();
        final ObjectSchema same = Schemas.object().property("type", Schemas.string()).oneOf(Schemas.object().open(), Schemas.object().open().minProperties(1))
                .when(Schemas.object().open()).build();
        final ObjectSchema other = Schemas.object().property("type", Schemas.string()).oneOf(Schemas.object().open()).when(Schemas.object().open()).build();

        assertEquals(schema, same);
        assertEquals(schema.hashCode(), same.hashCode());
        assertEquals(schema.logic(), same.logic());
        assertEquals(schema.logic().hashCode(), same.logic().hashCode());
        assertNotEquals(schema, other, "another logic is another shape");
        assertEquals(schema, schema.toBuilder().build(), "toBuilder keeps the logic");
        assertEquals(schema.logic(), schema.toBuilder().build().logic());
        assertEquals(List.of(schema.logic().oneOf().getFirst(), schema.logic().oneOf().get(1), Schemas.string().build()),
                schema.toBuilder().oneOf(Schemas.string()).build().logic().oneOf(), "and a copy appends after it");
        assertTrue(schema.toString().contains("logic=Logic{oneOf=2, if}"), schema.toString());
        assertNotEquals(schema.logic(), (Object) "logic");
        final List<Schema> copies = new ArrayList<>();
        for (SchemaBuilder<?, ?> builder : List.of(Schemas.string(), Schemas.integer(), Schemas.number(), Schemas.bool(), Schemas.nul(), Schemas.enumOf("a"),
                Schemas.list(Schemas.string()), Schemas.tuple(Schemas.string().build()), Schemas.map(Schemas.string()), Schemas.any())) {
            final Schema plain = builder.build();
            final Schema built = builder.not(schema).build();
            copies.add(built);
            assertEquals(built.logic(), copy(built).logic(), () -> built.getClass().getSimpleName() + " copies its logic");
            assertNotEquals(plain, built, () -> built.getClass().getSimpleName() + " compares its logic");
        }
        assertEquals(10, copies.size());
    }

    private static Schema copy(Schema schema) {
        return switch (schema) {
            case StringSchema text -> text.toBuilder().build();
            case IntegerSchema integer -> integer.toBuilder().build();
            case NumberSchema number -> number.toBuilder().build();
            case BooleanSchema bool -> bool.toBuilder().build();
            case NullSchema nul -> nul.toBuilder().build();
            case EnumSchema enumeration -> enumeration.toBuilder().build();
            case ObjectSchema object -> object.toBuilder().build();
            case ArraySchema array -> array.toBuilder().build();
            case TupleSchema tuple -> tuple.toBuilder().build();
            case MapSchema dictionary -> dictionary.toBuilder().build();
            case AnySchema any -> any.toBuilder().build();
            case RefSchema ref -> ref.toBuilder().build();
            case ConstSchema constant -> constant.toBuilder().build();
        };
    }

    @Test
    void theLogicIsAnInPlaceEdgeOfTheModel() {
        final Schema part = Schemas.ref("A").build();
        final Schema schema = Schemas.object().property("x", Schemas.ref("A")).allOf(part).anyOf(part).oneOf(part).not(part).when(part).then(part)
                .otherwise(part).build();

        assertEquals(List.of("properties.x", "allOf[0]", "anyOf[0]", "oneOf[0]", "not", "if", "then", "else"),
                ModelGraph.children(schema).stream().map(ModelGraph.Child::location).toList(), "the logic after the keywords of the shape, in keyword order");
        assertEquals(List.of("allOf", "anyOf", "oneOf", "not", "if", "then", "else"),
                ModelGraph.children(schema).stream().filter(ModelGraph.Child::inPlace).map(ModelGraph.Child::keyword).toList(),
                "evaluated on the value itself");
        assertEquals(List.of("allOf", "1"), ModelGraph.children(Schemas.any().allOf(part, part).build()).get(1).segments(),
                "the segments of an extracted name");
        assertEquals(List.of("not"), ModelGraph.children(Schemas.any().not(part).build()).getFirst().segments());
        assertEquals(List.of("allOf[0]"),
                ModelGraph.inPlaceReferences(Schemas.any().allOf(part).build()).stream().map(ModelGraph.Reference::location).toList());
    }

    @Test
    void aReferenceInTheLogicMustResolve() {
        final InvalidSchemaException failure = assertThrows(InvalidSchemaException.class,
                () -> SchemaDocument.of(Schemas.any().then(Schemas.ref("Missing")).build()));

        assertEquals("then", failure.location());
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheCompositionGolden(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.composition()), "composition." + suffix(dialect) + ".json");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheConditionalGolden(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.conditional()), "conditional." + suffix(dialect) + ".json");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheNotGolden(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.not()), "not." + suffix(dialect) + ".json");
    }

    @Test
    void writesEachKeywordOfTheConditionEvenWithoutTheOthers() {
        final String written = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(SchemaDocument.of(Schemas.string().then(Schemas.string().minLength(1)).build()));

        assertTrue(written.contains("\"then\": {"), written);
        assertFalse(written.contains("\"if\""), written);
    }

    private static String suffix(Dialect dialect) {
        return dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12";
    }

    private static String location(SchemaBuilder<?, ?> builder) {
        return assertThrows(InvalidSchemaException.class, builder::build).location();
    }
}
