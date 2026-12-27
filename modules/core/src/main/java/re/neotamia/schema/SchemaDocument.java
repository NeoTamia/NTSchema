package re.neotamia.schema;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.SequencedSet;
import java.util.Set;
import java.util.regex.Pattern;
import re.neotamia.schema.internal.ModelGraph;
import re.neotamia.schema.internal.Traversal;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.ValidationOptions;
import re.neotamia.schema.validate.ValidationReport;

/**
 * A whole schema: one root shape, named definitions and an optional identifier.
 *
 * <p>
 * The definitions are kept in their declaration order, and every one of them is written, even when it is used only once or never. The construction refuses an
 * inconsistent model, and says where:
 *
 * <ol>
 * <li>a reference to a definition that does not exist;
 * <li>a cycle of in-place parts, references and dependent shapes, that never descends into the value ({@code A = ref(B)} and {@code B = ref(A)}, or
 * {@code A = object().dependentSchema("x", ref(A))}), which would make the validation loop without consuming any data;
 * <li>a default value that does not conform to its shape, checked with the default severities: a warning is tolerated (a whole decimal given for an integer),
 * an error is refused.
 * </ol>
 *
 * <p>
 * The location of the inconsistency is the path of the shape in the model, for example {@code definitions.Server.properties.port} or
 * {@code properties.servers.items}.
 *
 * <p>
 * A class and not a record: the only way to a document is {@link #builder()}, whose {@code build()} checks the model, and a public canonical constructor would
 * let a document skip every one of those checks (research.md R4, "No {@code record} in the public API").
 */
public final class SchemaDocument {

    private static final Pattern DEFINITION_NAME = Pattern.compile("[A-Za-z0-9._-]+");

    private final Schema root;
    private final SequencedMap<String, Schema> definitions;
    private final Optional<String> id;

    private SchemaDocument(Schema root, SequencedMap<String, Schema> definitions, String id) {
        this.root = root;
        this.definitions = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(definitions));
        this.id = Optional.ofNullable(id);
    }

    /**
     * A document without any definition.
     *
     * @param root the root shape, never {@code null}
     * @return the document
     */
    public static SchemaDocument of(Schema root) {
        return builder().root(root).build();
    }

    /**
     * A builder of document.
     *
     * @return a new builder
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * The root shape of the document.
     *
     * @return the root, never {@code null}
     */
    public Schema root() {
        return root;
    }

    /**
     * The named definitions, in their declaration order.
     *
     * @return an unmodifiable map
     */
    public SequencedMap<String, Schema> definitions() {
        return definitions;
    }

    /**
     * The identifier of the schema, written as {@code $id}.
     *
     * @return the identifier, or an empty {@link Optional}
     */
    public Optional<String> id() {
        return id;
    }

    /**
     * The definition a reference designates.
     *
     * <p>
     * After {@code build()} every reference targets an existing definition, so this never fails on a built document.
     *
     * @param ref the reference
     * @return the shape of the definition
     * @throws IllegalArgumentException if the name is not a definition of this document
     */
    public Schema resolve(RefSchema ref) {
        Objects.requireNonNull(ref, "The reference must not be null.");
        final Schema target = definitions.get(ref.name());
        if (target == null) {
            throw new IllegalArgumentException("No definition named \"" + ref.name() + "\" in this document.");
        }
        return target;
    }

    /**
     * A builder holding the values of this document.
     *
     * @return a new builder
     */
    public Builder toBuilder() {
        final Builder builder = new Builder();
        builder.root = root;
        builder.definitions.putAll(definitions);
        builder.definitionNames.addAll(definitions.keySet());
        builder.id = id.orElse(null);
        return builder;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof SchemaDocument that)) return false;
        // In declaration order: the definitions are written in it.
        return root.equals(that.root) && Ordered.equals(definitions, that.definitions) && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(root, Ordered.hash(definitions), id);
    }

    @Override
    public String toString() {
        return "SchemaDocument{root=" + root + ", definitions=" + definitions.keySet() + ", id=" + id + '}';
    }

    /**
     * Tells whether a name is a valid name of definition: {@code [A-Za-z0-9._-]+}.
     *
     * @param name the name
     * @return {@code true} if it is valid
     */
    static boolean isValidDefinitionName(String name) {
        return DEFINITION_NAME.matcher(name).matches();
    }

    /**
     * The builder of a document.
     */
    public static final class Builder {

        private Schema root;
        private final SequencedMap<String, Schema> definitions = new LinkedHashMap<>();
        private final List<String> definitionNames = new ArrayList<>();
        private final List<String> duplicates = new ArrayList<>();
        private String id;

        private Builder() {}

        /**
         * Sets the root shape.
         *
         * @param root the root, never {@code null}
         * @return this builder
         */
        public Builder root(Schema root) {
            this.root = Objects.requireNonNull(root, "The root must not be null.");
            return this;
        }

        /**
         * Sets the root shape, built now.
         *
         * @param root the builder of the root, never {@code null}
         * @return this builder
         */
        public Builder root(SchemaBuilder<?, ?> root) {
            return root(Objects.requireNonNull(root, "The root must not be null.").build());
        }

        /**
         * Declares a named definition.
         *
         * @param name the name, {@code [A-Za-z0-9._-]+}, never declared twice
         * @param schema the shape, never {@code null}
         * @return this builder
         */
        public Builder define(String name, Schema schema) {
            Objects.requireNonNull(name, "The name of a definition must not be null.");
            Objects.requireNonNull(schema, "The shape of a definition must not be null.");
            if (definitions.containsKey(name)) {
                duplicates.add(name);
            }
            definitionNames.add(name);
            definitions.put(name, schema);
            return this;
        }

        /**
         * Declares a named definition, its shape being built now.
         *
         * @param name the name, {@code [A-Za-z0-9._-]+}, never declared twice
         * @param schema the builder of the shape, never {@code null}
         * @return this builder
         */
        public Builder define(String name, SchemaBuilder<?, ?> schema) {
            Objects.requireNonNull(name, "The name of a definition must not be null.");
            return define(name,
                    Schemas.buildPrefixed(Objects.requireNonNull(schema, "The shape of a definition must not be null."), "definitions." + name + "."));
        }

        /**
         * Sets the identifier of the schema, written as {@code $id}.
         *
         * <p>
         * The identifier must be a URI reference, absolute or relative, as the meta-schema of both dialects requires, and it may not carry a non-empty
         * fragment: the 2020-12 meta-schema refuses one ({@code ^[^#]*#?$}, an anchor is not an identifier there), and the model is the same for both dialects,
         * so {@code https://example.com/a.json#} passes and {@code https://example.com/a.json#anchor} does not. {@link #build()} refuses anything else, at the
         * location {@code $id}.
         *
         * @param id the identifier, never {@code null}
         * @return this builder
         */
        public Builder id(String id) {
            this.id = Objects.requireNonNull(id, "The identifier must not be null.");
            return this;
        }

        /**
         * Builds the document.
         *
         * @return the document
         * @throws InvalidSchemaException if the model is inconsistent
         */
        public SchemaDocument build() {
            if (root == null) {
                throw new InvalidSchemaException("root", "a document needs a root shape");
            }
            if (id != null) {
                // The meta-schema of both dialects declares `$id` as a URI reference: relative or absolute
                // is fine, anything a URI cannot parse is not.
                final URI uri;
                try {
                    uri = new URI(id);
                } catch (URISyntaxException e) {
                    throw new InvalidSchemaException("$id", "the identifier is not a URI reference: " + e.getReason());
                }
                // 2020-12 only allows an empty fragment (`^[^#]*#?$`); the model writes both dialects, so
                // it refuses for both what one of them would refuse.
                if (uri.getRawFragment() != null && !uri.getRawFragment().isEmpty()) {
                    throw new InvalidSchemaException("$id", "the identifier carries the fragment `#" + uri.getRawFragment()
                            + "`: only an empty fragment is allowed, a non-empty one is an anchor and not an identifier");
                }
            }
            for (String name : definitionNames) {
                if (!isValidDefinitionName(name)) {
                    throw new InvalidSchemaException("definitions." + name, "the name of a definition is `[A-Za-z0-9._-]+`");
                }
            }
            if (!duplicates.isEmpty()) {
                throw new InvalidSchemaException("definitions." + duplicates.getFirst(), "this definition is declared twice");
            }
            final ModelGraph graph = ModelGraph.of(root, definitions);
            refuseMissingReferences(graph);
            refuseInPlaceCycles();
            final SchemaDocument document = new SchemaDocument(root, definitions, id);
            checkDefaults(document, graph);
            return document;
        }

        /**
         * Rule 3 of data-model.md: each default value conforms to its shape. The check happens here, and not at the {@code build()} of the shape, because a
         * shape may contain references that only resolve in the document.
         */
        private static void checkDefaults(SchemaDocument document, ModelGraph graph) {
            final List<ModelGraph.Node> withDefault = new ArrayList<>();
            for (ModelGraph.Node node : graph.shapes()) {
                if (node.schema().metadata().hasDefault()) withDefault.add(node);
            }
            if (withDefault.isEmpty()) return;
            final Traversal traversal = new Traversal(document, ValidationOptions.defaults());
            for (ModelGraph.Node node : withDefault) {
                final Metadata metadata = node.schema().metadata();
                final ValidationReport report = traversal.validate(node.schema(), metadata.defaultValue());
                if (report.isSuccess()) continue;
                final Anomaly anomaly = report.errors().getFirst();
                final String inside = anomaly.path().isRoot() ? "" : " at " + anomaly.path();
                throw new InvalidSchemaException(node.location().isEmpty() ? "root" : node.location(),
                        "the default value does not conform to its shape" + inside + ": " + anomaly.message());
            }
        }

        private void refuseMissingReferences(ModelGraph graph) {
            for (ModelGraph.Node node : graph.shapes()) {
                if (node.schema() instanceof RefSchema ref && !definitions.containsKey(ref.name())) {
                    throw new InvalidSchemaException(node.location(), "no definition named \"" + ref.name() + "\" in this document");
                }
            }
        }

        /**
         * Rule 2 of data-model.md: no cycle of in-place edges, that is of shapes evaluated on the same value without descending into it ({@code A = ref(B)},
         * {@code B = ref(A)}, or a dependent shape that leads back to its object). Such a cycle always crosses a definition, so the walk goes from definition
         * to definition: each one leads to the definitions its in-place references name ({@link ModelGraph#inPlaceReferences(Schema)}), depth first, in model
         * order. A definition whose walk ended without a cycle is remembered, so each one is walked once and a chain of n references costs n steps instead of
         * n²/2. A cycle of references alone keeps the message of spec 001; one through another in-place part names the place of each edge.
         */
        private void refuseInPlaceCycles() {
            final Map<String, List<ModelGraph.Reference>> edges = new HashMap<>();
            final Set<String> ending = new HashSet<>();
            for (String start : definitions.keySet()) {
                if (ending.contains(start)) continue;
                // The names entered from the start, which is not one of them: a cycle is found when a name on the
                // path comes back, and the message lists the path in the order of the walk.
                final SequencedSet<String> path = new LinkedHashSet<>();
                final Deque<Iterator<ModelGraph.Reference>> pending = new ArrayDeque<>();
                pending.push(targets(start, edges).iterator());
                while (!pending.isEmpty()) {
                    final Iterator<ModelGraph.Reference> next = pending.peek();
                    if (!next.hasNext()) {
                        pending.pop();
                        if (!path.isEmpty()) ending.add(path.removeLast());
                        continue;
                    }
                    final String name = next.next().name();
                    // Every reference resolves here: refuseMissingReferences runs first.
                    if (ending.contains(name)) continue;
                    if (!path.add(name)) throw cycle(start, path, name, edges);
                    pending.push(targets(name, edges).iterator());
                }
                ending.add(start);
            }
        }

        private List<ModelGraph.Reference> targets(String name, Map<String, List<ModelGraph.Reference>> edges) {
            return edges.computeIfAbsent(name, key -> ModelGraph.inPlaceReferences(definitions.get(key)));
        }

        /** The refusal of a cycle: the definitions from the name met again to the end of the path, then back to it. */
        private static InvalidSchemaException cycle(String start, SequencedSet<String> path, String again, Map<String, List<ModelGraph.Reference>> edges) {
            final List<String> names = List.copyOf(path);
            final List<String> cycle = names.subList(names.indexOf(again), names.size());
            final List<String> places = new ArrayList<>();
            boolean references = true;
            for (int index = 0; index < cycle.size(); index++) {
                final String from = cycle.get(index);
                final String to = cycle.get((index + 1) % cycle.size());
                // The first reference of the definition to the next one: the walk followed it.
                final ModelGraph.Reference edge = edges.get(from).stream().filter(reference -> reference.name().equals(to)).findFirst().orElseThrow();
                references &= edge.location().isEmpty();
                places.add("definitions." + from + (edge.location().isEmpty() ? "" : "." + edge.location()));
            }
            if (references) {
                return new InvalidSchemaException("definitions." + start, "the references form a cycle without a container: " + path + " -> " + again);
            }
            return new InvalidSchemaException("definitions." + start,
                    "the in-place parts form a cycle that never descends into the value: " + path + " -> " + again + ", through " + String.join(", ", places));
        }
    }

}
