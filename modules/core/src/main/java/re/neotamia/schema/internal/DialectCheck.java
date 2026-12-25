package re.neotamia.schema.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.DialectException;

/**
 * The constructs a dialect cannot express, found before anything is written (FR-041, research.md R7).
 *
 * <p>
 * Not an API. The writer calls {@link #check(SchemaDocument, Dialect)} first: every shape of the document is walked in writing order (the root, then the named
 * definitions in declaration order, depth first, the children in model order, each instance once by identity), each refusal rule is asked about it, and a model
 * with at least one refused construct gives a {@link DialectException} that lists them all. Nothing is dropped or approximated.
 *
 * <p>
 * The list of the rules is empty in phase 1 of spec 002: each later phase adds the refusal of every construct it introduces that draft-07 cannot express, in
 * the same change. The package-private hook {@link #refuse(Rule)} lets the tests register a rule of their own.
 */
public final class DialectCheck {

    /** The refusals of the constructs of the model, phase by phase. */
    private static final List<Rule> RULES = List.of();

    /** The rules the tests register through {@link #refuse(Rule)}. */
    private static final List<Rule> REGISTERED = new CopyOnWriteArrayList<>();

    private DialectCheck() {}

    /**
     * Refuses a document the dialect cannot express.
     *
     * @param document the document, never {@code null}
     * @param dialect the dialect, never {@code null}
     * @throws DialectException if the document holds a construct the dialect cannot express
     */
    public static void check(SchemaDocument document, Dialect dialect) {
        if (RULES.isEmpty() && REGISTERED.isEmpty()) return;
        final List<DialectException.Refusal> refusals = new ArrayList<>();
        final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        final Deque<ModelGraph.Node> pending = new ArrayDeque<>();
        final List<Map.Entry<String, Schema>> definitions = List.copyOf(document.definitions().entrySet());
        for (int index = definitions.size() - 1; index >= 0; index--) {
            pending.push(node("definitions." + definitions.get(index).getKey(), definitions.get(index).getValue()));
        }
        pending.push(node("", document.root()));
        while (!pending.isEmpty()) {
            final ModelGraph.Node current = pending.pop();
            if (!visited.add(current.schema())) continue;
            for (Rule rule : rules()) {
                for (Refused refused : rule.refusals(current.schema(), dialect)) {
                    refusals.add(DialectException.Refusal.of(locate(current.location(), refused.keyword()), refused.construct()));
                }
            }
            final List<ModelGraph.Child> children = ModelGraph.children(current.schema());
            for (int index = children.size() - 1; index >= 0; index--) {
                pending.push(node(join(current.location(), children.get(index).location()), children.get(index).schema()));
            }
        }
        if (!refusals.isEmpty()) throw new DialectException(dialect, refusals);
    }

    /**
     * Registers a rule until the returned handle is closed, for the tests.
     *
     * @param rule the rule
     * @return the handle that withdraws it
     */
    static AutoCloseable refuse(Rule rule) {
        REGISTERED.add(rule);
        return () -> REGISTERED.remove(rule);
    }

    private static List<Rule> rules() {
        if (REGISTERED.isEmpty()) return RULES;
        final List<Rule> all = new ArrayList<>(RULES);
        all.addAll(REGISTERED);
        return all;
    }

    private static ModelGraph.Node node(String location, Schema schema) {
        return ModelGraph.node(location, schema);
    }

    private static String join(String location, String segment) {
        return location.isEmpty() ? segment : location + "." + segment;
    }

    /** The location of a refusal: the keyword after the location of its shape, {@code root} for the root shape itself. */
    private static String locate(String location, String keyword) {
        final String joined = keyword.isEmpty() ? location : join(location, keyword);
        return joined.isEmpty() ? "root" : joined;
    }

    /**
     * A refusal rule: the constructs of one shape a dialect cannot express.
     */
    @FunctionalInterface
    interface Rule {

        /**
         * The constructs of a shape the dialect cannot express.
         *
         * @param schema the shape
         * @param dialect the dialect
         * @return the refused constructs, in keyword order; empty when the dialect expresses the shape
         */
        List<Refused> refusals(Schema schema, Dialect dialect);
    }

    /**
     * A construct a rule refuses.
     *
     * @param keyword the keyword it sits at, relative to its shape, for example {@code unevaluatedProperties}; empty for the shape itself
     * @param construct the construct as written in JSON Schema, for example {@code minContains: 2}
     */
    record Refused(String keyword, String construct) {
    }
}
