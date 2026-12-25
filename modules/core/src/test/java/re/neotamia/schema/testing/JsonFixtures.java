package re.neotamia.schema.testing;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reader of the JSON files of the test resources, as the generic value of the data model.
 *
 * <p>
 * Jackson is a test dependency only: the library itself never reads nor writes JSON. The value produced here follows the table "Generic JSON value" of
 * {@code specs/001-schema-model-validation/data-model.md}: a {@link LinkedHashMap} for an object (the order of the file), an {@link ArrayList} for a list, a
 * {@link String}, an {@link Integer}, a {@link Long} or a {@link BigInteger} for a whole number, a {@link Double} for a decimal (as the reader of night-config
 * produces), a {@link Boolean} or {@code null}.
 */
public final class JsonFixtures {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JsonFixtures() {}

    /**
     * Reads a JSON object of the test resources as a generic value.
     *
     * @param resource path of the resource, relative to the root of the test resources
     * @return the object, as a {@link Map} whose iteration order is the one of the file
     */
    public static Map<String, Object> read(String resource) {
        return asObject(MAPPER.readTree(readText(resource)), resource);
    }

    /**
     * Writes a generic value as a JSON text, for a reference validator.
     *
     * @param value a value of the generic model
     * @return the JSON text
     */
    public static String write(Object value) {
        return MAPPER.writeValueAsString(value);
    }

    /**
     * Reads a JSON array of the test resources as a list of generic values.
     *
     * @param resource path of the resource, relative to the root of the test resources
     * @return the items, in the order of the file
     */
    public static List<Object> readList(String resource) {
        final JsonNode root = MAPPER.readTree(readText(resource));
        if (!root.isArray()) {
            throw new IllegalArgumentException("The test resource \"" + resource + "\" is not a JSON array.");
        }
        final List<Object> items = new ArrayList<>();
        root.values().forEach(element -> items.add(asValue(element)));
        return items;
    }

    /**
     * Reads a JSON text as a generic value.
     *
     * @param json the text of any JSON value
     * @return the value: a {@link Map} in the order of the text, a {@link List}, a text, a boolean, a number or {@code null}
     */
    public static Object parse(String json) {
        return asValue(MAPPER.readTree(json));
    }

    /**
     * Reads a JSON file of the test resources as a text, without interpreting it.
     *
     * @param resource path of the resource, relative to the root of the test resources
     * @return the content of the file, decoded as UTF-8
     */
    public static String readText(String resource) {
        try (InputStream stream = JsonFixtures.class.getClassLoader().getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalArgumentException("Missing test resource \"" + resource + "\".");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the test resource \"" + resource + "\".", e);
        }
    }

    private static Map<String, Object> asObject(JsonNode node, String resource) {
        if (!node.isObject()) {
            throw new IllegalArgumentException("The test resource \"" + resource + "\" is not a JSON object.");
        }
        final Map<String, Object> object = new LinkedHashMap<>();
        node.properties().forEach(entry -> object.put(entry.getKey(), asValue(entry.getValue())));
        return object;
    }

    private static Object asValue(JsonNode node) {
        if (node.isObject()) {
            final Map<String, Object> object = new LinkedHashMap<>();
            node.properties().forEach(entry -> object.put(entry.getKey(), asValue(entry.getValue())));
            return object;
        }
        if (node.isArray()) {
            final List<Object> list = new ArrayList<>();
            node.values().forEach(element -> list.add(asValue(element)));
            return list;
        }
        if (node.isString()) return node.stringValue();
        if (node.isBoolean()) return node.booleanValue();
        if (node.isNull()) return null;
        if (node.isIntegralNumber()) {
            if (node.canConvertToInt()) return node.intValue();
            if (node.canConvertToLong()) return node.longValue();
            return node.bigIntegerValue();
        }
        return node.doubleValue();
    }
}
