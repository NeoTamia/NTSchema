package re.neotamia.schema.fixtures;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;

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
        return Collections.unmodifiableSequencedMap(cases);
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
