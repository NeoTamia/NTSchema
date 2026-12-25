package re.neotamia.schema.write;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.fixtures.CoverageModels;
import re.neotamia.schema.fixtures.SampleModels;
import re.neotamia.schema.internal.TreeWriter;
import re.neotamia.schema.testing.Golden;
import re.neotamia.schema.testing.JsonFixtures;

/**
 * The keyword order of research.md R6 and FR-042: one table, the list of contract json-schema-output "Keyword order", which keeps every keyword of spec 001 in
 * its relative place.
 */
class KeywordOrderTest {

    /** The list of the contract, keyword by keyword; {@code <extensions>} is the place of the extensions, in their order of addition. */
    private static final List<String> CONTRACT = List.of("$schema", "$id", "$anchor", "$dynamicAnchor", "$ref", "$dynamicRef", "$comment", "title",
            "description", "markdownDescription", "deprecated", "deprecationMessage", "readOnly", "writeOnly", "type", "const", "enum", "format", "pattern",
            "minLength", "maxLength", "contentEncoding", "contentMediaType", "contentSchema", "minimum", "exclusiveMinimum", "maximum", "exclusiveMaximum",
            "multipleOf", "properties", "patternProperties", "additionalProperties", "propertyNames", "required", "dependencies", "dependentRequired",
            "dependentSchemas", "minProperties", "maxProperties", "unevaluatedProperties", "prefixItems", "items", "additionalItems", "contains", "minContains",
            "maxContains", "minItems", "maxItems", "uniqueItems", "unevaluatedItems", "allOf", "anyOf", "oneOf", "not", "if", "then", "else", "default",
            "examples", "<extensions>", "definitions", "$defs");

    private static final Set<String> SCHEMA_MAPS = Set.of("properties", "patternProperties", "dependentSchemas", "definitions", "$defs");
    private static final Set<String> SCHEMA_LISTS = Set.of("prefixItems", "allOf", "anyOf", "oneOf");
    private static final Set<String> SCHEMAS = Set.of("additionalProperties", "additionalItems", "propertyNames", "contains", "not", "if", "then", "else",
            "unevaluatedProperties", "unevaluatedItems", "contentSchema");

    @Test
    void theOrderOfTheWriterIsTheOneOfTheContract() {
        assertEquals(CONTRACT, TreeWriter.keywordOrder());
    }

    static List<String> goldens() {
        return MetaSchemaConformanceTest.goldenFileNames();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("goldens")
    void everyObjectOfEveryGoldenFollowsTheOrder(String golden) {
        final List<String> problems = new ArrayList<>();
        walk(JsonFixtures.read("golden/" + golden), "$", problems);

        assertEquals(List.of(), problems, golden);
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void writesEveryKeywordOfAnObjectAtItsPlace(Dialect dialect) {
        Golden.assertMatches(SchemaWriter.of(dialect).toJson(CoverageModels.keywordOrderObject()), "keyword-order-object." + suffix(dialect) + ".json");
    }

    @ParameterizedTest
    @EnumSource(Dialect.class)
    void stillWritesEveryGoldenOfSpec001ByteForByte(Dialect dialect) {
        final List<String> cases = new ArrayList<>(SchemaWriterTest.GOLDEN_CASES);
        cases.addAll(DefinitionsTest.CASES);
        for (String name : cases) {
            final SchemaDocument document = SampleModels.all().get(name);
            Golden.assertMatches(SchemaWriter.of(dialect).toJson(document), name + "." + suffix(dialect) + ".json");
        }
    }

    private static String suffix(Dialect dialect) {
        return dialect == Dialect.DRAFT_07 ? "draft-07" : "2020-12";
    }

    /** Checks the order of the keywords of a schema object, then of every schema it holds. */
    private static void walk(Object schema, String where, List<String> problems) {
        if (!(schema instanceof Map<?, ?> object)) return;
        int previous = -1;
        String previousKey = null;
        for (Map.Entry<?, ?> entry : object.entrySet()) {
            final String key = (String) entry.getKey();
            final int rank = rank(key);
            if (rank < previous) problems.add(where + ": " + key + " after " + previousKey);
            previous = rank;
            previousKey = key;
            final Object value = entry.getValue();
            if (SCHEMA_MAPS.contains(key) && value instanceof Map<?, ?> map) {
                map.forEach((name, child) -> walk(child, where + "." + key + "." + name, problems));
            } else if (SCHEMA_LISTS.contains(key) && value instanceof List<?> list) {
                for (int index = 0; index < list.size(); index++) walk(list.get(index), where + "." + key + "[" + index + "]", problems);
            } else if ("items".equals(key) && value instanceof List<?> list) {
                for (int index = 0; index < list.size(); index++) walk(list.get(index), where + ".items[" + index + "]", problems);
            } else if ("dependencies".equals(key) && value instanceof Map<?, ?> map) {
                map.forEach((name, child) -> walk(child, where + ".dependencies." + name, problems));
            } else if (SCHEMAS.contains(key) || "items".equals(key)) {
                walk(value, where + "." + key, problems);
            }
        }
    }

    private static int rank(String keyword) {
        final int rank = CONTRACT.indexOf(keyword);
        return rank >= 0 ? rank : CONTRACT.indexOf("<extensions>");
    }
}
