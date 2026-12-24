package re.neotamia.schema;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SequencedMap;
import java.util.Set;
import java.util.regex.Pattern;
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
 * <li>a cycle of references that crosses no container ({@code A = ref(B)} and {@code B = ref(A)}), which would make the validation loop without consuming any
 * data;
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
            refuseMissingReferences();
            refuseReferenceCycles();
            final SchemaDocument document = new SchemaDocument(root, definitions, id);
            checkDefaults(document);
            return document;
        }

        /**
         * Rule 3 of data-model.md: each default value conforms to its shape. The check happens here, and not at the {@code build()} of the shape, because a
         * shape may contain references that only resolve in the document.
         */
        private void checkDefaults(SchemaDocument document) {
            final List<SchemaLocation> withDefault = new ArrayList<>();
            for (SchemaLocation location : shapes()) {
                if (location.schema().metadata().hasDefault()) withDefault.add(location);
            }
            if (withDefault.isEmpty()) return;
            final Traversal traversal = new Traversal(document, ValidationOptions.defaults());
            for (SchemaLocation location : withDefault) {
                final Metadata metadata = location.schema().metadata();
                final ValidationReport report = traversal.validate(location.schema(), metadata.defaultValue());
                if (report.isSuccess()) continue;
                final Anomaly anomaly = report.errors().getFirst();
                final String inside = anomaly.path().isRoot() ? "" : " at " + anomaly.path();
                throw new InvalidSchemaException(location.path().isEmpty() ? "root" : location.path(),
                        "the default value does not conform to its shape" + inside + ": " + anomaly.message());
            }
        }

        private void refuseMissingReferences() {
            for (SchemaLocation location : shapes()) {
                if (location.schema() instanceof RefSchema ref && !definitions.containsKey(ref.name())) {
                    throw new InvalidSchemaException(location.path(), "no definition named \"" + ref.name() + "\" in this document");
                }
            }
        }

        /**
         * Rule 2 of data-model.md: no cycle of references without a container. A definition whose references end on another shape is remembered, so the walk of
         * each chain stops at the first definition already known to end, and a chain of n references costs n steps instead of n²/2.
         */
        private void refuseReferenceCycles() {
            final Set<String> ending = new HashSet<>();
            for (String name : definitions.keySet()) {
                final Set<String> seen = new LinkedHashSet<>();
                Schema current = definitions.get(name);
                while (current instanceof RefSchema ref && !ending.contains(ref.name())) {
                    if (!seen.add(ref.name())) {
                        throw new InvalidSchemaException("definitions." + name,
                                "the references form a cycle without a container: " + seen + " -> " + ref.name());
                    }
                    current = definitions.get(ref.name());
                }
                ending.add(name);
                ending.addAll(seen);
            }
        }

        private List<SchemaLocation> shapes() {
            final List<SchemaLocation> found = new ArrayList<>();
            final Deque<SchemaLocation> pending = new ArrayDeque<>();
            pending.add(new SchemaLocation("", root));
            final List<String> names = new ArrayList<>(definitions.keySet());
            for (int index = names.size() - 1; index >= 0; index--) {
                pending.addFirst(new SchemaLocation("definitions." + names.get(index), definitions.get(names.get(index))));
            }
            final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
            while (!pending.isEmpty()) {
                final SchemaLocation location = pending.removeFirst();
                if (!visited.add(location.schema())) continue;
                found.add(location);
                children(location, pending);
            }
            return found;
        }

        private static void children(SchemaLocation location, Deque<SchemaLocation> pending) {
            final String path = location.path();
            if (location.schema() instanceof ObjectSchema object) {
                for (Map.Entry<String, Schema> property : object.properties().entrySet()) {
                    pending.addLast(new SchemaLocation(join(path, "properties." + property.getKey()), property.getValue()));
                }
                if (object.additional() instanceof ObjectSchema.Additional.Typed(Schema schema)) {
                    pending.addLast(new SchemaLocation(join(path, "additionalProperties"), schema));
                }
            } else if (location.schema() instanceof ArraySchema array) {
                pending.addLast(new SchemaLocation(join(path, "items"), array.items()));
            } else if (location.schema() instanceof MapSchema dictionary) {
                pending.addLast(new SchemaLocation(join(path, "values"), dictionary.values()));
            } else if (location.schema() instanceof TupleSchema tuple) {
                for (int item = 0; item < tuple.items().size(); item++) {
                    pending.addLast(new SchemaLocation(join(path, "items[" + item + "]"), tuple.items().get(item)));
                }
            }
        }

        private static String join(String path, String segment) {
            return path.isEmpty() ? segment : path + "." + segment;
        }
    }

    /**
     * A shape and its location in the model, used while the document is checked.
     *
     * @param path the location, for example {@code properties.servers.items}
     * @param schema the shape
     */
    private record SchemaLocation(String path, Schema schema) {
    }
}
