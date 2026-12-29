package re.neotamia.schema.fixtures;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;

/**
 * The models of spec 002 that the goldens, the data sets and the DSL equivalence share, one per golden case.
 *
 * <p>
 * The rules of {@link SampleModels} hold: no shape instance is shared, and every default follows its shape. The name of a case is the name of its golden files
 * ({@code golden/<case>.<dialect>.json}) and of its data sets ({@code datasets/<case>/}).
 */
public final class CoverageModels {

    private CoverageModels() {}

    /**
     * The cases of spec 002, by name, in the order of the phases.
     *
     * @return an unmodifiable map from the case name to its document, in a deterministic order
     */
    public static SequencedMap<String, SchemaDocument> all() {
        final SequencedMap<String, SchemaDocument> cases = new LinkedHashMap<>();
        cases.put("required-keys", requiredKeys());
        cases.put("dependencies", dependencies());
        cases.put("property-counts", propertyCounts());
        cases.put("keyword-order-object", keywordOrderObject());
        cases.put("composition", composition());
        cases.put("conditional", conditional());
        cases.put("not", not());
        cases.put("const", constant());
        cases.put("recursive-logic", recursiveLogic());
        cases.put("key-selection", keySelection());
        cases.put("reference-forms", referenceForms());
        cases.put("formats-regex", formatsRegex());
        return Collections.unmodifiableSequencedMap(cases);
    }

    /**
     * The {@code regex} format, an annotation of the model that the writer writes as a {@code format} in both dialects and that the validator checks as the
     * syntax of ECMA-262 2025 in Unicode mode (US3 scenarios 4 and 5, FR-021, FR-022).
     *
     * @return the document
     */
    public static SchemaDocument formatsRegex() {
        return SchemaDocument.builder().root(Schemas.object().property("regex", Schemas.string().format(StringFormat.REGEX))).build();
    }

    /**
     * The three compositions that spell a reference form of spec 001 (FR-042, research.md R8): a reference or {@code null}, a reference to a definition that
     * accepts {@code null} and not {@code null}, and in draft-07 the reference with neighbours.
     *
     * @return the document
     */
    public static SchemaDocument referenceForms() {
        return SchemaDocument.builder().define("Optional", Schemas.string().nullable(true)).define("Strict", Schemas.string().minLength(1))
                .root(Schemas.object().property("nullable", Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul()))
                        .property("excluded", Schemas.any().description("Never null").allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul())))
                        .property("neighbours", Schemas.any().title("Strict").allOf(Schemas.ref("Strict"))))
                .build();
    }

    /**
     * The plugin actions chosen by their {@code type} (US2 scenarios 7 and 8, FR-057): the example of contract json-schema-output, whose alternatives are
     * selected by the key {@code type}.
     *
     * @return the document
     */
    public static SchemaDocument keySelection() {
        return SchemaDocument.builder()
                .define("Sound", Schemas.object().requiredProperty("type", Schemas.constant("sound")).requiredProperty("volume", Schemas.number().minimum(0)))
                .define("Message", Schemas.object().requiredProperty("type", Schemas.constant("message")).requiredProperty("text", Schemas.string()))
                .root(Schemas.list(Schemas.any().oneOf(Schemas.ref("Sound"), Schemas.ref("Message")))).build();
    }

    /**
     * Logic through recursive references (US2 scenario 9): a tree is a non-empty text or a branch, a branch an object whose {@code left} subtree is required
     * and whose {@code right} one is optional.
     *
     * @return the document
     */
    public static SchemaDocument recursiveLogic() {
        return SchemaDocument.builder().define("Tree", Schemas.any().anyOf(Schemas.ref("Leaf"), Schemas.ref("Branch")))
                .define("Leaf", Schemas.string().minLength(1)).define("Branch", Schemas.object().property("left", Schemas.ref("Tree"))
                        .property("right", Schemas.ref("Tree")).allOf(Schemas.object().open().required("left")))
                .root(Schemas.ref("Tree")).build();
    }

    /**
     * Constants (US4 scenario 6, data-model.md {@code ConstSchema.value}): a text, an object written like a default, a boolean and a number that {@code 1.0}
     * matches.
     *
     * @return the document
     */
    public static SchemaDocument constant() {
        final Map<String, Object> point = new LinkedHashMap<>();
        point.put("x", 1L);
        point.put("y", List.of(2L, "b"));
        return SchemaDocument.builder().root(Schemas.object().property("version", Schemas.constant("v2")).property("origin", Schemas.constant(point))
                .property("enabled", Schemas.constant(true)).property("ratio", Schemas.constant(1L))).build();
    }

    /**
     * The compositions (US2 scenarios 1 to 3): a text or an object ({@code anyOf}), one of two texts that overlap ({@code oneOf}), an object whose own property
     * and two {@code allOf} members describe its keys, and an integer that carries its logic beside its own bounds.
     *
     * @return the document
     */
    public static SchemaDocument composition() {
        return SchemaDocument.builder().root(Schemas.object()
                .property("icon", Schemas.any().anyOf(Schemas.string(), Schemas.object().requiredProperty("name", Schemas.string())))
                .property("id", Schemas.any().oneOf(Schemas.string().maxLength(4), Schemas.string().pattern("^[a-z]+$")))
                .property("limits",
                        Schemas.object().open().property("min", Schemas.integer()).allOf(Schemas.object().open().property("min", Schemas.integer().minimum(0)),
                                Schemas.object().open().property("max", Schemas.integer().maximum(100))))
                .property("port", Schemas.integer().minimum(1).allOf(Schemas.integer().maximum(65535)))).build();
    }

    /**
     * The condition (US2 scenario 5): when {@code type} is {@code "sound"}, {@code volume} is required, otherwise {@code item} is; a {@code then} without
     * {@code if} and an {@code if} alone, kept and written, with no effect on the verdict.
     *
     * @return the document
     */
    public static SchemaDocument conditional() {
        return SchemaDocument.builder()
                .root(Schemas.object().property("type", Schemas.string()).property("volume", Schemas.number()).property("item", Schemas.string())
                        .property("legacy", Schemas.string().then(Schemas.string().minLength(3)))
                        .property("note", Schemas.string().when(Schemas.string().maxLength(2)))
                        .when(Schemas.object().open().property("type", Schemas.enumOf("sound")).required("type"))
                        .then(Schemas.object().open().required("volume")).otherwise(Schemas.object().open().required("item")))
                .build();
    }

    /**
     * The forbidden shapes (US2 scenario 4): a text that is not {@code "admin"}, a free value that is not a boolean, an integer that is not a well-known port.
     *
     * @return the document
     */
    public static SchemaDocument not() {
        return SchemaDocument.builder().root(Schemas.object().property("role", Schemas.string().not(Schemas.enumOf("admin")))
                .property("tag", Schemas.any().not(Schemas.bool())).property("port", Schemas.integer().not(Schemas.integer().maximum(1023)))).build();
    }

    /**
     * Required keys (US1 scenarios 1 and 2): two properties required by {@code required}, a third by {@code requiredProperty}, an open object that requires a
     * key it does not declare, and a closed object that requires one of its extra names.
     *
     * @return the document
     */
    public static SchemaDocument requiredKeys() {
        return SchemaDocument.builder()
                .root(Schemas.object().property("host", Schemas.string().minLength(1)).property("port", Schemas.integer().range(1, 65535))
                        .required("host", "port").requiredProperty("id", Schemas.string()).property("options", Schemas.object().open().required("mode"))
                        .property("meta", Schemas.object().allowExtra("$schema").required("$schema")).allowExtra("$schema"))
                .build();
    }

    /**
     * Dependencies between keys (US1 scenarios 3, 4 and 6): {@code ssl} requires two keys, {@code certificate} a shape of the whole object, and {@code proxy}
     * both a key and a shape, which draft-07 writes as one {@code dependencies} entry.
     *
     * @return the document
     */
    public static SchemaDocument dependencies() {
        return SchemaDocument.builder()
                .root(Schemas.object().property("ssl", Schemas.bool()).property("certificate", Schemas.string()).property("key", Schemas.string())
                        .property("port", Schemas.integer()).property("proxy", Schemas.string()).dependentRequired("ssl", "certificate", "key")
                        .dependentSchema("certificate", Schemas.object().open().property("key", Schemas.string().minLength(16)))
                        .dependentRequired("proxy", "port").dependentSchema("proxy", Schemas.object().open().property("port", Schemas.integer().minimum(1024))))
                .build();
    }

    /**
     * The number of properties of an object (US1 scenario 5): between one and three, and none at all.
     *
     * @return the document
     */
    public static SchemaDocument propertyCounts() {
        return SchemaDocument.builder().root(Schemas.object().property("tags", Schemas.object().open().minProperties(1).maxProperties(3)).property("empty",
                Schemas.object().open().maxProperties(0))).build();
    }

    /**
     * Every keyword of an object of phase 1 on one shape, given to the builder in another order than the one they are written in (R6, FR-042).
     *
     * @return the document
     */
    public static SchemaDocument keywordOrderObject() {
        final Map<String, Object> value = new LinkedHashMap<>();
        value.put("a", "x");
        value.put("b", 1L);
        value.put("c", 2L);
        final Map<String, Object> example = new LinkedHashMap<>();
        example.put("a", "y");
        example.put("b", 2L);
        example.put("c", 3L);
        return SchemaDocument.builder().root(Schemas.object().extension("x-order", 1).maxProperties(5).examples(example).defaultValue(value)
                .dependentSchema("b", Schemas.object().open().required("c")).dependentRequired("a", "b").minProperties(1).required("a")
                .additional(Schemas.integer().build()).property("a", Schemas.string()).description("Every keyword of an object of phase 1").title("Order"))
                .build();
    }
}
