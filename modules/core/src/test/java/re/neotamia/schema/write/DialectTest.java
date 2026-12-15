package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.testing.Golden;

/**
 * User Story 3: the same model written in 2020-12, where only the dialect keywords change (FR-010, FR-011).
 *
 * <p>Each golden case of {@code SchemaWriterTest} is written in both dialects: the 2020-12 text is compared
 * with its golden, and the two trees are compared after normalisation of the dialect keywords only — the
 * declaration, the keyword of the definitions, the reference, the form of a tuple, the deprecation and the
 * neighbours of a {@code $ref} — which is what "the dialect never changes the constraints expressed" means.
 */
class DialectTest {

    @Test
    void writesEachCaseAsIts202012Golden() {
        for (String name : SchemaWriterTest.GOLDEN_CASES) {
            final SchemaDocument document = SampleModels.all().get(name);
            Golden.assertMatches(SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(document), name + ".2020-12.json");
        }
    }

    @Test
    void declaresTheDialectAndTheDefinitionsOf202012() {
        final Map<String, Object> tree =
                SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(SampleModels.all().get("example"));

        assertEquals(
                List.of("$schema", "type", "properties", "additionalProperties", "$defs"),
                new ArrayList<>(tree.keySet()),
                "2020-12 declares itself and writes its definitions under `$defs`");
        assertEquals("https://json-schema.org/draft/2020-12/schema", tree.get("$schema"));
        assertFalse(tree.containsKey("definitions"), "no `definitions` in 2020-12");

        final String text =
                SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(SampleModels.all().get("example"));
        assertTrue(text.startsWith("{\n  \"$schema\": \"https://json-schema.org/draft/2020-12/schema\","), text);
        assertTrue(text.contains("\"$ref\": \"#/$defs/Server\""), "the references follow `$defs`");
        assertFalse(text.contains("#/definitions/"), "no draft-07 reference in 2020-12");
    }

    @Test
    void defaultsToDraft07() {
        final SchemaDocument document = SampleModels.all().get("all-shapes");

        assertEquals(Dialect.DRAFT_07, SchemaWriter.of(Dialect.defaultDialect()).dialect());
        assertEquals(
                SchemaWriter.draft07().toJson(document),
                SchemaWriter.of(Dialect.defaultDialect()).toJson(document),
                "no dialect chosen writes draft-07");
        assertTrue(
                SchemaWriter.of(Dialect.defaultDialect())
                        .toJson(document)
                        .startsWith("{\n  \"$schema\": \"http://json-schema.org/draft-07/schema#\","),
                "and declares draft-07");
    }

    @Test
    void writesTheDeprecationTheWayEachDialectExpects() {
        final SchemaDocument document = SampleModels.all().get("metadata");

        final Map<?, ?> draft07 = properties(SchemaWriter.draft07().toTree(document));
        final Map<?, ?> deprecated07 = assertInstanceOf(Map.class, draft07.get("deprecated"));
        assertFalse(deprecated07.containsKey("deprecated"), "draft-07 has no `deprecated` keyword");
        assertEquals("Deprecated.", deprecated07.get("deprecationMessage"));

        final Map<?, ?> fresh =
                properties(SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(document));
        final Map<?, ?> deprecated12 = assertInstanceOf(Map.class, fresh.get("deprecated"));
        assertEquals(
                List.of("deprecated", "deprecationMessage", "type"),
                new ArrayList<>(deprecated12.keySet()),
                "2020-12 writes the standard flag, then the message, in the order of the contract");
        assertEquals(Boolean.TRUE, deprecated12.get("deprecated"));
        assertEquals("Deprecated.", deprecated12.get("deprecationMessage"));
    }

    @Test
    void writesTheSameConstraintsInBothDialects() {
        for (String name : SchemaWriterTest.GOLDEN_CASES) {
            final SchemaDocument document = SampleModels.all().get(name);
            final Map<String, Object> draft07 = SchemaWriter.draft07().toTree(document);
            final Map<String, Object> draft202012 =
                    SchemaWriter.of(Dialect.DRAFT_2020_12).toTree(document);

            assertEquals(
                    asDraft07(draft07, true),
                    asDraft07(draft202012, true),
                    name + ": only the dialect keywords differ (FR-011)");
        }
    }

    private static Map<?, ?> properties(Map<String, Object> tree) {
        return assertInstanceOf(Map.class, tree.get("properties"));
    }

    /**
     * Rewrites a tree with the keywords of draft-07, and nothing else.
     *
     * <p>The five rows of the dialects table of the contract: the declaration is dropped, {@code $defs}
     * becomes {@code definitions}, the references follow, {@code prefixItems} and {@code items: false} become
     * {@code items} and {@code additionalItems: false}, {@code deprecated: true} disappears (draft-07 only
     * carries the message), and the neighbours of a {@code $ref} go back inside {@code allOf}.
     *
     * <p>Applied to both trees, so the comparison ignores the dialect and keeps everything else: on a
     * draft-07 tree it only drops the declaration. A key is only treated as a keyword where the grammar puts
     * one — {@code $schema} and {@code $defs} at the root, {@code deprecated} when it is the boolean flag —
     * because {@code example} has a property named {@code $schema} and {@code metadata} one named
     * {@code deprecated}.
     */
    private static Object asDraft07(Object value, boolean root) {
        if (value instanceof Map<?, ?> map) {
            final Map<String, Object> out = new LinkedHashMap<>();
            map.forEach((key, element) -> {
                switch ((String) key) {
                    case "$schema" -> {
                        if (!root) out.put("$schema", asDraft07(element, false));
                    }
                    case "$defs" -> {
                        if (root) {
                            out.put("definitions", asDraft07(element, false));
                        } else {
                            out.put("$defs", asDraft07(element, false));
                        }
                    }
                    case "deprecated" -> {
                        if (!Boolean.TRUE.equals(element)) out.put("deprecated", asDraft07(element, false));
                    }
                    case "prefixItems" -> out.put("items", asDraft07(element, false));
                    case "items" -> {
                        if (Boolean.FALSE.equals(element)) {
                            out.put("additionalItems", Boolean.FALSE);
                        } else {
                            out.put("items", asDraft07(element, false));
                        }
                    }
                    default -> out.put((String) key, asDraft07(element, false));
                }
            });
            final Object reference = out.remove("$ref");
            if (reference != null) {
                if (out.isEmpty()) {
                    out.put("$ref", reference);
                } else {
                    final List<Object> allOf = new ArrayList<>();
                    allOf.add(Map.of("$ref", reference));
                    final Object existing = out.remove("allOf");
                    if (existing instanceof List<?> list) allOf.addAll(list);
                    out.put("allOf", allOf);
                }
            }
            return out;
        }
        if (value instanceof List<?> list) {
            final List<Object> out = new ArrayList<>(list.size());
            list.forEach(element -> out.add(asDraft07(element, false)));
            return out;
        }
        if (value instanceof String text && text.startsWith("#/$defs/")) {
            return "#/definitions/" + text.substring("#/$defs/".length());
        }
        return value;
    }
}
