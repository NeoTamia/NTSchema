package re.neotamia.schema.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.write.Dialect;
import re.neotamia.schema.write.DialectException;

/**
 * The constructs a dialect cannot express, found before anything is written (FR-041, research.md R7).
 *
 * <p>
 * Not an API. The writer calls {@link #check(SchemaDocument, Dialect)} first: each refusal rule is asked about every shape of the document, and a model with at
 * least one refused construct gives a {@link DialectException} that lists them all. Nothing is dropped or approximated.
 *
 * <p>
 * The refusals come in the <strong>order of the writing</strong> (contract json-schema-output, "Draft-07 refusals"): the walk follows the plan of
 * {@link DefinitionPlanner} as {@link TreeWriter} does, the root inline first, then the definitions of the plan in their order (the named ones, then the
 * extracted ones), a shape the plan names standing for a reference everywhere but in its own definition. Inside a shape, its refusals and its children come in
 * the keyword order of {@link TreeWriter#KEYWORD_ORDER}, a refusal before the children of its keyword, the children of one keyword in the order the dialect
 * writes them. The location of a refusal is the place of its shape in the model: its first written occurrence for an extracted definition, as the name of that
 * definition is (spec 001, research.md R9); a shape met twice is walked once.
 *
 * <p>
 * The list of the rules is empty in phase 1 of spec 002: each later phase adds the refusal of every construct it introduces that draft-07 cannot express, in
 * the same change. The package-private hook {@link #refuse(Rule, Runnable)} lets the tests of the calling thread register a rule of their own.
 */
public final class DialectCheck {

    /** The refusals of the constructs of the model, phase by phase. */
    private static final List<Rule> RULES = List.of();

    /** The rules the tests register through {@link #refuse(Rule, Runnable)}, for their own thread only. */
    private static final ThreadLocal<List<Rule>> REGISTERED = ThreadLocal.withInitial(ArrayList::new);

    private DialectCheck() {}

    /**
     * Refuses a document the dialect cannot express.
     *
     * @param document the document, never {@code null}
     * @param dialect the dialect, never {@code null}
     * @throws DialectException if the document holds a construct the dialect cannot express
     */
    public static void check(SchemaDocument document, Dialect dialect) {
        final List<Rule> registered = REGISTERED.get();
        if (RULES.size() + registered.size() == 0) return;
        final List<Rule> rules = new ArrayList<>(RULES);
        rules.addAll(registered);
        final DefinitionPlanner.Plan plan = DefinitionPlanner.plan(document);
        final Walk walk = new Walk(rules, dialect, plan);
        walk.run(document.root(), "", null);
        plan.definitions().forEach((name, schema) -> {
            final String location = document.definitions().containsKey(name) ? "definitions." + name : walk.firstLocation(schema, name);
            walk.run(schema, location, name);
        });
        if (!walk.refusals.isEmpty()) throw new DialectException(dialect, walk.refusals);
    }

    /**
     * Registers a rule for the calling thread while a body runs, for the tests: the rule is withdrawn when the body returns or throws.
     *
     * @param rule the rule
     * @param body what runs with the rule registered
     */
    static void refuse(Rule rule, Runnable body) {
        REGISTERED.get().add(rule);
        try {
            body.run();
        } finally {
            REGISTERED.get().remove(rule);
        }
    }

    /**
     * One walk of a document in writing order.
     */
    private static final class Walk {

        private final List<Rule> rules;
        private final Dialect dialect;
        private final DefinitionPlanner.Plan plan;
        private final List<DialectException.Refusal> refusals = new ArrayList<>();
        private final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        private final Map<Schema, String> first = new IdentityHashMap<>();

        Walk(List<Rule> rules, Dialect dialect, DefinitionPlanner.Plan plan) {
            this.rules = rules;
            this.dialect = dialect;
            this.plan = plan;
        }

        /** The location of an extracted definition: the first place the walk met it, as a reference. */
        String firstLocation(Schema schema, String name) {
            return first.getOrDefault(schema, "definitions." + name);
        }

        /**
         * Walks a shape written at a location, depth first.
         *
         * @param root the shape
         * @param location its location in the model
         * @param ownName the name of the definition it is the body of, {@code null} outside a definition
         */
        void run(Schema root, String location, String ownName) {
            final Deque<Step> pending = new ArrayDeque<>();
            pending.push(new Step(root, location, ownName, null));
            while (!pending.isEmpty()) {
                final Step step = pending.pop();
                if (step.refusal() != null) {
                    refusals.add(step.refusal());
                    continue;
                }
                final String named = plan.nameOf(step.schema());
                if (named != null && !named.equals(step.ownName())) {
                    // Written as a reference here: its definition is walked later, at its own place in the plan.
                    first.putIfAbsent(step.schema(), step.location());
                    continue;
                }
                if (!visited.add(step.schema())) continue;
                final List<Step> steps = expand(step);
                for (int index = steps.size() - 1; index >= 0; index--) {
                    pending.push(steps.get(index));
                }
            }
        }

        /** The refusals of a shape and its children, in writing order. */
        private List<Step> expand(Step step) {
            final List<Ranked> ranked = new ArrayList<>();
            for (Rule rule : rules) {
                for (Refused refused : rule.refusals(step.schema(), dialect)) {
                    final DialectException.Refusal refusal = DialectException.Refusal.of(locate(step.location(), refused.keyword()), refused.construct());
                    final int rank = refused.keyword().isEmpty() ? -1 : rank(keywordOf(refused.keyword()));
                    ranked.add(new Ranked(rank, -1, new Step(null, null, null, refusal)));
                }
            }
            final List<ModelGraph.Child> children = ModelGraph.children(step.schema());
            for (int index = 0; index < children.size(); index++) {
                final ModelGraph.Child child = children.get(index);
                final Step next = new Step(child.schema(), join(step.location(), child.location()), null, null);
                ranked.add(new Ranked(rank(written(child)), place(step.schema(), child, index), next));
            }
            ranked.sort(Comparator.comparingInt(Ranked::rank).thenComparingInt(Ranked::place));
            return ranked.stream().map(Ranked::step).toList();
        }

        /** The keyword the dialect writes a child under. */
        private String written(ModelGraph.Child child) {
            return switch (child.keyword()) {
                case "values" -> "additionalProperties";
                case "dependentSchemas" -> dialect == Dialect.DRAFT_07 ? "dependencies" : "dependentSchemas";
                case "items" -> dialect == Dialect.DRAFT_2020_12 && child.location().startsWith("items[") ? "prefixItems" : "items";
                default -> child.keyword();
            };
        }

        /**
         * The place of a child among the children of its keyword: the model order, except the dependent shapes of draft-07, written in one {@code dependencies}
         * object after the keys of {@code dependentRequired}.
         */
        private int place(Schema parent, ModelGraph.Child child, int index) {
            if (dialect != Dialect.DRAFT_07 || !(parent instanceof ObjectSchema object) || !"dependentSchemas".equals(child.keyword())) return index;
            final String key = child.location().substring("dependentSchemas.".length());
            final List<String> required = List.copyOf(object.dependentRequired().keySet());
            final int at = required.indexOf(key);
            return at >= 0 ? at : required.size() + index;
        }
    }

    private static int rank(String keyword) {
        final int rank = TreeWriter.KEYWORD_ORDER.indexOf(keyword);
        return rank >= 0 ? rank : TreeWriter.KEYWORD_ORDER.indexOf(TreeWriter.EXTENSIONS);
    }

    /** The keyword of a relative location: {@code minContains} for {@code minContains}, {@code properties} for {@code properties.x}. */
    private static String keywordOf(String location) {
        int end = location.length();
        final int dot = location.indexOf('.');
        if (dot >= 0) end = dot;
        final int bracket = location.indexOf('[');
        if (bracket >= 0 && bracket < end) end = bracket;
        return location.substring(0, end);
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
     * A step of the walk: a shape to expand, or a refusal to report.
     *
     * @param schema the shape, {@code null} for a refusal
     * @param location the location of the shape
     * @param ownName the name of the definition the shape is the body of, {@code null} otherwise
     * @param refusal the refusal, {@code null} for a shape
     */
    private record Step(Schema schema, String location, String ownName, DialectException.Refusal refusal) {
    }

    /**
     * A step and its place in the writing of its shape.
     *
     * @param rank the rank of its keyword, {@code -1} for a refusal of the whole shape
     * @param place its place among the steps of its keyword, {@code -1} for a refusal, before the children
     * @param step the step
     */
    private record Ranked(int rank, int place, Step step) {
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
