package re.neotamia.schema.internal;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import re.neotamia.schema.ConstSchema;
import re.neotamia.schema.EnumSchema;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.RefSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.StringSchema;
import re.neotamia.schema.validate.Anomaly;

/**
 * The facts of a document that the validation reads for every value, computed once when the traversal is built (research.md R12): the compiled pattern of each
 * text shape, and the key that selects the alternatives of each {@code anyOf} and {@code oneOf} that has one (FR-057, research.md R14).
 *
 * <p>
 * Not an API. Immutable once built, so one instance serves every validation of a {@code Validator}, on any thread.
 */
final class Prepared {

    private final SchemaDocument document;
    private final Map<StringSchema, Pattern> patterns = new IdentityHashMap<>();
    private final Map<Schema, Selector> anyOf = new IdentityHashMap<>();
    private final Map<Schema, Selector> oneOf = new IdentityHashMap<>();

    private Prepared(SchemaDocument document) {
        this.document = document;
    }

    /**
     * The facts of a document. A shape shared by several paths is visited once, by its identity ({@link ModelGraph}): a tuple of a shape and itself nested
     * forty times holds 41 shapes, and 2^41 paths through them.
     *
     * @param document the document
     * @return its facts
     */
    static Prepared of(SchemaDocument document) {
        final Prepared prepared = new Prepared(document);
        for (ModelGraph.Node node : ModelGraph.of(document).shapes()) {
            final Schema schema = node.schema();
            if (schema instanceof StringSchema text) {
                text.pattern().ifPresent(pattern -> prepared.patterns.put(text, Patterns.compile(pattern, "pattern")));
            }
            final Selector any = prepared.selector(schema.logic().anyOf());
            if (any != null) prepared.anyOf.put(schema, any);
            final Selector one = prepared.selector(schema.logic().oneOf());
            if (one != null) prepared.oneOf.put(schema, one);
        }
        return prepared;
    }

    /**
     * The compiled pattern of a text shape of the document.
     *
     * @param schema the shape, which declares a pattern
     * @return the pattern
     */
    Pattern pattern(StringSchema schema) {
        return Objects.requireNonNull(patterns.get(schema), "The pattern of a text shape of the document.");
    }

    /**
     * The key that selects the alternatives of {@code anyOf} or {@code oneOf} of a shape.
     *
     * @param schema the shape
     * @param exactlyOne {@code true} for {@code oneOf}
     * @return the selector, or {@code null} when the alternatives are not selected by a key
     */
    Selector selector(Schema schema, boolean exactlyOne) {
        return (exactlyOne ? oneOf : anyOf).get(schema);
    }

    /**
     * Finds the selecting key of a list of alternatives: every alternative resolves, through references, to an object that requires the key and declares for it
     * a shape that resolves to a constant or an enumeration (its {@code null} when it accepts it), and no value is fixed by two alternatives under the JSON
     * equality. The key is the first of the {@code required} keys of the first alternative that meets these conditions for every alternative.
     */
    private Selector selector(List<Schema> alternatives) {
        if (alternatives.isEmpty()) return null;
        final List<ObjectSchema> objects = new ArrayList<>(alternatives.size());
        for (Schema alternative : alternatives) {
            if (!(resolve(alternative) instanceof ObjectSchema object)) return null;
            objects.add(object);
        }
        for (String key : objects.getFirst().required()) {
            final Selector selector = selector(key, objects);
            if (selector != null) return selector;
        }
        return null;
    }

    private Selector selector(String key, List<ObjectSchema> objects) {
        final List<List<Object>> values = new ArrayList<>(objects.size());
        final List<Object> all = new ArrayList<>();
        for (ObjectSchema object : objects) {
            if (!object.required().contains(key) || !object.properties().containsKey(key)) return null;
            final List<Object> fixed = fixed(object.properties().get(key));
            if (fixed == null) return null;
            for (Object value : fixed) {
                for (Object other : all) {
                    if (JsonValues.equalsJson(other, value)) return null;
                }
                all.add(value);
            }
            values.add(fixed);
        }
        return new Selector(key, values, all);
    }

    /**
     * The values the shape of a key fixes, through its references: the one of a constant, those of an enumeration, and {@code null} when the enumeration or a
     * reference of the chain accepts it ({@code ref("T").nullable(true)} accepts {@code null} whatever {@code T} is); {@code null} for any other shape.
     */
    private List<Object> fixed(Schema shape) {
        boolean acceptsNull = false;
        Schema schema = shape;
        while (schema instanceof RefSchema ref) {
            acceptsNull |= ref.nullable();
            schema = document.resolve(ref);
        }
        final List<Object> values = new ArrayList<>();
        if (schema instanceof ConstSchema constant) {
            values.add(constant.value());
        } else if (schema instanceof EnumSchema enumeration) {
            values.addAll(enumeration.values());
            acceptsNull |= enumeration.nullable();
        } else {
            return null;
        }
        if (acceptsNull) values.add(null);
        return values;
    }

    /** A shape at the end of its chain of references, followed in a loop: the document refuses a cycle of references without a container. */
    private Schema resolve(Schema shape) {
        Schema schema = shape;
        while (schema instanceof RefSchema ref) schema = document.resolve(ref);
        return schema;
    }

    /**
     * The key that selects one alternative of a composition, and the values each alternative fixes for it.
     */
    static final class Selector {

        private final String key;
        private final List<List<Object>> values;
        private final String expected;
        private final List<String> texts = new ArrayList<>();

        private Selector(String key, List<List<Object>> values, List<Object> all) {
            this.key = key;
            this.values = values;
            final StringBuilder rendered = new StringBuilder("one of: ");
            for (int index = 0; index < all.size(); index++) {
                if (index > 0) rendered.append(", ");
                rendered.append(Anomaly.render(all.get(index)));
                if (all.get(index) instanceof String text) texts.add(text);
            }
            this.expected = rendered.toString();
        }

        /** The selecting key. */
        String key() {
            return key;
        }

        /**
         * The alternative a value of the key selects.
         *
         * @param value the value of the key in the datum, {@code null} included
         * @return the index of the alternative, or {@code -1} when it selects none
         */
        int select(Object value) {
            for (int index = 0; index < values.size(); index++) {
                for (Object fixed : values.get(index)) {
                    if (fixed == null ? value == null : value != null && JsonValues.equalsJson(fixed, value)) return index;
                }
            }
            return -1;
        }

        /** {@code one of: "sound", "message"}: every value of every alternative, in alternative order. */
        String expected() {
            return expected;
        }

        /** The text values of the key, for the suggestion of a value that selects none. */
        List<String> texts() {
            return texts;
        }
    }
}
