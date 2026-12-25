package re.neotamia.schema.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.SequencedMap;
import java.util.Set;
import re.neotamia.schema.ArraySchema;
import re.neotamia.schema.Logic;
import re.neotamia.schema.MapSchema;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.RefSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.TupleSchema;

/**
 * The graph of a model: every shape of a document once, with its location, the children each shape holds and the edges evaluated on the same value.
 *
 * <p>
 * Not an API. It is the one walk of the model (research.md R5, R9) that the checks of {@code SchemaDocument.Builder}, the compilation of the patterns of the
 * traversal and the plan of the definitions share, so that a keyword added to a shape is walked everywhere at once. The walk is iterative and visits each
 * instance once, by identity: a tuple of a shape and itself nested forty times holds 41 shapes and 2^41 paths through them.
 *
 * <p>
 * Two kinds of edge leave a shape. A <strong>child</strong> is a shape it holds, with the location of the keyword that holds it ({@code properties.host},
 * {@code items[0]}); a child either descends into the value (a property, the items of a list) or is evaluated on the value itself (an <em>in-place</em> part).
 * An <strong>in-place edge</strong> leads to a shape evaluated on the same value: the definition a reference targets, and the in-place children;
 * {@link #inPlaceReferences(Schema)} gives the references a shape reaches through them. A cycle of in-place edges would make the validation loop without
 * consuming the value, which the document refuses.
 */
public final class ModelGraph {

    private final List<Node> shapes;

    private ModelGraph(List<Node> shapes) {
        this.shapes = shapes;
    }

    /**
     * The graph of a built document.
     *
     * @param document the document, never {@code null}
     * @return the graph
     */
    public static ModelGraph of(SchemaDocument document) {
        Objects.requireNonNull(document, "The document must not be null.");
        return of(document.root(), document.definitions());
    }

    /**
     * The graph of a model that is not a document yet, for the checks of its construction.
     *
     * @param root the root shape, never {@code null}
     * @param definitions the named definitions, in declaration order, never {@code null}
     * @return the graph
     */
    public static ModelGraph of(Schema root, SequencedMap<String, Schema> definitions) {
        Objects.requireNonNull(root, "The root must not be null.");
        return new ModelGraph(walk(root, new LinkedHashMap<>(definitions)));
    }

    /**
     * Every shape of the model once, by identity, in the order of the walk: breadth first, the named definitions in declaration order before the root, each
     * shape at the location of its first occurrence.
     *
     * @return an unmodifiable list
     */
    public List<Node> shapes() {
        return shapes;
    }

    /**
     * The references a shape leads to without descending into the value: the shape itself when it is a reference, and the references met through its in-place
     * children, in model order, each reference once by identity. The walk stops at each reference, so it never leaves the shape: the definitions a reference
     * names are the in-place edges between definitions that the cycle rule of the document follows.
     *
     * @param schema the shape, never {@code null}
     * @return the references, each with the name it targets and its location in the shape; possibly two of one name
     */
    public static List<Reference> inPlaceReferences(Schema schema) {
        final List<Reference> references = new ArrayList<>();
        final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        final Deque<Node> pending = new ArrayDeque<>();
        pending.push(new Node("", schema));
        while (!pending.isEmpty()) {
            final Node current = pending.pop();
            if (!visited.add(current.schema())) continue;
            if (current.schema() instanceof RefSchema ref) {
                references.add(new Reference(ref.name(), current.location()));
                continue;
            }
            final List<Child> children = children(current.schema());
            for (int index = children.size() - 1; index >= 0; index--) {
                final Child child = children.get(index);
                if (child.inPlace()) pending.push(new Node(join(current.location(), child.location()), child.schema()));
            }
        }
        return references;
    }

    /**
     * The shapes a shape holds, in the order of the model, each with the location of the keyword that holds it.
     *
     * @param schema the shape, never {@code null}
     * @return the children; empty for a shape that holds none, a reference included
     */
    public static List<Child> children(Schema schema) {
        final List<Child> children = new ArrayList<>();
        switch (schema) {
            case ObjectSchema object -> {
                object.properties().forEach((name, property) -> children.add(new Child("properties", "properties." + name, List.of(name), property, false)));
                if (object.additional() instanceof ObjectSchema.Additional.Typed(Schema values)) {
                    children.add(new Child("additionalProperties", "additionalProperties", List.of("additionalProperties"), values, false));
                }
                object.dependentSchemas().forEach((key, dependent) -> children
                        .add(new Child("dependentSchemas", "dependentSchemas." + key, List.of("dependentSchemas", key), dependent, true)));
            }
            case ArraySchema array -> children.add(new Child("items", "items", List.of("items"), array.items(), false));
            case TupleSchema tuple -> {
                for (int index = 0; index < tuple.items().size(); index++) {
                    children.add(new Child("items", "items[" + index + "]", List.of("items", Integer.toString(index)), tuple.items().get(index), false));
                }
            }
            case MapSchema dictionary -> children.add(new Child("values", "values", List.of("values"), dictionary.values(), false));
            default -> {
            }
        }
        logic(schema.logic(), children);
        return children;
    }

    /** The parts of the logic of a shape, after its other children, in keyword order: each one is evaluated on the value itself. */
    private static void logic(Logic logic, List<Child> children) {
        list("allOf", logic.allOf(), children);
        list("anyOf", logic.anyOf(), children);
        list("oneOf", logic.oneOf(), children);
        logic.not().ifPresent(shape -> children.add(new Child("not", "not", List.of("not"), shape, true)));
        logic.condition().ifPresent(shape -> children.add(new Child("if", "if", List.of("if"), shape, true)));
        logic.then().ifPresent(shape -> children.add(new Child("then", "then", List.of("then"), shape, true)));
        logic.otherwise().ifPresent(shape -> children.add(new Child("else", "else", List.of("else"), shape, true)));
    }

    private static void list(String keyword, List<Schema> shapes, List<Child> children) {
        for (int index = 0; index < shapes.size(); index++) {
            children.add(new Child(keyword, keyword + "[" + index + "]", List.of(keyword, Integer.toString(index)), shapes.get(index), true));
        }
    }

    private static List<Node> walk(Schema root, SequencedMap<String, Schema> definitions) {
        final List<Node> found = new ArrayList<>();
        final Deque<Node> pending = new ArrayDeque<>();
        for (Map.Entry<String, Schema> definition : definitions.entrySet()) {
            pending.addLast(new Node("definitions." + definition.getKey(), definition.getValue()));
        }
        pending.addLast(new Node("", root));
        final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        while (!pending.isEmpty()) {
            final Node node = pending.removeFirst();
            if (!visited.add(node.schema())) continue;
            found.add(node);
            for (Child child : children(node.schema())) {
                pending.addLast(new Node(join(node.location(), child.location()), child.schema()));
            }
        }
        return Collections.unmodifiableList(found);
    }

    private static String join(String location, String segment) {
        return location.isEmpty() ? segment : location + "." + segment;
    }

    /**
     * A shape of the model and the location of its first occurrence.
     */
    public static final class Node {

        private final String location;
        private final Schema schema;

        private Node(String location, Schema schema) {
            this.location = location;
            this.schema = schema;
        }

        /**
         * The location of the shape, as {@code InvalidSchemaException} gives it.
         *
         * @return the location, for example {@code definitions.Server.properties.port}; empty for the root
         */
        public String location() {
            return location;
        }

        /**
         * The shape.
         *
         * @return the shape
         */
        public Schema schema() {
            return schema;
        }
    }

    /**
     * A reference reached in place from a shape.
     */
    public static final class Reference {

        private final String name;
        private final String location;

        private Reference(String name, String location) {
            this.name = name;
            this.location = location;
        }

        /**
         * The name of the definition the reference targets.
         *
         * @return the name
         */
        public String name() {
            return name;
        }

        /**
         * The location of the reference in the shape it was reached from.
         *
         * @return the location, for example {@code dependentSchemas.x}; empty when the shape is the reference itself
         */
        public String location() {
            return location;
        }
    }

    /**
     * A shape held by another one.
     */
    public static final class Child {

        private final String keyword;
        private final String location;
        private final List<String> segments;
        private final Schema schema;
        private final boolean inPlace;

        private Child(String keyword, String location, List<String> segments, Schema schema, boolean inPlace) {
            this.keyword = keyword;
            this.location = location;
            this.segments = segments;
            this.schema = schema;
            this.inPlace = inPlace;
        }

        /**
         * The keyword of the model that holds the child: {@code properties}, {@code additionalProperties}, {@code items} (of a list or a tuple), {@code values}
         * (of a dictionary), {@code dependentSchemas}, or a keyword of the logic ({@code allOf}, {@code anyOf}, {@code oneOf}, {@code not}, {@code if},
         * {@code then}, {@code else}). The writer may spell it otherwise in a dialect.
         *
         * @return the keyword
         */
        public String keyword() {
            return keyword;
        }

        /**
         * The location of the child relative to its parent.
         *
         * @return the location, for example {@code properties.host} or {@code items[0]}
         */
        public String location() {
            return location;
        }

        /**
         * The segments the child adds to the name of an extracted definition (spec 001, research.md R9).
         *
         * @return the segments, for example {@code [host]} or {@code [items, 0]}
         */
        public List<String> segments() {
            return segments;
        }

        /**
         * The shape held.
         *
         * @return the shape
         */
        public Schema schema() {
            return schema;
        }

        /**
         * Tells whether the child is evaluated on the value of its parent rather than on a part of it.
         *
         * @return {@code true} for an in-place part
         */
        public boolean inPlace() {
            return inPlace;
        }
    }
}
