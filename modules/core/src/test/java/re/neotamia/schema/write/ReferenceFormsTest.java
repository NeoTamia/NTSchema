package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import re.neotamia.schema.SchemaBuilder;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.Validator;

/**
 * The compositions written as the reference of spec 001 they spell (FR-042, research.md R8, contract json-schema-output "Compositions in the shape of a
 * reference form of spec 001"): reading the text back gives the reference, and writing the reference gives the text again.
 */
class ReferenceFormsTest {

    /** A document whose root is the given shape, with {@code Optional} (accepts {@code null}) and {@code Strict} (refuses it). */
    private static String written(SchemaBuilder<?, ?> root, Dialect dialect) {
        return SchemaWriter.of(dialect).toJson(document(root));
    }

    private static SchemaDocument document(SchemaBuilder<?, ?> root) {
        return SchemaDocument.builder().define("Optional", Schemas.string().nullable(true)).define("Strict", Schemas.string().minLength(1)).root(root).build();
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesAnAlternativeOfAReferenceAndNullAsANullableReference(Dialect dialect) {
        assertEquals(written(Schemas.ref("Optional").nullable(true), dialect), written(Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul()), dialect),
                "the inner reference is bare, although alone it would exclude the null its target accepts");
        assertEquals(written(Schemas.ref("Strict").nullable(true), dialect), written(Schemas.any().anyOf(Schemas.ref("Strict"), Schemas.nul()), dialect));
        assertEquals(written(Schemas.ref("Optional").nullable(true).title("T").description("D"), dialect),
                written(Schemas.any().title("T").description("D").anyOf(Schemas.ref("Optional"), Schemas.nul()), dialect),
                "with the metadata of the free shape");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesAReferenceAndNotNullAsAReferenceToATargetThatAcceptsNull(Dialect dialect) {
        assertEquals(written(Schemas.ref("Optional"), dialect),
                written(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul())), dialect));
        assertEquals(written(Schemas.ref("Optional").title("T"), dialect),
                written(Schemas.any().title("T").allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul())), dialect));
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheReferenceWithNeighboursOfDraft07(Dialect dialect) {
        final String composition = written(Schemas.any().title("T").allOf(Schemas.ref("Strict")), dialect);
        if (dialect == Dialect.DRAFT_07) {
            assertEquals(written(Schemas.ref("Strict").title("T"), dialect), composition);
        } else {
            assertNotEquals(written(Schemas.ref("Strict").title("T"), dialect), composition, "2020-12 writes the neighbours of a reference beside it");
        }
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesAnyOtherCompositionAsItIs(Dialect dialect) {
        // The inner reference to Optional keeps its own exclusion of null, an allOf, whenever the composition is not one of the forms.
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.ref("Optional").title("R"), Schemas.nul()), dialect), "a reference with metadata is not bare");
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul().title("N")), dialect), "nor is a null with metadata");
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.nul(), Schemas.ref("Optional")), dialect), "the order is the one of the form");
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul(), Schemas.nul()), dialect), "and so is the number of alternatives");
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul()).not(Schemas.integer()), dialect), "nor with more logic");
        assertEquals(1, allOfs(Schemas.string().anyOf(Schemas.ref("Optional"), Schemas.nul()), dialect), "only a free shape spells a reference");
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.string()), dialect), "the second alternative is null");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul().title("N"))), dialect),
                "nor a null with metadata in the second form");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().title("A").not(Schemas.nul())), dialect),
                "nor a free shape with metadata");
        assertEquals(3, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()).allOf(Schemas.any())), dialect),
                "nor a free shape with more logic");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.string())), dialect), "nor another forbidden shape");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.string()), dialect), "nor another second member");
        assertTrue(written(Schemas.any().allOf(Schemas.ref("Optional").nullable(true), Schemas.any().not(Schemas.nul())), dialect).contains("\"anyOf\""),
                "a nullable reference is not bare");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()).anyOf(Schemas.any())), dialect),
                "nor a free shape with more logic than not");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().anyOf(Schemas.nul())), dialect), "nor a free shape without not");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()).oneOf(Schemas.any())), dialect));
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()).when(Schemas.any())), dialect));
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()).then(Schemas.any())), dialect));
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()).otherwise(Schemas.any())), dialect));
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul().not(Schemas.integer()))), dialect),
                "nor a null with logic");
        assertEquals(1, allOfs(Schemas.any().allOf(Schemas.ref("Strict"), Schemas.any().not(Schemas.nul())), dialect),
                "a reference to a definition that refuses null is the form of nothing: written as it is");
        assertEquals(2, allOfs(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul())).anyOf(Schemas.string()), dialect),
                "nor with an anyOf beside");
        assertEquals(1, allOfs(Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul()).allOf(Schemas.any()), dialect) - 1, "nor with an allOf beside");
        final var reused = Schemas.nul().build();
        assertEquals(1,
                SchemaWriter.of(dialect).toJson(SchemaDocument.builder().define("Optional", Schemas.string().nullable(true))
                        .root(Schemas.object().property("a", Schemas.any().anyOf(Schemas.ref("Optional").build(), reused)).property("b", reused)).build())
                        .split("\"allOf\"", -1).length - 1,
                "a null the plan writes as a definition is not bare");
    }

    /** The number of {@code allOf} keywords of the written document. */
    private static Integer allOfs(SchemaBuilder<?, ?> root, Dialect dialect) {
        return written(root, dialect).split("\"allOf\"", -1).length - 1;
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesTheGolden(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.referenceForms()),
                "reference-forms." + (dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12") + ".json");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void keepsTheReportOfAComposition(Dialect dialect) {
        assertEquals(Category.NO_ALTERNATIVE_MATCHES,
                Validator.of(document(Schemas.any().anyOf(Schemas.ref("Strict"), Schemas.nul()))).validate(42).anomalies().getFirst().category(),
                "the validator still validates the composition as a composition");
        assertEquals(Category.WRONG_TYPE, Validator.of(document(Schemas.ref("Strict").nullable(true))).validate(42).anomalies().getFirst().category(),
                "where the reference reports the anomaly of its target");
        assertEquals(List.of(Category.MISSING_VALUE, Category.FORBIDDEN_SHAPE),
                Validator.of(document(Schemas.any().allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul())))).validate(null).anomalies().stream()
                        .map(Anomaly::category).toList(),
                "each member reports, where the reference reports its missing-value alone");
    }
}
