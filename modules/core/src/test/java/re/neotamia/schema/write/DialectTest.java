package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.testing.NetworkntReferenceValidator;

/**
 * User Story 3: the same model written in 2020-12, where only the dialect keywords change (FR-010, FR-011).
 *
 * <p>
 * Every case of {@code SampleModels} is written in both dialects: the 2020-12 text of a case that has a golden is compared with it, and the two trees are
 * compared after normalisation of the dialect keywords only — the declaration, the keyword of the definitions, the reference, the form of a tuple, the
 * deprecation and the neighbours of a {@code $ref} — which is what "the dialect never changes the constraints expressed" means.
 *
 * <p>
 * The comparison is only worth its name if the normalisation is strict: it walks the two trees in their own grammar (see {@link #asDraft07(Map)}), and it
 * refuses a tree that carries a keyword of the other dialect instead of collapsing it onto the expected one. {@link #refusesThe202012TreesThatAreNot202012()}
 * feeds it the shapes such a bug would produce. The two trees are compared with their key order (see {@link #ordered(Object)}), since the order of the keywords
 * is part of the contract: the normalisation puts each rewritten keyword where draft-07 writes it.
 */
class DialectTest {

    /**
     * The keywords draft-07 writes before the {@code allOf} that holds a reference with neighbours: the identifier of the root and the leading metadata
     * (json-schema-output contract, "Keyword order").
     */
    private static final Set<String> BEFORE_ALL_OF = Set.of("$id", "title", "description", "markdownDescription", "deprecationMessage");

    @Test
    void writesEachCaseAsIts202012Golden() {
        for (String name : SchemaWriterTest.GOLDEN_CASES) {
            final SchemaDocument document = SampleModels.all().get(name);
            Golden.assertMatches(SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document), name + ".2020-12.json");
        }
    }

    @Test
    void declaresTheDialectAndTheDefinitionsOf202012() {
        final Map<String, Object> tree = SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(SampleModels.all().get("example"));

        assertEquals(List.of("$schema", "type", "properties", "additionalProperties", "$defs"), new ArrayList<>(tree.keySet()),
                "2020-12 declares itself and writes its definitions under `$defs`");
        assertEquals("https://json-schema.org/draft/2020-12/schema", tree.get("$schema"));
        assertFalse(tree.containsKey("definitions"), "no `definitions` in 2020-12");

        final String text = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(SampleModels.all().get("example"));
        assertTrue(text.startsWith("{\n  \"$schema\": \"https://json-schema.org/draft/2020-12/schema\","), text);
        assertTrue(text.contains("\"$ref\": \"#/$defs/Server\""), "the references follow `$defs`");
        assertFalse(text.contains("#/definitions/"), "no draft-07 reference in 2020-12");
    }

    @Test
    void defaultsToDraft07() {
        final SchemaDocument document = SampleModels.all().get("all-shapes");

        assertEquals(Dialect.DRAFT_07, SchemaWriter.of(Dialect.defaultDialect()).dialect());
        assertEquals(SchemaWriter.draft07().toJson(document), SchemaWriter.of(Dialect.defaultDialect()).toJson(document), "no dialect chosen writes draft-07");
        assertTrue(SchemaWriter.of(Dialect.defaultDialect()).toJson(document).startsWith("{\n  \"$schema\": \"http://json-schema.org/draft-07/schema#\","),
                "and declares draft-07");
    }

    @Test
    void writesTheDeprecationTheWayEachDialectExpects() {
        final SchemaDocument document = SampleModels.all().get("metadata");

        final Map<?, ?> draft07 = properties(SchemaWriter.draft07().toTree(document));
        final Map<?, ?> deprecated07 = assertInstanceOf(Map.class, draft07.get("deprecated"));
        assertFalse(deprecated07.containsKey("deprecated"), "draft-07 has no `deprecated` keyword");
        assertEquals("Deprecated.", deprecated07.get("deprecationMessage"));

        final Map<?, ?> fresh = properties(SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(document));
        final Map<?, ?> deprecated12 = assertInstanceOf(Map.class, fresh.get("deprecated"));
        assertEquals(List.of("deprecated", "deprecationMessage", "type"), new ArrayList<>(deprecated12.keySet()),
                "2020-12 writes the standard flag, then the message, in the order of the contract");
        assertEquals(Boolean.TRUE, deprecated12.get("deprecated"));
        assertEquals("Deprecated.", deprecated12.get("deprecationMessage"));
    }

    @Test
    void writesTheSameConstraintsInBothDialects() {
        for (Map.Entry<String, SchemaDocument> entry : SampleModels.all().entrySet()) {
            final SchemaDocument document = entry.getValue();

            assertEquals(ordered(withoutDeclaration(SchemaWriter.draft07().toTree(document))),
                    ordered(asDraft07(SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(document))),
                    entry.getKey() + ": only the dialect keywords differ (FR-011), in the same key order");
        }
    }

    @Test
    void ordersTheRootReferenceAfterTheIdentifierAndBeforeTheMetadataOf202012() {
        final SchemaDocument document = SchemaDocument.builder().id("https://example.com/root.schema.json")
                .define("Node", Schemas.object().property("name", Schemas.string())).root(Schemas.ref("Node").title("A node")).build();

        assertEquals(List.of("$schema", "$id", "$ref", "title", "$defs"), new ArrayList<>(SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(document).keySet()),
                "the keyword order of the contract: `$ref` after the identifier, the definitions last");

        assertEquals(List.of("$schema", "$id", "title", "allOf", "definitions"), new ArrayList<>(SchemaWriter.draft07().toTree(document).keySet()),
                "draft-07 keeps the metadata before the `allOf` that holds the reference");
    }

    /**
     * SC-001 for the one identifier form the model admits with a {@code #}: the 2020-12 meta-schema allows an empty fragment ({@code ^[^#]*#?$}) and refuses a
     * non-empty one, which the model refuses at {@code build()}.
     */
    @Test
    void writesAnIdentifierWithAnEmptyFragmentThatTheMetaSchemaOfEachDialectAccepts() {
        final NetworkntReferenceValidator validator = new NetworkntReferenceValidator();
        final SchemaDocument document = SchemaDocument.builder().id("https://example.com/a.json#")
                .define("Node", Schemas.object().property("name", Schemas.string())).root(Schemas.ref("Node").title("A node")).build();

        for (Dialect dialect : Dialect.values()) {
            final String text = SchemaWriter.of(dialect).toJson(document);

            assertTrue(text.contains("\"$id\": \"https://example.com/a.json#\""), dialect + ": the identifier is written as given");
            assertEquals(List.of(), validator.validateSchema(text), dialect + ": accepted by the meta-schema of its dialect");
        }

        final String anchored = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document).replace("a.json#\"", "a.json#anchor\"");
        assertNotEquals(List.of(), validator.validateSchema(anchored), "the meta-schema of 2020-12 does check the fragment of `$id`");
    }

    /**
     * The normalisation must not hide a wrong 2020-12 output: a tree that carries a keyword of draft-07, or that drops a keyword of its own dialect, is refused
     * instead of being rewritten onto the expected shape.
     */
    @Test
    void refusesThe202012TreesThatAreNot202012() {
        assertRefused(tree("type", "array", "prefixItems", List.of(tree("type", "string")), "items", false, "additionalItems", false),
                "an open tuple: `additionalItems` is a draft-07 keyword");
        assertRefused(tree("type", "array", "items", List.of(tree("type", "string"))), "an array-valued `items`, which only draft-07 has");
        assertRefused(tree("type", "array", "prefixItems", List.of(tree("type", "string"))), "a tuple that does not close with `items: false`");
        assertRefused(tree("type", "string", "deprecationMessage", "Gone."), "a deprecation message without the standard flag");
        assertRefused(tree("type", "string", "deprecated", true), "the standard flag without a message");
        assertRefused(tree("type", "object", "definitions", tree()), "`definitions`, written `$defs` in 2020-12");
        assertRefused(tree("properties", tree("a", tree("$ref", "#/definitions/Server"))), "a reference that still points into `#/definitions/`");
        assertRefused(tree("$ref", "#/$defs/Server", "allOf", List.of(tree("not", tree("type", "null")))),
                "a `$ref` with neighbours while the object already carries an `allOf`");
        assertRefused(tree("description", "A server", "$ref", "#/$defs/Server"), "a `$ref` written after its neighbours, whereas 2020-12 writes it first");
    }

    @Test
    void comparesTheKeyOrder() {
        assertEquals(ordered(tree("a", 1, "b", tree("c", 2))), ordered(tree("a", 1, "b", tree("c", 2))));
        assertNotEquals(ordered(tree("a", 1, "b", 2)), ordered(tree("b", 2, "a", 1)), "two trees with the same entries in another order are not the same text");
        assertNotEquals(ordered(tree("a", List.of(tree("b", 1, "c", 2)))), ordered(tree("a", List.of(tree("c", 2, "b", 1)))),
                "nor are two lists whose objects differ by their order only");
    }

    @Test
    void normalisesTheDialectKeywordsOfAKnownTree() {
        assertEquals(
                ordered(tree("$id", "https://example.com/a.json", "title", "A", "allOf", List.of(tree("$ref", "#/definitions/Server")), "definitions",
                        tree("Server", tree("type", "object")))),
                ordered(asDraft07(tree("$schema", "https://json-schema.org/draft/2020-12/schema", "$id", "https://example.com/a.json", "$ref", "#/$defs/Server",
                        "title", "A", "$defs", tree("Server", tree("type", "object"))))),
                "the declaration is dropped, `$defs` renamed, the reference rewritten, and a `$ref` with "
                        + "neighbours moved into `allOf`, after the metadata and before the definitions");
        assertEquals(ordered(tree("description", "A server", "allOf", List.of(tree("$ref", "#/definitions/Server")), "default", tree(), "x-order", 1L)),
                ordered(asDraft07(tree("$ref", "#/$defs/Server", "description", "A server", "default", tree(), "x-order", 1L))),
                "the `allOf` of a reference goes between the head and the tail of its metadata");
        assertEquals(ordered(tree("type", "array", "items", List.of(tree("type", "string")), "additionalItems", false, "minItems", 1L)),
                ordered(asDraft07(tree("type", "array", "prefixItems", List.of(tree("type", "string")), "items", false, "minItems", 1L))),
                "the tuple of 2020-12 becomes `items` plus `additionalItems: false`, in place");
        assertEquals(ordered(tree("type", "string", "description", "a text", "default", "#/$defs/kept")),
                ordered(asDraft07(tree("type", "string", "description", "a text", "default", "#/$defs/kept"))),
                "a value of `default` is data: it is never rewritten");
    }

    private static void assertRefused(Map<String, Object> broken, String what) {
        assertThrows(AssertionError.class, () -> asDraft07(broken), what);
    }

    private static Map<?, ?> properties(Map<String, Object> tree) {
        return assertInstanceOf(Map.class, tree.get("properties"));
    }

    private static Map<String, Object> tree(Object... keysAndValues) {
        final Map<String, Object> out = new LinkedHashMap<>();
        for (int index = 0; index < keysAndValues.length; index += 2) {
            out.put((String) keysAndValues[index], keysAndValues[index + 1]);
        }
        return out;
    }

    /**
     * A value with the order of its keys made explicit: an object becomes the list of its {@code [key, value]} pairs, recursively, so that {@code assertEquals}
     * compares the order {@code Map.equals} ignores.
     */
    private static Object ordered(Object value) {
        if (value instanceof Map<?, ?> map) {
            final List<Object> entries = new ArrayList<>(map.size());
            map.forEach((key, element) -> entries.add(Arrays.asList(key, ordered(element))));
            return entries;
        }
        if (value instanceof List<?> list) {
            final List<Object> elements = new ArrayList<>(list.size());
            list.forEach(element -> elements.add(ordered(element)));
            return elements;
        }
        return value;
    }

    /** A draft-07 tree without its declaration, which is the one keyword the dialect is expected to change. */
    private static Map<String, Object> withoutDeclaration(Map<String, Object> tree) {
        final Map<String, Object> out = new LinkedHashMap<>(tree);
        out.remove("$schema");
        return out;
    }

    /**
     * Rewrites a 2020-12 tree with the keywords of draft-07, and nothing else.
     *
     * <p>
     * The six rows of the dialects table of the contract: the declaration is dropped, {@code $defs} becomes {@code definitions}, the references follow,
     * {@code prefixItems} plus {@code items: false} become {@code items} plus {@code additionalItems: false}, {@code deprecated: true} disappears (draft-07
     * only carries the message), and the neighbours of a {@code $ref} go back inside {@code allOf}.
     *
     * <p>
     * The tree is walked in its own grammar, so that a key is only read as a keyword where a keyword can stand: {@code properties} and {@code $defs} map names
     * to schemas, {@code items}, {@code additionalProperties} and {@code not} hold a schema, {@code prefixItems}, {@code allOf} and {@code anyOf} hold lists of
     * schemas, and everything else — {@code default}, {@code examples}, {@code enum}, an extension — is data, copied as it is and never rewritten. A boolean is
     * a schema, which is how {@code example} writes the property named {@code $schema}.
     *
     * <p>
     * The rewritten keywords take the place draft-07 gives them: {@code items} and {@code additionalItems} that of {@code prefixItems}, and the {@code allOf}
     * of a reference the place after the identifier and the leading metadata, before the default, the examples, the extensions and the definitions.
     *
     * <p>
     * A keyword of draft-07 met in this tree, a tuple that is not closed by {@code items: false}, a deprecation flag that does not match its message, a
     * {@code $ref} that does not come first (after the declaration and the identifier), or a {@code $ref} that cannot be moved into an {@code allOf} is
     * refused: the comparison must fail rather than compare two normalised trees that agree on the wrong thing.
     */
    private static Object asDraft07(Map<String, Object> tree) {
        return schema(tree, true);
    }

    private static Object schema(Object value, boolean root) {
        if (value instanceof Boolean) return value;
        if (!(value instanceof Map<?, ?> map)) {
            throw new AssertionError("A schema is an object or a boolean, not " + value);
        }
        final Map<String, Object> out = new LinkedHashMap<>();
        boolean deprecated = false;
        String reference = null;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            final String keyword = (String) entry.getKey();
            final Object child = entry.getValue();
            if ("$ref".equals(keyword) && !out.keySet().stream().allMatch("$id"::equals)) {
                throw new AssertionError("2020-12 writes `$ref` before its neighbours: " + map);
            }
            switch (keyword) {
                case "$schema" -> {
                    if (!root) {
                        throw new AssertionError("`$schema` is only declared at the root: " + map);
                    }
                }
                case "$defs" -> out.put("definitions", namedSchemas(child));
                case "definitions" -> throw new AssertionError("2020-12 writes its definitions under `$defs`, not `definitions`: " + map);
                case "additionalItems" -> throw new AssertionError("2020-12 closes a tuple with `items: false`, not `additionalItems`: " + map);
                case "prefixItems" -> out.put("prefixItems", schemas(child));
                case "items" -> out.put("items", itemsOf(child));
                case "properties" -> out.put("properties", namedSchemas(child));
                case "additionalProperties", "not" -> out.put(keyword, schema(child, false));
                case "allOf", "anyOf" -> out.put(keyword, schemas(child));
                case "deprecated" -> {
                    if (!Boolean.TRUE.equals(child)) {
                        throw new AssertionError("`deprecated` is the standard flag, that is `true`: " + map);
                    }
                    deprecated = true;
                }
                case "$ref" -> reference = definitionReference(child);
                default -> out.put(keyword, child);
            }
        }
        if (out.containsKey("prefixItems")) {
            if (!Boolean.FALSE.equals(out.get("items"))) {
                throw new AssertionError("2020-12 closes a tuple with `items: false`: " + map);
            }
            final Map<String, Object> tuple = new LinkedHashMap<>();
            out.forEach((keyword, child) -> {
                if ("prefixItems".equals(keyword)) {
                    tuple.put("items", child);
                    tuple.put("additionalItems", Boolean.FALSE);
                } else if (!"items".equals(keyword)) {
                    tuple.put(keyword, child);
                }
            });
            out.clear();
            out.putAll(tuple);
        } else if (Boolean.FALSE.equals(out.get("items"))) {
            throw new AssertionError("`items: false` only closes the `prefixItems` of a tuple: " + map);
        }
        if (deprecated != out.containsKey("deprecationMessage")) {
            throw new AssertionError("`deprecated: true` comes exactly with `deprecationMessage`: " + map);
        }
        if (reference == null) return out;
        if (out.isEmpty()) {
            final Map<String, Object> bare = new LinkedHashMap<>();
            bare.put("$ref", reference);
            return bare;
        }
        if (out.containsKey("allOf") || out.containsKey("anyOf")) {
            throw new AssertionError("a `$ref` with neighbours cannot also carry an `allOf` or an `anyOf`: " + map);
        }
        final Map<String, Object> holder = new LinkedHashMap<>();
        holder.put("$ref", reference);
        final Map<String, Object> wrapped = new LinkedHashMap<>();
        out.forEach((keyword, child) -> {
            if (!wrapped.containsKey("allOf") && !BEFORE_ALL_OF.contains(keyword)) {
                wrapped.put("allOf", List.of(holder));
            }
            wrapped.put(keyword, child);
        });
        wrapped.putIfAbsent("allOf", List.of(holder));
        return wrapped;
    }

    private static Object itemsOf(Object value) {
        if (value instanceof Boolean) return value;
        if (value instanceof List<?>) {
            throw new AssertionError("2020-12 has no array-valued `items`: " + value);
        }
        return schema(value, false);
    }

    private static List<Object> schemas(Object value) {
        if (!(value instanceof List<?> list)) {
            throw new AssertionError("A list of schemas, not " + value);
        }
        final List<Object> out = new ArrayList<>(list.size());
        list.forEach(element -> out.add(schema(element, false)));
        return out;
    }

    private static Map<String, Object> namedSchemas(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            throw new AssertionError("A map from names to schemas, not " + value);
        }
        final Map<String, Object> out = new LinkedHashMap<>();
        map.forEach((name, element) -> out.put((String) name, schema(element, false)));
        return out;
    }

    private static String definitionReference(Object value) {
        if (!(value instanceof String text) || !text.startsWith("#/$defs/")) {
            throw new AssertionError("A 2020-12 reference is `#/$defs/<name>`, not " + value);
        }
        return "#/definitions/" + text.substring("#/$defs/".length());
    }
}
