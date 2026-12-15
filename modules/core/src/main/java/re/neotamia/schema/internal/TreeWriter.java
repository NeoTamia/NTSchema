package re.neotamia.schema.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import re.neotamia.schema.AnySchema;
import re.neotamia.schema.ArraySchema;
import re.neotamia.schema.BooleanSchema;
import re.neotamia.schema.EnumSchema;
import re.neotamia.schema.IntegerSchema;
import re.neotamia.schema.MapSchema;
import re.neotamia.schema.Metadata;
import re.neotamia.schema.NullSchema;
import re.neotamia.schema.NumberSchema;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.RefSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.StringSchema;
import re.neotamia.schema.TupleSchema;
import re.neotamia.schema.write.Dialect;

/**
 * The traversal of a model that produces the generic tree of a JSON Schema document.
 *
 * <p>Not an API. Every schema object is an ordered {@link LinkedHashMap}: the keywords appear in the order of
 * {@code contracts/json-schema-output.md}, the properties in the order of the model, and the values in the
 * order they had when the model was built, which is what makes the output deterministic (FR-014).
 *
 * <p>The dialect changes the written keywords only — the declaration, the keyword of the definitions, the
 * reference, the form of a tuple, the deprecation and the neighbours of a {@code $ref} — never the
 * constraints expressed (FR-011).
 */
public final class TreeWriter {

    private TreeWriter() {}

    /**
     * Writes a document as a generic tree.
     *
     * @param document the document, never {@code null}
     * @param dialect the dialect, never {@code null}
     * @return the tree, deeply unmodifiable
     */
    public static Map<String, Object> write(SchemaDocument document, Dialect dialect) {
        final Map<String, Object> root = new LinkedHashMap<>();
        root.put("$schema", dialect.metaSchemaUri());
        document.id().ifPresent(id -> root.put("$id", id));
        shape(document.root(), document, root, dialect, true);
        if (!document.definitions().isEmpty()) {
            final Map<String, Object> definitions = new LinkedHashMap<>();
            document.definitions().forEach((name, schema) -> definitions.put(name, tree(schema, document, dialect)));
            root.put(definitionsKeyword(dialect), definitions);
        }
        @SuppressWarnings("unchecked")
        final Map<String, Object> frozen = (Map<String, Object>) freeze(root);
        return frozen;
    }

    private static Object tree(Schema schema, SchemaDocument document, Dialect dialect) {
        final Map<String, Object> out = new LinkedHashMap<>();
        shape(schema, document, out, dialect, false);
        return out;
    }

    private static void shape(
            Schema schema, SchemaDocument document, Map<String, Object> out, Dialect dialect, boolean atRoot) {
        switch (schema) {
            // A reference writes its own keywords: 2020-12 writes the `$ref` before its neighbours, draft-07
            // writes it inside `allOf` after them.
            case RefSchema ref -> reference(ref, document, out, dialect, atRoot);
            case StringSchema text -> wrapped(schema, dialect, out, () -> text(text, out));
            case IntegerSchema integer -> wrapped(schema, dialect, out, () -> integer(integer, out));
            case NumberSchema number -> wrapped(schema, dialect, out, () -> number(number, out));
            case BooleanSchema ignored ->
                    wrapped(schema, dialect, out, () -> out.put("type", type("boolean", schema.nullable())));
            case NullSchema ignored -> wrapped(schema, dialect, out, () -> out.put("type", "null"));
            case EnumSchema enumeration -> wrapped(schema, dialect, out, () -> enumeration(enumeration, out));
            case ObjectSchema object -> wrapped(schema, dialect, out, () -> object(object, document, out, dialect));
            case ArraySchema array -> wrapped(schema, dialect, out, () -> array(array, document, out, dialect));
            case TupleSchema tuple -> wrapped(schema, dialect, out, () -> tuple(tuple, document, out, dialect));
            case MapSchema dictionary ->
                    wrapped(schema, dialect, out, () -> dictionary(dictionary, document, out, dialect));
            // A free shape accepts everything: it writes no keyword of its own.
            case AnySchema ignored -> wrapped(schema, dialect, out, () -> {});
        }
    }

    /**
     * Writes the keywords of a shape between its head and its tail.
     *
     * @param schema the shape, never {@code null}
     * @param dialect the dialect, which decides whether the metadata is deprecated
     * @param out the object being written, never {@code null}
     * @param keywords the keywords of the shape, written after the head and before the tail
     */
    private static void wrapped(Schema schema, Dialect dialect, Map<String, Object> out, Runnable keywords) {
        head(out, schema.metadata(), dialect);
        keywords.run();
        tail(out, schema.metadata());
    }

    private static void head(Map<String, Object> out, Metadata metadata, Dialect dialect) {
        metadata.title().ifPresent(title -> out.put("title", title));
        metadata.description().ifPresent(description -> out.put("description", description));
        metadata.markdownDescription().ifPresent(markdown -> {
            if (metadata.description().isEmpty()) {
                out.put("description", markdown);
            }
            out.put("markdownDescription", markdown);
        });
        if (metadata.deprecated() && dialect == Dialect.DRAFT_2020_12) {
            out.put("deprecated", true);
        }
        metadata.deprecationMessage().ifPresent(message -> out.put("deprecationMessage", message));
    }

    private static void tail(Map<String, Object> out, Metadata metadata) {
        if (metadata.hasDefault()) {
            out.put("default", JsonValues.toTreeValue(metadata.defaultValue()));
        }
        if (!metadata.examples().isEmpty()) {
            out.put("examples", JsonValues.toTreeValue(new ArrayList<>(metadata.examples())));
        }
        for (Map.Entry<String, Object> extension : metadata.extensions().entrySet()) {
            out.put(extension.getKey(), JsonValues.toTreeValue(extension.getValue()));
        }
    }

    private static void text(StringSchema schema, Map<String, Object> out) {
        out.put("type", type("string", schema.nullable()));
        schema.format().ifPresent(format -> {
            switch (format) {
                case LOCAL_DATE_TIME -> out.put("pattern", LocalPatterns.LOCAL_DATE_TIME);
                case LOCAL_TIME -> out.put("pattern", LocalPatterns.LOCAL_TIME);
                case DATE -> out.put("format", "date");
                case TIME -> out.put("format", "time");
                case DATE_TIME -> out.put("format", "date-time");
                case URI -> out.put("format", "uri");
                case EMAIL -> out.put("format", "email");
                case UUID -> out.put("format", "uuid");
            }
        });
        schema.pattern().ifPresent(pattern -> out.put("pattern", pattern));
        schema.minLength().ifPresent(length -> out.put("minLength", (long) length));
        schema.maxLength().ifPresent(length -> out.put("maxLength", (long) length));
    }

    private static void integer(IntegerSchema schema, Map<String, Object> out) {
        out.put("type", type("integer", schema.nullable()));
        schema.minimum().ifPresent(bound -> out.put("minimum", whole(bound)));
        schema.exclusiveMinimum().ifPresent(bound -> out.put("exclusiveMinimum", whole(bound)));
        schema.maximum().ifPresent(bound -> out.put("maximum", whole(bound)));
        schema.exclusiveMaximum().ifPresent(bound -> out.put("exclusiveMaximum", whole(bound)));
        schema.multipleOf().ifPresent(multiple -> out.put("multipleOf", whole(multiple)));
    }

    private static void number(NumberSchema schema, Map<String, Object> out) {
        out.put("type", type("number", schema.nullable()));
        schema.minimum().ifPresent(bound -> out.put("minimum", decimal(bound)));
        schema.exclusiveMinimum().ifPresent(bound -> out.put("exclusiveMinimum", decimal(bound)));
        schema.maximum().ifPresent(bound -> out.put("maximum", decimal(bound)));
        schema.exclusiveMaximum().ifPresent(bound -> out.put("exclusiveMaximum", decimal(bound)));
        schema.multipleOf().ifPresent(multiple -> out.put("multipleOf", decimal(multiple)));
    }

    private static void enumeration(EnumSchema schema, Map<String, Object> out) {
        final List<Object> values = new ArrayList<>(schema.values().size() + 1);
        schema.values().forEach(value -> values.add(JsonValues.toTreeValue(value)));
        if (schema.nullable()) {
            values.add(null);
        }
        out.put("enum", values);
    }

    private static void object(ObjectSchema schema, SchemaDocument document, Map<String, Object> out, Dialect dialect) {
        out.put("type", type("object", schema.nullable()));
        final SequencedMap<String, Schema> properties = schema.properties();
        if (!properties.isEmpty() || !schema.extraNames().isEmpty()) {
            final Map<String, Object> written = new LinkedHashMap<>();
            properties.forEach((name, property) -> written.put(name, tree(property, document, dialect)));
            schema.extraNames().forEach(name -> written.put(name, true));
            out.put("properties", written);
        }
        if (schema.additional() instanceof ObjectSchema.Additional.Closed) {
            out.put("additionalProperties", false);
        } else if (schema.additional() instanceof ObjectSchema.Additional.Typed typed) {
            out.put("additionalProperties", tree(typed.schema(), document, dialect));
        }
    }

    private static void array(ArraySchema schema, SchemaDocument document, Map<String, Object> out, Dialect dialect) {
        out.put("type", type("array", schema.nullable()));
        out.put("items", tree(schema.items(), document, dialect));
        schema.minItems().ifPresent(size -> out.put("minItems", (long) size));
        schema.maxItems().ifPresent(size -> out.put("maxItems", (long) size));
        if (schema.unique()) {
            out.put("uniqueItems", true);
        }
    }

    private static void tuple(TupleSchema schema, SchemaDocument document, Map<String, Object> out, Dialect dialect) {
        out.put("type", type("array", schema.nullable()));
        final List<Object> items = new ArrayList<>();
        schema.items().forEach(item -> items.add(tree(item, document, dialect)));
        if (dialect == Dialect.DRAFT_2020_12) {
            out.put("prefixItems", items);
            out.put("items", false);
        } else {
            out.put("items", items);
            out.put("additionalItems", false);
        }
        out.put("minItems", (long) schema.items().size());
    }

    private static void dictionary(
            MapSchema schema, SchemaDocument document, Map<String, Object> out, Dialect dialect) {
        out.put("type", type("object", schema.nullable()));
        out.put("additionalProperties", tree(schema.values(), document, dialect));
        schema.minEntries().ifPresent(size -> out.put("minProperties", (long) size));
        schema.maxEntries().ifPresent(size -> out.put("maxProperties", (long) size));
    }

    private static void reference(
            RefSchema schema, SchemaDocument document, Map<String, Object> out, Dialect dialect, boolean atRoot) {
        final String reference = referencePrefix(dialect) + schema.name();
        final boolean acceptsNull = acceptsNull(document.resolve(schema));
        if (schema.nullable()) {
            head(out, schema.metadata(), dialect);
            final List<Object> anyOf = new ArrayList<>();
            anyOf.add(ref(reference));
            anyOf.add(Map.of("type", "null"));
            out.put("anyOf", anyOf);
            tail(out, schema.metadata());
            return;
        }
        // A bare `$ref` would accept `null` when the target accepts it, whereas the validator reports
        // `missing-value` for a non-`nullable` value (FR-023): the reference excludes `null` itself, through
        // `allOf` in both dialects, and the metadata of the use stay beside it.
        if (acceptsNull) {
            head(out, schema.metadata(), dialect);
            final List<Object> allOf = new ArrayList<>();
            allOf.add(ref(reference));
            allOf.add(notNull());
            out.put("allOf", allOf);
            tail(out, schema.metadata());
            return;
        }
        // draft-07 ignores every sibling of a `$ref`, so the reference is written inside `allOf` as soon as it
        // has a neighbour — and at the root, where `$schema` and the definitions are always there. 2020-12
        // allows the neighbours beside the `$ref`, which then comes first, in the order of the contract.
        if (hasNeighbours(schema.metadata()) || (atRoot && dialect == Dialect.DRAFT_07)) {
            if (dialect == Dialect.DRAFT_2020_12) {
                out.put("$ref", reference);
                head(out, schema.metadata(), dialect);
                tail(out, schema.metadata());
                return;
            }
            head(out, schema.metadata(), dialect);
            out.put("allOf", List.of(ref(reference)));
            tail(out, schema.metadata());
            return;
        }
        out.put("$ref", reference);
    }

    private static Map<String, Object> ref(String reference) {
        final Map<String, Object> target = new LinkedHashMap<>();
        target.put("$ref", reference);
        return target;
    }

    private static String definitionsKeyword(Dialect dialect) {
        return dialect == Dialect.DRAFT_2020_12 ? "$defs" : "definitions";
    }

    private static String referencePrefix(Dialect dialect) {
        return dialect == Dialect.DRAFT_2020_12 ? "#/$defs/" : "#/definitions/";
    }

    private static Map<String, Object> notNull() {
        final Map<String, Object> type = new LinkedHashMap<>();
        type.put("type", "null");
        final Map<String, Object> not = new LinkedHashMap<>();
        not.put("not", type);
        return not;
    }

    private static boolean acceptsNull(Schema schema) {
        if (schema instanceof AnySchema || schema instanceof NullSchema) return true;
        return schema.nullable();
    }

    private static boolean hasNeighbours(Metadata metadata) {
        return metadata.title().isPresent()
                || metadata.description().isPresent()
                || metadata.markdownDescription().isPresent()
                || metadata.deprecated()
                || metadata.hasDefault()
                || !metadata.examples().isEmpty()
                || !metadata.extensions().isEmpty();
    }

    private static Object type(String type, boolean nullable) {
        if (!nullable) return type;
        final List<Object> types = new ArrayList<>(2);
        types.add(type);
        types.add("null");
        return types;
    }

    private static Object whole(BigInteger value) {
        if (value.bitLength() < 64) {
            return value.longValue();
        }
        return value;
    }

    private static Object decimal(BigDecimal value) {
        return JsonValues.toTreeValue(value);
    }

    private static Object freeze(Object value) {
        if (value instanceof Map<?, ?> map) {
            final Map<String, Object> copy = new LinkedHashMap<>();
            map.forEach((key, element) -> copy.put((String) key, freeze(element)));
            return Collections.unmodifiableMap(copy);
        }
        if (value instanceof List<?> list) {
            final List<Object> copy = new ArrayList<>(list.size());
            list.forEach(element -> copy.add(freeze(element)));
            return Collections.unmodifiableList(copy);
        }
        return value;
    }
}
