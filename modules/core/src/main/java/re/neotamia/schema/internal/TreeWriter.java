package re.neotamia.schema.internal;

import re.neotamia.schema.AnySchema;
import re.neotamia.schema.ArraySchema;
import re.neotamia.schema.BooleanSchema;
import re.neotamia.schema.ConstSchema;
import re.neotamia.schema.EnumSchema;
import re.neotamia.schema.IntegerSchema;
import re.neotamia.schema.Logic;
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

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;

/**
 * The traversal of a model that produces the generic tree of a JSON Schema document.
 *
 * <p>
 * Not an API. Every schema object is an ordered {@link LinkedHashMap}: the keywords appear in the order of {@link #KEYWORD_ORDER}, the one table of
 * {@code specs/002-json-schema-coverage/contracts/json-schema-output.md}, whatever the order a shape writes them in; the properties in the order of the model,
 * and the values in the order they had when the model was built, which is what makes the output deterministic (FR-014).
 *
 * <p>
 * The dialect changes the written keywords only (the declaration, the keyword of the definitions, the reference, the form of a tuple, the deprecation and the
 * neighbours of a {@code $ref}), never the constraints expressed (FR-011).
 *
 * <p>
 * The definitions are written from the plan of {@link DefinitionPlanner}: a shape that the plan names is written as a reference everywhere but in the
 * definition it names, so that a reused instance is written once (FR-015).
 */
public final class TreeWriter {

    /** The place of the extensions in {@link #KEYWORD_ORDER}: an unknown keyword is an extension, kept in its order of addition. */
    static final String EXTENSIONS = "<extensions>";

    /**
     * The order of the keywords of a written schema object: the list of contract json-schema-output "Keyword order" (research.md R6), which keeps every keyword
     * of spec 001 in its relative place. Two keywords of one slot of the contract ({@code dependencies | dependentRequired}, {@code definitions |
     * $defs}) belong to two dialects and never meet in one object.
     */
    static final List<String> KEYWORD_ORDER = List.of("$schema", "$id", "$anchor", "$dynamicAnchor", "$ref", "$dynamicRef", "$comment", "title", "description",
            "markdownDescription", "deprecated", "deprecationMessage", "readOnly", "writeOnly", "type", "const", "enum", "format", "pattern", "minLength",
            "maxLength", "contentEncoding", "contentMediaType", "contentSchema", "minimum", "exclusiveMinimum", "maximum", "exclusiveMaximum", "multipleOf",
            "properties", "patternProperties", "additionalProperties", "propertyNames", "required", "dependencies", "dependentRequired", "dependentSchemas",
            "minProperties", "maxProperties", "unevaluatedProperties", "prefixItems", "items", "additionalItems", "contains", "minContains", "maxContains",
            "minItems", "maxItems", "uniqueItems", "unevaluatedItems", "allOf", "anyOf", "oneOf", "not", "if", "then", "else", "default", "examples",
            EXTENSIONS, "definitions", "$defs");

    private static final Map<String, Integer> RANKS = ranks();

    private TreeWriter() {}

    /**
     * The order of the keywords of a written schema object, for the test of the contract.
     *
     * @return the keywords, {@code <extensions>} standing for the extensions
     */
    public static List<String> keywordOrder() {
        return KEYWORD_ORDER;
    }

    private static Map<String, Integer> ranks() {
        final Map<String, Integer> ranks = new HashMap<>();
        for (int index = 0; index < KEYWORD_ORDER.size(); index++) {
            ranks.put(KEYWORD_ORDER.get(index), index);
        }
        return ranks;
    }

    /**
     * The keywords of a schema object in the order of {@link #KEYWORD_ORDER}, whatever the order the shape wrote them in: a stable sort, so the extensions keep
     * their order of addition.
     */
    private static Map<String, Object> ordered(Map<String, Object> written) {
        final List<Map.Entry<String, Object>> entries = new ArrayList<>(written.entrySet());
        final int extensions = RANKS.get(EXTENSIONS);
        entries.sort(Comparator.comparingInt(entry -> RANKS.getOrDefault(entry.getKey(), extensions)));
        final Map<String, Object> ordered = new LinkedHashMap<>();
        entries.forEach(entry -> ordered.put(entry.getKey(), entry.getValue()));
        return ordered;
    }

    /**
     * Writes a document as a generic tree.
     *
     * @param document the document, never {@code null}
     * @param dialect the dialect, never {@code null}
     * @return the tree, deeply unmodifiable
     */
    public static Map<String, Object> write(SchemaDocument document, Dialect dialect) {
        final Context context = new Context(document, dialect, DefinitionPlanner.plan(document));
        final Map<String, Object> root = new LinkedHashMap<>();
        root.put("$schema", dialect.metaSchemaUri());
        document.id().ifPresent(id -> root.put("$id", id));
        shape(document.root(), context, root, true, null);
        final SequencedMap<String, Schema> definitions = context.plan().definitions();
        if (!definitions.isEmpty()) {
            final Map<String, Object> written = new LinkedHashMap<>();
            definitions.forEach((name, schema) -> written.put(name, tree(schema, context, name)));
            root.put(definitionsKeyword(dialect), written);
        }
        @SuppressWarnings("unchecked") final Map<String, Object> frozen = (Map<String, Object>) freeze(ordered(root));
        return frozen;
    }

    private static Object tree(Schema schema, Context context) {
        return tree(schema, context, null);
    }

    private static Object tree(Schema schema, Context context, String ownName) {
        final Map<String, Object> out = new LinkedHashMap<>();
        shape(schema, context, out, false, ownName);
        return ordered(out);
    }

    /**
     * Writes one shape.
     *
     * @param ownName the name of the definition whose body this is, {@code null} outside a definition: a shape the plan names is written as a reference, except
     *            in the definition it names
     */
    private static void shape(Schema schema, Context context, Map<String, Object> out, boolean atRoot, String ownName) {
        final String named = context.plan().nameOf(schema);
        if (named != null && !named.equals(ownName)) {
            reference(named, out, atRoot, context.dialect());
            return;
        }
        switch (schema) {
            // A reference writes its own keywords: 2020-12 writes the `$ref` before its neighbours, draft-07
            // writes it inside `allOf` after them.
            case RefSchema ref -> reference(ref, context, out, atRoot);
            case StringSchema text -> wrapped(schema, context, out, () -> text(text, out));
            case IntegerSchema integer -> wrapped(schema, context, out, () -> integer(integer, out));
            case NumberSchema number -> wrapped(schema, context, out, () -> number(number, out));
            case BooleanSchema ignored -> wrapped(schema, context, out, () -> out.put("type", type("boolean", schema.nullable())));
            case NullSchema ignored -> wrapped(schema, context, out, () -> out.put("type", "null"));
            case EnumSchema enumeration -> wrapped(schema, context, out, () -> enumeration(enumeration, out));
            case ConstSchema constant -> wrapped(schema, context, out, () -> out.put("const", JsonValues.toTreeValue(constant.value())));
            case ObjectSchema object -> wrapped(schema, context, out, () -> object(object, context, out));
            case ArraySchema array -> wrapped(schema, context, out, () -> array(array, context, out));
            case TupleSchema tuple -> wrapped(schema, context, out, () -> tuple(tuple, context, out));
            case MapSchema dictionary -> wrapped(schema, context, out, () -> dictionary(dictionary, context, out));
            // A free shape accepts everything: it writes no keyword of its own.
            case AnySchema ignored -> wrapped(schema, context, out, () -> {
            });
        }
    }

    /**
     * Writes the keywords of a shape between its head and its tail.
     *
     * @param schema the shape, never {@code null}
     * @param context the document, the dialect and the plan of the write
     * @param out the object being written, never {@code null}
     * @param keywords the keywords of the shape, written after the head and before the tail
     */
    private static void wrapped(Schema schema, Context context, Map<String, Object> out, Runnable keywords) {
        head(out, schema.metadata(), context.dialect());
        keywords.run();
        logic(schema, context, out);
        tail(out, schema.metadata());
    }

    /**
     * The logic of a shape: {@code allOf}, {@code anyOf}, {@code oneOf}, {@code not}, {@code if}, {@code then} and {@code else}, each written even without the
     * others. A reference carries no logic, so the {@code allOf} and {@code anyOf} its own forms write never meet these.
     */
    private static void logic(Schema schema, Context context, Map<String, Object> out) {
        final Logic logic = schema.logic();
        if (logic.isEmpty()) return;
        final String form = schema instanceof AnySchema ? referenceForm(logic, context) : null;
        if (form != null) {
            // FR-042, research.md R8: the composition is written as the reference form of spec 001 it spells, its
            // reference bare even where, alone, it would exclude the null its target accepts.
            final List<Schema> parts = "anyOf".equals(form) ? logic.anyOf() : logic.allOf();
            final List<Object> written = new ArrayList<>(2);
            written.add(ref(referencePrefix(context.dialect()) + ((RefSchema) parts.getFirst()).name()));
            written.add(tree(parts.get(1), context));
            out.put(form, written);
            return;
        }
        list("allOf", logic.allOf(), context, out);
        list("anyOf", logic.anyOf(), context, out);
        list("oneOf", logic.oneOf(), context, out);
        logic.not().ifPresent(shape -> out.put("not", tree(shape, context)));
        logic.condition().ifPresent(shape -> out.put("if", tree(shape, context)));
        logic.then().ifPresent(shape -> out.put("then", tree(shape, context)));
        logic.otherwise().ifPresent(shape -> out.put("else", tree(shape, context)));
    }

    /**
     * The keyword of the composition of a free shape whose natural writing differs from the reference form of spec 001 it spells (research.md R8, contract
     * json-schema-output): {@code anyOf} for {@code anyOf(r, nul())}, the form of a nullable reference, {@code allOf} for {@code allOf(r, any().not(nul()))}
     * with {@code r} targeting a definition that accepts {@code null}, the form of a reference that excludes it. Every part is bare. The third form, the
     * reference with neighbours of draft-07, {@code allOf(r)} on a free shape with metadata, already has the text of the reference: it needs no rule.
     *
     * @return {@code anyOf}, {@code allOf}, or {@code null} for any other logic
     */
    private static String referenceForm(Logic logic, Context context) {
        if (!logic.oneOf().isEmpty() || logic.not().isPresent() || logic.condition().isPresent() || logic.then().isPresent() || logic.otherwise().isPresent()) {
            return null;
        }
        if (logic.allOf().isEmpty() && logic.anyOf().size() == 2) {
            return bareReference(logic.anyOf().getFirst(), context) && bareNull(logic.anyOf().get(1), context) ? "anyOf" : null;
        }
        if (!logic.anyOf().isEmpty() || logic.allOf().size() != 2 || !(logic.allOf().getFirst() instanceof RefSchema ref) || !bareReference(ref, context)) {
            return null;
        }
        final Schema second = logic.allOf().get(1);
        final boolean notNull = second instanceof AnySchema && isBare(second, context) && onlyNot(second.logic())
                && bareNull(second.logic().not().orElseThrow(), context);
        return notNull && acceptsNull(context.document().resolve(ref)) ? "allOf" : null;
    }

    /** Tells whether a logic is a {@code not} and nothing else. */
    private static boolean onlyNot(Logic logic) {
        return logic.not().isPresent() && logic.allOf().isEmpty() && logic.anyOf().isEmpty() && logic.oneOf().isEmpty() && logic.condition().isEmpty()
                && logic.then().isEmpty() && logic.otherwise().isEmpty();
    }

    /** A reference without metadata that does not accept {@code null}, written in place. */
    private static boolean bareReference(Schema schema, Context context) {
        return schema instanceof RefSchema ref && !ref.nullable() && isBare(ref, context);
    }

    /** The shape of {@code null}, without metadata nor logic, written in place. */
    private static boolean bareNull(Schema schema, Context context) {
        return schema instanceof NullSchema && schema.logic().isEmpty() && isBare(schema, context);
    }

    /** A shape without metadata, that the plan does not write as a definition of its own. */
    private static boolean isBare(Schema schema, Context context) {
        return !hasNeighbours(schema.metadata()) && context.plan().nameOf(schema) == null;
    }

    private static void list(String keyword, List<Schema> shapes, Context context, Map<String, Object> out) {
        if (shapes.isEmpty()) return;
        final List<Object> written = new ArrayList<>(shapes.size());
        shapes.forEach(shape -> written.add(tree(shape, context)));
        out.put(keyword, written);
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
                case REGEX -> out.put("format", "regex");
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

    private static void object(ObjectSchema schema, Context context, Map<String, Object> out) {
        out.put("type", type("object", schema.nullable()));
        final SequencedMap<String, Schema> properties = schema.properties();
        if (!properties.isEmpty() || !schema.extraNames().isEmpty()) {
            final Map<String, Object> written = new LinkedHashMap<>();
            properties.forEach((name, property) -> written.put(name, tree(property, context)));
            schema.extraNames().forEach(name -> written.put(name, true));
            out.put("properties", written);
        }
        if (schema.additional() instanceof ObjectSchema.Additional.Closed) {
            out.put("additionalProperties", false);
        } else if (schema.additional() instanceof ObjectSchema.Additional.Typed(Schema schema1)) {
            out.put("additionalProperties", tree(schema1, context));
        }
        if (!schema.required().isEmpty()) {
            out.put("required", new ArrayList<Object>(schema.required()));
        }
        dependencies(schema, context, out);
        schema.minProperties().ifPresent(count -> out.put("minProperties", (long) count));
        schema.maxProperties().ifPresent(count -> out.put("maxProperties", (long) count));
    }

    /**
     * The dependencies of an object, in the form of the dialect (research.md R7). 2020-12 writes {@code dependentRequired} and {@code dependentSchemas}.
     * draft-07 has one {@code dependencies} object: the keys of {@code dependentRequired} in model order, then the keys of {@code dependentSchemas} not written
     * yet; a key that has both is written once, at its {@code dependentRequired} place, as {@code {"allOf": [{"required": [...]}, <shape>]}}, or as the shape
     * alone when it requires no key.
     */
    private static void dependencies(ObjectSchema schema, Context context, Map<String, Object> out) {
        if (context.dialect() == Dialect.DRAFT_2020_12) {
            if (!schema.dependentRequired().isEmpty()) {
                final Map<String, Object> written = new LinkedHashMap<>();
                schema.dependentRequired().forEach((key, names) -> written.put(key, new ArrayList<Object>(names)));
                out.put("dependentRequired", written);
            }
            if (!schema.dependentSchemas().isEmpty()) {
                final Map<String, Object> written = new LinkedHashMap<>();
                schema.dependentSchemas().forEach((key, dependent) -> written.put(key, tree(dependent, context)));
                out.put("dependentSchemas", written);
            }
            return;
        }
        if (schema.dependentRequired().isEmpty() && schema.dependentSchemas().isEmpty()) return;
        final Map<String, Object> written = new LinkedHashMap<>();
        schema.dependentRequired().forEach((key, names) -> {
            final Schema dependent = schema.dependentSchemas().get(key);
            if (dependent == null) {
                written.put(key, new ArrayList<Object>(names));
                return;
            }
            if (names.isEmpty()) {
                // An empty list requires nothing: the shape alone says the same.
                written.put(key, tree(dependent, context));
                return;
            }
            final Map<String, Object> required = new LinkedHashMap<>();
            required.put("required", new ArrayList<Object>(names));
            final Map<String, Object> both = new LinkedHashMap<>();
            both.put("allOf", List.of(required, tree(dependent, context)));
            written.put(key, both);
        });
        // computeIfAbsent, not putIfAbsent: the shape of a key written above must not be written a second time for nothing, which
        // would double the work at each level of a chain of dependent shapes.
        schema.dependentSchemas().forEach((key, dependent) -> written.computeIfAbsent(key, ignored -> tree(dependent, context)));
        out.put("dependencies", written);
    }

    private static void array(ArraySchema schema, Context context, Map<String, Object> out) {
        out.put("type", type("array", schema.nullable()));
        out.put("items", tree(schema.items(), context));
        schema.minItems().ifPresent(size -> out.put("minItems", (long) size));
        schema.maxItems().ifPresent(size -> out.put("maxItems", (long) size));
        if (schema.unique()) {
            out.put("uniqueItems", true);
        }
    }

    private static void tuple(TupleSchema schema, Context context, Map<String, Object> out) {
        out.put("type", type("array", schema.nullable()));
        final List<Object> items = new ArrayList<>();
        schema.items().forEach(item -> items.add(tree(item, context)));
        if (context.dialect() == Dialect.DRAFT_2020_12) {
            out.put("prefixItems", items);
            out.put("items", false);
        } else {
            out.put("items", items);
            out.put("additionalItems", false);
        }
        out.put("minItems", (long) schema.items().size());
    }

    private static void dictionary(MapSchema schema, Context context, Map<String, Object> out) {
        out.put("type", type("object", schema.nullable()));
        out.put("additionalProperties", tree(schema.values(), context));
        schema.minEntries().ifPresent(size -> out.put("minProperties", (long) size));
        schema.maxEntries().ifPresent(size -> out.put("maxProperties", (long) size));
    }

    private static void reference(RefSchema schema, Context context, Map<String, Object> out, boolean atRoot) {
        final Dialect dialect = context.dialect();
        final String reference = referencePrefix(dialect) + schema.name();
        final boolean acceptsNull = acceptsNull(context.document().resolve(schema));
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
        // has a neighbour, and at the root, where `$schema` and the definitions are always there. 2020-12
        // allows the neighbours beside the `$ref`, which then comes first, in the order of the contract.
        if (dialect == Dialect.DRAFT_2020_12) {
            out.put("$ref", reference);
            if (hasNeighbours(schema.metadata())) {
                head(out, schema.metadata(), dialect);
                tail(out, schema.metadata());
            }
            return;
        }
        if (hasNeighbours(schema.metadata()) || atRoot) {
            head(out, schema.metadata(), dialect);
            out.put("allOf", List.of(ref(reference)));
            tail(out, schema.metadata());
            return;
        }
        out.put("$ref", reference);
    }

    /**
     * Writes the reference that stands for a shape the plan names: the definition carries the shape itself, so the reference has neither a neighbour nor an
     * exclusion of {@code null}.
     */
    private static void reference(String name, Map<String, Object> out, boolean atRoot, Dialect dialect) {
        final String reference = referencePrefix(dialect) + name;
        if (atRoot && dialect == Dialect.DRAFT_07) {
            out.put("allOf", List.of(ref(reference)));
            return;
        }
        out.put("$ref", reference);
    }

    private static Map<String, Object> ref(String reference) {
        final Map<String, Object> target = new LinkedHashMap<>();
        target.put("$ref", reference);
        return target;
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
        return metadata.title().isPresent() || metadata.description().isPresent() || metadata.markdownDescription().isPresent() || metadata.deprecated()
                || metadata.hasDefault() || !metadata.examples().isEmpty() || !metadata.extensions().isEmpty();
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

    private static String definitionsKeyword(Dialect dialect) {
        return dialect == Dialect.DRAFT_2020_12 ? "$defs" : "definitions";
    }

    private static String referencePrefix(Dialect dialect) {
        return dialect == Dialect.DRAFT_2020_12 ? "#/$defs/" : "#/definitions/";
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

    /**
     * What the writing needs besides the shape it writes: the document (to resolve the references), the dialect and the plan of the definitions.
     *
     * @param document the document
     * @param dialect the dialect
     * @param plan the plan of the definitions
     */
    private record Context(SchemaDocument document, Dialect dialect, DefinitionPlanner.Plan plan) {
    }
}
