package re.neotamia.schema.testing;

import com.networknt.schema.Error;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The reference validator: networknt {@code json-schema-validator}, draft-07 and 2020-12 (research.md R2).
 *
 * <p>
 * Everything is local: the documents of the two dialects are the copies of {@code metaschemas/}, registered by their canonical URI, and the fetcher of remote
 * resources is disabled, so a schema that refers to a URI absent from the resources fails instead of opening a connection. The assertion of {@code format} is
 * enabled in both dialects, which is not the default in 2020-12. The patterns are read by {@link UnicodeRegularExpressionFactory}, so that {@code pattern},
 * {@code patternProperties} and the {@code regex} format follow ECMA-262 in Unicode mode in draft-07 too (research.md R21).
 */
public final class NetworkntReferenceValidator implements ReferenceValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String DRAFT_07_URI = "http://json-schema.org/draft-07/schema";
    private static final String DRAFT_2020_12_URI = "https://json-schema.org/draft/2020-12/schema";
    private static final String VOCABULARIES = "core,applicator,unevaluated,validation,meta-data,format-annotation,content";

    /**
     * Canonical URI to resource path, for the documents a schema of these dialects may designate.
     */
    private static final Map<String, String> DOCUMENTS = documents();

    private final SchemaRegistry registry;

    /**
     * Creates the adapter, with the meta-schemas of the test resources as the only reachable documents.
     */
    public NetworkntReferenceValidator() {
        final Map<String, String> schemas = new HashMap<>();
        DOCUMENTS.forEach((uri, resource) -> schemas.put(uri, JsonFixtures.readText(resource)));
        this.registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7,
                builder -> builder
                        .schemaRegistryConfig(SchemaRegistryConfig.builder().formatAssertionsEnabled(Boolean.TRUE)
                                .regularExpressionFactory(UnicodeRegularExpressionFactory.INSTANCE).build())
                        .schemas(schemas).schemaLoader(loader -> loader.fetchRemoteResources(false)));
    }

    @Override
    public List<String> validate(String schemaJson, String instanceJson) {
        final JsonNode schemaNode = MAPPER.readTree(schemaJson);
        refuseUnknownReferences(schemaNode);
        final JsonNode instanceNode = MAPPER.readTree(instanceJson);
        return messages(registry.getSchema(schemaNode).validate(instanceNode));
    }

    @Override
    public List<String> validateSchema(String schemaJson) {
        final JsonNode schemaNode = MAPPER.readTree(schemaJson);
        refuseUnknownReferences(schemaNode);
        final JsonNode metaSchemaNode = MAPPER.readTree(metaSchemaText(schemaNode));
        return messages(registry.getSchema(metaSchemaNode).validate(schemaNode));
    }

    /**
     * Refuses an absolute {@code $ref} that is not one of the documents of the resources.
     *
     * <p>
     * networknt would fetch it, or fail later, depending on when it needs the target: refusing it up front is what makes "no network access" a property of this
     * adapter and not of the patience of the library. A fragment reference ({@code #/definitions/x}) is not concerned.
     *
     * <p>
     * Only the schema positions are walked: a {@code $ref} inside {@code default}, {@code examples}, {@code const}, {@code enum} or an extension is data, and
     * the validator never resolves it.
     */
    private static void refuseUnknownReferences(JsonNode root) {
        final ArrayDeque<JsonNode> pending = new ArrayDeque<>();
        pending.add(root);
        while (!pending.isEmpty()) {
            final JsonNode node = pending.removeFirst();
            if (!node.isObject()) continue;
            node.properties().forEach(entry -> {
                final String keyword = entry.getKey();
                final JsonNode value = entry.getValue();
                if ("$ref".equals(keyword) && value.isString()) {
                    final String uri = withoutFragment(value.asString());
                    if (uri.contains("://") && !DOCUMENTS.containsKey(uri)) {
                        throw new IllegalArgumentException("The reference \"" + uri + "\" is not in the test resources.");
                    }
                } else if (SCHEMA_KEYWORDS.contains(keyword)) {
                    pending.add(value);
                } else if (SCHEMA_MAPS.contains(keyword) && value.isObject()) {
                    value.properties().forEach(inner -> pending.add(inner.getValue()));
                } else if (SCHEMA_LISTS.contains(keyword) && value.isArray()) {
                    value.values().forEach(pending::add);
                } else if (SCHEMA_OR_LIST.contains(keyword)) {
                    if (value.isArray()) {
                        value.values().forEach(pending::add);
                    } else {
                        pending.add(value);
                    }
                }
            });
        }
    }

    /**
     * The keywords whose value is a schema.
     */
    private static final Set<String> SCHEMA_KEYWORDS = Set.of("not", "if", "then", "else", "contains", "additionalProperties", "additionalItems",
            "unevaluatedItems", "unevaluatedProperties", "propertyNames", "contentSchema");

    /**
     * The keywords whose value is an object of schemas, by name.
     */
    private static final Set<String> SCHEMA_MAPS = Set.of("properties", "patternProperties", "definitions", "$defs", "dependentSchemas", "dependencies");

    /**
     * The keywords whose value is an array of schemas.
     */
    private static final Set<String> SCHEMA_LISTS = Set.of("allOf", "anyOf", "oneOf", "prefixItems");

    /**
     * The keywords whose value is a schema or an array of schemas.
     */
    private static final Set<String> SCHEMA_OR_LIST = Set.of("items");

    private static String metaSchemaText(JsonNode schemaNode) {
        final JsonNode declared = schemaNode.get("$schema");
        final String uri = declared == null ? DRAFT_07_URI : withoutFragment(declared.asString());
        final String resource = DOCUMENTS.get(uri);
        if (resource == null) {
            throw new IllegalArgumentException("The meta-schema \"" + uri + "\" is not in the test resources.");
        }
        return JsonFixtures.readText(resource);
    }

    private static String withoutFragment(String uri) {
        final int fragment = uri.indexOf('#');
        return fragment < 0 ? uri : uri.substring(0, fragment);
    }

    private static List<String> messages(List<Error> errors) {
        final List<String> messages = new ArrayList<>();
        errors.forEach(error -> messages.add(error.getInstanceLocation() + ": " + error.getMessage()));
        return messages;
    }

    private static Map<String, String> documents() {
        final Map<String, String> documents = new LinkedHashMap<>();
        documents.put(DRAFT_07_URI, "metaschemas/draft-07/schema.json");
        documents.put(DRAFT_2020_12_URI, "metaschemas/2020-12/schema.json");
        for (String vocabulary : VOCABULARIES.split(",")) {
            documents.put("https://json-schema.org/draft/2020-12/meta/" + vocabulary, "metaschemas/2020-12/meta/" + vocabulary + ".json");
        }
        return Map.copyOf(documents);
    }
}
