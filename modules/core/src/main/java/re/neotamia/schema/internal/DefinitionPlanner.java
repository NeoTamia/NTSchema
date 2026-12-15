package re.neotamia.schema.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.Set;
import java.util.regex.Pattern;
import re.neotamia.schema.ArraySchema;
import re.neotamia.schema.MapSchema;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.RefSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.TupleSchema;

/**
 * The definitions of a document: the named ones, then the anonymous instances the writer extracts.
 *
 * <p>Not an API. The plan is computed once per writing, before the traversal that produces the tree, and it
 * is deterministic: the same model gives the same names, in the same order (FR-015). The rules are those of
 * {@code research.md} R9:
 *
 * <ol>
 *   <li>the traversal starts at the root, then goes through the named definitions in their declaration order,
 *       the properties of an object in the order of the model;
 *   <li>one same <strong>instance</strong> of a shape other than a {@code RefSchema}, met at least twice, is
 *       extracted; two equal but distinct instances stay inline. The count is by identity, and the children of
 *       an instance met again are not walked again: the instance is written once, in the extracted
 *       definition;
 *   <li>the shape of a named definition is never extracted: it is written inline, under its name, and every
 *       other occurrence of that instance is a reference to it. An anonymous occurrence of it does not
 *       descend either — the path under it is not written — so its children are named through the definition;
 *   <li>the name of an extracted definition is the path of its first written occurrence, its segments joined
 *       by {@code .}, and the vocabulary of a segment is: the name of a property, {@code items} for the items
 *       of a list, {@code items.N} for the N-th item of a tuple, {@code values} for the values of a
 *       dictionary, {@code additionalProperties} for the typed keys of an object, and the name of the
 *       definition the path starts in, as a prefix;
 *   <li>a segment keeps the characters of {@code [A-Za-z0-9._-]} and turns the others into {@code _}; an
 *       empty segment is {@code _}, and the empty path — an extracted root — is {@code root};
 *   <li>a name already taken — by a named definition or by an earlier extraction — takes the suffix
 *       {@code -2}, {@code -3}…;
 *   <li>an instance that is the shape of several named definitions is written under the first of them, and
 *       the others are a reference to it.
 * </ol>
 *
 * <p>The plan is also the identity table the traversal asks for a name: {@link Plan#nameOf(Schema)} answers
 * {@code null} for a shape that is written inline.
 */
final class DefinitionPlanner {

    /** The characters a name of definition may hold: {@code [A-Za-z0-9._-]}. */
    private static final Pattern ILLEGAL = Pattern.compile("[^A-Za-z0-9._-]");

    /** The name of an extracted shape whose path is empty, that is the root of the document. */
    private static final String ROOT_NAME = "root";

    private DefinitionPlanner() {}

    /**
     * Plans the definitions of a document.
     *
     * @param document the document, never {@code null}
     * @return the plan
     */
    static Plan plan(SchemaDocument document) {
        final Map<Schema, String> named = new IdentityHashMap<>();
        document.definitions().forEach((name, schema) -> named.putIfAbsent(schema, name));

        final List<Schema> order = new ArrayList<>();
        final Map<Schema, Integer> counts = new IdentityHashMap<>();
        final Map<Schema, List<String>> firstPaths = new IdentityHashMap<>();
        final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        walk(document, named, order, counts, firstPaths, visited);

        final SequencedMap<String, Schema> definitions = new LinkedHashMap<>(document.definitions());
        final Set<String> taken = new LinkedHashSet<>(definitions.keySet());
        final Map<Schema, String> names = new IdentityHashMap<>(named);
        for (Schema schema : order) {
            if (named.containsKey(schema)) continue;
            if (schema instanceof RefSchema) continue;
            if (counts.getOrDefault(schema, 0) < 2) continue;
            final String name = unique(nameOf(firstPaths.get(schema)), taken);
            taken.add(name);
            definitions.put(name, schema);
            names.put(schema, name);
        }
        return new Plan(definitions, names);
    }

    private static void walk(
            SchemaDocument document,
            Map<Schema, String> named,
            List<Schema> order,
            Map<Schema, Integer> counts,
            Map<Schema, List<String>> firstPaths,
            Set<Schema> visited) {
        final Deque<Step> pending = new ArrayDeque<>();
        final List<Map.Entry<String, Schema>> definitions =
                List.copyOf(document.definitions().entrySet());
        for (int index = definitions.size() - 1; index >= 0; index--) {
            final Map.Entry<String, Schema> definition = definitions.get(index);
            pending.push(new Step(definition.getValue(), List.of(definition.getKey()), false));
        }
        pending.push(new Step(document.root(), List.of(), true));
        while (!pending.isEmpty()) {
            final Step step = pending.pop();
            final Schema schema = step.schema();
            // The shape of a named definition is written inline under its own name, wherever the walk meets
            // it: an anonymous occurrence of that instance is a reference in the output, so the walk does not
            // descend into it and the path it holds is not a written path. The children of the instance are
            // reached through the step of its definition, whose schema is the prefix of their name.
            if (step.anonymous() && named.containsKey(schema)) continue;
            if (!visited.add(schema)) {
                if (!named.containsKey(schema) && !(schema instanceof RefSchema)) {
                    counts.merge(schema, 1, Integer::sum);
                }
                continue;
            }
            if (step.anonymous()) {
                order.add(schema);
                firstPaths.put(schema, step.segments());
                counts.put(schema, 1);
            }
            final List<Step> children = children(schema, step.segments());
            for (int index = children.size() - 1; index >= 0; index--) {
                pending.push(children.get(index));
            }
        }
    }

    /** The shapes a shape holds, in the order of the model, each with the path of its occurrence. */
    private static List<Step> children(Schema schema, List<String> segments) {
        final List<Step> children = new ArrayList<>();
        if (schema instanceof ObjectSchema object) {
            object.properties()
                    .forEach((name, property) -> children.add(new Step(property, append(segments, name), true)));
            if (object.additional() instanceof ObjectSchema.Additional.Typed typed) {
                children.add(new Step(typed.schema(), append(segments, "additionalProperties"), true));
            }
        } else if (schema instanceof ArraySchema array) {
            children.add(new Step(array.items(), append(segments, "items"), true));
        } else if (schema instanceof TupleSchema tuple) {
            for (int index = 0; index < tuple.items().size(); index++) {
                children.add(new Step(
                        tuple.items().get(index), append(append(segments, "items"), Integer.toString(index)), true));
            }
        } else if (schema instanceof MapSchema dictionary) {
            children.add(new Step(dictionary.values(), append(segments, "values"), true));
        }
        return children;
    }

    private static List<String> append(List<String> segments, String segment) {
        final List<String> extended = new ArrayList<>(segments.size() + 1);
        extended.addAll(segments);
        extended.add(segment);
        return List.copyOf(extended);
    }

    /**
     * The name a path gives: its segments joined by {@code .}, each one with its illegal characters replaced
     * and an empty one replaced by {@code _}. The empty path, that is the root of the document, is
     * {@code root}.
     */
    private static String nameOf(List<String> segments) {
        if (segments.isEmpty()) return ROOT_NAME;
        final List<String> written = new ArrayList<>(segments.size());
        for (String segment : segments) {
            final String replaced = ILLEGAL.matcher(segment).replaceAll("_");
            written.add(replaced.isEmpty() ? "_" : replaced);
        }
        return String.join(".", written);
    }

    private static String unique(String base, Set<String> taken) {
        if (!taken.contains(base)) return base;
        for (int suffix = 2; ; suffix++) {
            final String candidate = base + "-" + suffix;
            if (!taken.contains(candidate)) return candidate;
        }
    }

    /**
     * The definitions of a document and the names the traversal writes as references.
     */
    static final class Plan {

        private final SequencedMap<String, Schema> definitions;
        private final Map<Schema, String> names;

        private Plan(SequencedMap<String, Schema> definitions, Map<Schema, String> names) {
            this.definitions = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(definitions));
            this.names = new IdentityHashMap<>(names);
        }

        /**
         * The definitions to write: the named ones in their declaration order, then the extracted ones in
         * order of first encounter.
         *
         * @return an unmodifiable map, name to shape
         */
        SequencedMap<String, Schema> definitions() {
            return definitions;
        }

        /**
         * The name of the definition to reference in place of a shape, by identity.
         *
         * @param schema the shape, never {@code null}
         * @return the name, or {@code null} when the shape is written inline
         */
        String nameOf(Schema schema) {
            return names.get(schema);
        }
    }

    /**
     * A shape to visit, with the path of the occurrence and whether it starts a subtree the writer writes
     * anonymously.
     *
     * @param schema the shape
     * @param segments the path of the occurrence in the model
     * @param anonymous {@code false} for the shape of a named definition, which is never extracted
     */
    private record Step(Schema schema, List<String> segments, boolean anonymous) {}
}
