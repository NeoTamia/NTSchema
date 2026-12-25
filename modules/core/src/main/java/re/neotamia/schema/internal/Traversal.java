package re.neotamia.schema.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;
import re.neotamia.schema.internal.Frame.Position;
import re.neotamia.schema.AnySchema;
import re.neotamia.schema.ArraySchema;
import re.neotamia.schema.BooleanSchema;
import re.neotamia.schema.EnumSchema;
import re.neotamia.schema.IntegerSchema;
import re.neotamia.schema.MapSchema;
import re.neotamia.schema.NullSchema;
import re.neotamia.schema.NumberSchema;
import re.neotamia.schema.ObjectSchema;
import re.neotamia.schema.RefSchema;
import re.neotamia.schema.Schema;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.StringFormat;
import re.neotamia.schema.StringSchema;
import re.neotamia.schema.TupleSchema;
import re.neotamia.schema.validate.Anomaly;
import re.neotamia.schema.validate.Category;
import re.neotamia.schema.validate.Path;
import re.neotamia.schema.validate.ValidationOptions;
import re.neotamia.schema.validate.ValidationReport;

/**
 * The traversal of a value against a model: the whole of the validation, and the reason it never throws.
 *
 * <p>
 * Not an API. The traversal is <strong>iterative</strong> (an explicit stack, research.md R11): a value nested over a hundred thousand levels, a cyclic value
 * and ten thousand anomalies all produce a report instead of a {@code StackOverflowError} or an exception. The order is the one of the report-format contracts
 * of specs 001 and 002 ("Order of one validation"): depth-first, in the order of the data; for one value, {@code missing-value} or {@code wrong-type} and
 * nothing else, otherwise its own keywords in a fixed order (format, pattern, length, bounds, multiple, enumeration, size, duplicates, missing keys in the
 * order of {@code required}, then those of the dependencies in declaration order), then the unknown keys and the children <em>in the order of the data</em>.
 *
 * <p>
 * Anomalies are pushed onto the same stack as the checks, so that the unknown keys and the children of an object interleave exactly as the data orders them. A
 * container pushes an exit marker under its children, which keeps the set of the containers of the current path: a container met again gives one
 * {@code cyclic-value} anomaly and is not traversed. The exit also remembers a container whose traversal added no anomaly, which is not traversed again when
 * another path leads to it against the same shape (see {@link Containers}).
 *
 * <p>
 * Every check reports into a {@link Frame}. A shape without parts reports straight into the frame of its caller, so a model of spec 001 fills the root frame
 * only. A shape with <strong>parts</strong> evaluated on the same value (the dependent shapes of an object whose key is present) evaluates its own keywords and
 * each part in a frame of its own, the own keywords first, so a container is never on the current path twice for the same value; a {@code Join} task under them
 * merges the frames into the frame of the check once they are complete: in data order through the positions the frames record, an anomaly identical to one
 * already merged at the same place kept once (research.md R9, FR-053). Under a {@code Join}, a finished check of a container is remembered by container, shape
 * and path and replayed when it comes again, which keeps two parts that check the same child from doubling the work at each level.
 */
public final class Traversal {

    /** The free shape the undeclared keys of an open object, the extra names of a closed one and the content of a free shape are checked against. */
    private static final AnySchema ANY = Schemas.any().build();

    private final SchemaDocument document;
    private final ValidationOptions options;
    private final Map<StringSchema, Pattern> patterns;
    private final JsonHash hash;

    /**
     * A traversal of a document with its options.
     *
     * @param document the document, never {@code null}
     * @param options the options, never {@code null}
     */
    public Traversal(SchemaDocument document, ValidationOptions options) {
        this(document, options, new JsonHash());
    }

    /**
     * A traversal of a document with its options and the hash of the duplicates of its sets.
     *
     * @param document the document, never {@code null}
     * @param options the options, never {@code null}
     * @param hash the hash of the items of a set, keyed by its own secret
     */
    Traversal(SchemaDocument document, ValidationOptions options, JsonHash hash) {
        this.document = document;
        this.options = options;
        this.patterns = compilePatterns(document);
        this.hash = hash;
    }

    /**
     * Validates a value against the root of the document.
     *
     * @param data the value, {@code null} included
     * @return the report of the anomalies
     */
    public ValidationReport validate(Object data) {
        return validate(document.root(), data);
    }

    /**
     * Validates a value against one shape of the document, at the root path. Also used by the check of the defaults of the document.
     *
     * @param schema the shape, never {@code null}
     * @param data the value, {@code null} included
     * @return the report of the anomalies
     */
    public ValidationReport validate(Schema schema, Object data) {
        return ValidationReport.of(evaluate(schema, data).anomalies());
    }

    /**
     * Evaluates a value against the root of the document, for the tests of the frames.
     *
     * @param data the value, {@code null} included
     * @return the root frame of the validation
     */
    Frame evaluate(Object data) {
        return evaluate(document.root(), data);
    }

    /**
     * Evaluates a value against one shape, at the root path: the root frame receives the report. A shape without parts reports straight into the frame of its
     * check, so a model of spec 001 never creates another frame (research.md R9).
     */
    private Frame evaluate(Schema schema, Object data) {
        return evaluate(schema, data, new Containers());
    }

    /**
     * Tells whether a validation of a value against the root remembers a container as clean for a shape, for the tests of the {@code Join}.
     *
     * @param data the value
     * @param container the container, by identity
     * @param schema the shape, by identity
     * @return {@code true} if the container was validated against the shape without a single anomaly
     */
    boolean remembersClean(Object data, Object container, Schema schema) {
        final Containers containers = new Containers();
        evaluate(document.root(), data, containers);
        return containers.isClean(container, schema);
    }

    private Frame evaluate(Schema schema, Object data, Containers containers) {
        final Frame report = new Frame(false);
        final Deque<Task> tasks = new ArrayDeque<>();
        tasks.push(new Check(schema, data, Path.root(), report, null));
        while (!tasks.isEmpty()) {
            final Task task = tasks.pop();
            switch (task) {
                case Exit exit -> containers.leave(exit);
                case Emit emit -> emit.frame().add(emit.anomaly(), emit.position());
                case Join join -> join(join, containers);
                case null, default -> check((Check) task, tasks, containers);
            }
        }
        return report;
    }

    /**
     * Combines the frames of the parts of a shape once they are all complete: they are merged into the frame of the check, in data order and without the
     * duplicates (FR-053), and the result is remembered as for any finished check of a container (see {@link Containers}). Only an object has parts in this
     * phase, so the value of a Join is always a container.
     */
    private static void join(Join join, Containers containers) {
        join.target().merge(join.parts());
        containers.finish(join.value(), join.schema(), join.check(), join.anomalies());
    }

    private void check(Check check, Deque<Task> tasks, Containers containers) {
        final Schema schema = check.schema();
        final Object value = check.value();
        if (schema instanceof AnySchema) {
            if (value != null) checkGeneric(check, tasks, containers);
            return;
        }
        if (value == null) {
            if (schema.nullable()) return;
            report(check, anomaly(check.path(), Category.MISSING_VALUE, typeName(schema), null));
            return;
        }
        switch (schema) {
            case NullSchema ignored -> report(check, anomaly(check.path(), Category.WRONG_TYPE, "null", value));
            case StringSchema text -> checkText(text, check);
            case IntegerSchema integer -> checkInteger(integer, check);
            case NumberSchema number -> checkNumber(number, check);
            case BooleanSchema ignored -> {
                if (!(value instanceof Boolean)) report(check, anomaly(check.path(), Category.WRONG_TYPE, "boolean", value));
            }
            case EnumSchema enumeration -> checkEnumeration(enumeration, check);
            case ObjectSchema object -> checkObject(object, check, tasks, containers);
            case ArraySchema array -> checkArray(array, check, tasks, containers);
            case TupleSchema tuple -> checkTuple(tuple, check, tasks, containers);
            case MapSchema dictionary -> checkDictionary(dictionary, check, tasks, containers);
            // A reference is the last shape of the sealed hierarchy: every other one has a case above.
            case null, default -> tasks.push(check.with(document.resolve((RefSchema) schema)));
        }
    }

    /** Reports an anomaly at the value of a check, into the frame of the check. */
    private static void report(Check check, Anomaly anomaly) {
        check.frame().add(anomaly, check.position());
    }

    /**
     * A value of a free shape, of an undeclared key of an open object or of an extra name: any generic value (data-model.md), so a scalar passes, a container
     * is traversed like the others, with the same set of the containers of the path, and anything else is {@code wrong-type}.
     */
    private void checkGeneric(Check check, Deque<Task> tasks, Containers containers) {
        final Object value = check.value();
        final Path path = check.path();
        if (JsonValues.isScalar(value) || containers.isClean(value, ANY)) return;
        final int before = check.frame().size();
        final List<Task> children = new ArrayList<>();
        if (value instanceof Map<?, ?> map) {
            final Path first = containers.first(value);
            if (first != null) {
                report(check, cyclic(path, "object", first));
                return;
            }
            if (containers.replays(check, ANY)) return;
            final Map<String, Boolean> texts = texts(map);
            int index = 0;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                final int at = index++;
                if (admits(check, at, entry.getKey(), texts, children)) {
                    children.add(check.child(ANY, entry.getValue(), path.key((String) entry.getKey()), at));
                }
            }
        } else if (value instanceof List<?> list) {
            final Path first = containers.first(value);
            if (first != null) {
                report(check, cyclic(path, "list", first));
                return;
            }
            if (containers.replays(check, ANY)) return;
            int index = 0;
            for (Object item : list) {
                children.add(check.child(ANY, item, path.index(index), index++));
            }
        } else {
            report(check, anomaly(path, Category.WRONG_TYPE, "generic value", value));
            return;
        }
        tasks.push(new Exit(value, ANY, check, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkText(StringSchema schema, Check check) {
        final Object value = check.value();
        final Path path = check.path();
        if (!(value instanceof String text)) {
            report(check, anomaly(path, Category.WRONG_TYPE, "text", value));
            return;
        }
        final Optional<StringFormat> format = schema.format();
        if (format.isPresent() && !Formats.matches(format.get(), text)) {
            report(check, anomaly(path, Category.INVALID_FORMAT, Formats.expected(format.get()), value));
        }
        final Optional<String> declared = schema.pattern();
        if (declared.isPresent()) checkPattern(schema, declared.get(), text, check);
        final int length = text.codePointCount(0, text.length());
        if (schema.minLength().isPresent() && length < schema.minLength().getAsInt()) {
            report(check, anomaly(path, Category.INVALID_LENGTH, "length >= " + schema.minLength().getAsInt(), value));
        }
        if (schema.maxLength().isPresent() && length > schema.maxLength().getAsInt()) {
            report(check, anomaly(path, Category.INVALID_LENGTH, "length <= " + schema.maxLength().getAsInt(), value));
        }
    }

    /**
     * The pattern of a text shape. The pattern belongs to the author of the model, and {@code java.util.regex} recurses once per repetition of a group: a long
     * enough text overflows the stack whatever the pattern is checked with. The validation never throws (FR-020), so that text gets a {@code pattern-mismatch}
     * anomaly whose message says the match could not be decided.
     */
    private void checkPattern(StringSchema schema, String declared, String text, Check check) {
        final Path path = check.path();
        final String expected = "match for " + declared;
        try {
            if (patternOf(schema).matcher(text).find()) return;
        } catch (StackOverflowError e) {
            final String found = Anomaly.render(text);
            report(check, Anomaly.builder(path, Category.PATTERN_MISMATCH).severity(options.severityOf(Category.PATTERN_MISMATCH)).expected(expected)
                    .found(found).message("Expected " + expected + ", found " + found + ": the text is too long to decide the match.").build());
            return;
        }
        report(check, anomaly(path, Category.PATTERN_MISMATCH, expected, text));
    }

    private void checkInteger(IntegerSchema schema, Check check) {
        final Object value = check.value();
        final Bounds bounds = bounds(schema);
        if (JsonValues.isIntegerNumber(value)) {
            checkBounds(bounds, check);
            return;
        }
        if (!JsonValues.isDecimalNumber(value)) {
            report(check, anomaly(check.path(), Category.WRONG_TYPE, "integer", value));
            return;
        }
        if (!isWhole(JsonValues.toBigDecimal((Number) value))) {
            report(check, anomaly(check.path(), Category.WRONG_TYPE, "integer", value));
            return;
        }
        report(check, anomaly(check.path(), Category.DECIMAL_FOR_INTEGER, "integer", value));
        checkBounds(bounds, check);
    }

    private void checkNumber(NumberSchema schema, Check check) {
        final Object value = check.value();
        if (!JsonValues.isIntegerNumber(value) && !JsonValues.isDecimalNumber(value)) {
            report(check, anomaly(check.path(), Category.WRONG_TYPE, "decimal", value));
            return;
        }
        checkBounds(bounds(schema), check);
    }

    /** The bounds and the multiple of a numeric shape, in the order of the report-format contract. */
    private void checkBounds(Bounds bounds, Check check) {
        final Object value = check.value();
        final BigDecimal decimal = JsonValues.toBigDecimal((Number) value);
        if (!bounds.respected(decimal)) {
            report(check, anomaly(check.path(), Category.OUT_OF_RANGE, bounds.expected(), value));
        }
        if (bounds.multipleOf() != null) {
            final BigDecimal multiple = JsonValues.toBigDecimal(bounds.multipleOf());
            if (!isMultiple(decimal, multiple)) {
                report(check, anomaly(check.path(), Category.NOT_MULTIPLE_OF, "multiple of " + Anomaly.render(bounds.multipleOf()), value));
            }
        }
    }

    /**
     * Tells whether a decimal has no fractional part. A scale of zero or below always gives a whole number, and is never stripped: stripping the trailing zeros
     * of {@code 10E+2147483648}, whose scale is {@link Integer#MIN_VALUE}, would overflow the scale and throw {@link ArithmeticException}. A positive scale can
     * only decrease when stripped, so it cannot overflow.
     */
    private static boolean isWhole(BigDecimal value) {
        return value.scale() <= 0 || value.stripTrailingZeros().scale() <= 0;
    }

    /**
     * Tells whether a value is an integral multiple of another without ever expanding them: a huge exponent makes {@link BigDecimal#remainder(BigDecimal)}
     * allocate a number of the size of the exponent. Nothing is stripped either, since stripping a scale of {@link Integer#MIN_VALUE} overflows.
     *
     * <p>
     * With {@code v = a·10^-s} and {@code m = b·10^-t} (unscaled values and scales), {@code v/m = (a/b)·10^(t-s)}. When {@code t >= s}, {@code b} must divide
     * {@code a·10^(t-s)}, which {@code modPow} decides in a logarithmic number of steps, whatever the exponent. Otherwise {@code b·10^(s-t)} must divide
     * {@code a}: when {@code 10^(s-t)} has more digits than {@code a} it cannot, and when it has fewer it is no larger than {@code a}, so the divisor is built
     * without expanding anything.
     */
    private static boolean isMultiple(BigDecimal value, BigDecimal multiple) {
        final BigInteger unscaled = value.unscaledValue();
        if (unscaled.signum() == 0) return true;
        final BigInteger factor = multiple.unscaledValue();
        final long shift = (long) multiple.scale() - value.scale();
        if (shift >= 0) {
            return unscaled.mod(factor).multiply(BigInteger.TEN.modPow(BigInteger.valueOf(shift), factor)).mod(factor).signum() == 0;
        }
        if (-shift >= value.precision()) return false;
        return unscaled.mod(factor.multiply(BigInteger.TEN.pow((int) -shift))).signum() == 0;
    }

    private void checkEnumeration(EnumSchema schema, Check check) {
        final Object value = check.value();
        final Path path = check.path();
        if (!JsonValues.isScalar(value)) {
            report(check, anomaly(path, Category.WRONG_TYPE, oneOf(schema.values()), value));
            return;
        }
        for (Object declared : schema.values()) {
            if (JsonValues.equalsJson(declared, value)) return;
        }
        final String expected = oneOf(schema.values());
        final String found = Anomaly.render(value);
        final StringBuilder message = new StringBuilder("Expected ").append(expected).append(", found ").append(found);
        final List<String> candidates = new ArrayList<>();
        for (Object declared : schema.values()) {
            if (declared instanceof String text) candidates.add(text);
        }
        if (value instanceof String text) {
            final StringBuilder withSuggestion = new StringBuilder(message);
            suggestion(text, candidates, withSuggestion);
            if (withSuggestion.length() > message.length()) {
                report(check, Anomaly.builder(path, Category.NOT_IN_ENUM).severity(options.severityOf(Category.NOT_IN_ENUM)).expected(expected).found(found)
                        .message(withSuggestion.toString()).build());
                return;
            }
        }
        report(check, Anomaly.builder(path, Category.NOT_IN_ENUM).severity(options.severityOf(Category.NOT_IN_ENUM)).expected(expected).found(found)
                .message(message.append('.').toString()).build());
    }

    private void checkObject(ObjectSchema schema, Check check, Deque<Task> tasks, Containers containers) {
        final Object value = check.value();
        final Path path = check.path();
        if (!(value instanceof Map<?, ?> map)) {
            report(check, anomaly(path, Category.WRONG_TYPE, "object", value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            report(check, cyclic(path, "object", first));
            return;
        }
        if (containers.replays(check, schema)) return;
        final Set<String> present = hasKeyRules(schema) ? textKeys(map) : Set.of();
        final List<Schema> parts = schema.dependentSchemas().isEmpty() ? List.of() : dependentParts(schema, present);
        // The own keywords of the object go into a frame of their own when a dependent shape applies, so that the Join
        // merges them with the dependent shapes in data order; otherwise they report straight into the frame of the check.
        final Check own = parts.isEmpty() ? check : join(check, schema, parts, tasks);
        final int before = own.frame().size();
        checkSize(own, map.size(), schema.minProperties(), schema.maxProperties());
        checkRequired(schema, present, own);
        checkDependentRequired(schema, present, own);
        final List<Task> children = new ArrayList<>();
        final List<String> declared = admittedKeys(schema);
        final Map<String, Boolean> texts = texts(map);
        int index = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            final int at = index++;
            if (!admits(own, at, entry.getKey(), texts, children)) continue;
            final String name = (String) entry.getKey();
            final Schema property = schema.properties().get(name);
            if (property != null) {
                children.add(own.child(property, entry.getValue(), path.key(name), at));
                continue;
            }
            if (schema.additional() instanceof ObjectSchema.Additional.Typed typed) {
                children.add(own.child(typed.schema(), entry.getValue(), path.key(name), at));
            } else if (schema.additional() instanceof ObjectSchema.Additional.Closed && !schema.extraNames().contains(name)) {
                children.add(own.emit(unknownKey(path.key(name), name, declared), at));
            } else {
                children.add(own.child(ANY, entry.getValue(), path.key(name), at));
            }
        }
        // Under a Join, the container is clean only once its parts pass too: the Join decides, not the exit.
        tasks.push(new Exit(value, own == check ? schema : null, own, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    /**
     * Evaluates the parts of a shape on the value of a check, each in a frame of its own (research.md R9): a {@code Join} under the checks of the parts merges
     * them into the frame of the check once they are all complete, the own keywords of the shape first. The own keywords are traversed before the parts, so a
     * container is never on the current path twice for the same value. The positions start at the place of the value in the frame of the check, or at the value
     * itself when that frame records none.
     *
     * @return the check of the own keywords of the shape, into the first frame of the Join
     */
    private static Check join(Check check, Schema schema, List<Schema> parts, Deque<Task> tasks) {
        final Position start = check.position() == null ? Position.ROOT : check.position();
        final List<Frame> frames = new ArrayList<>(parts.size() + 1);
        for (int index = 0; index <= parts.size(); index++) {
            frames.add(new Frame(true));
        }
        tasks.push(new Join(schema, check, check.frame().size(), List.copyOf(frames)));
        for (int index = parts.size() - 1; index >= 0; index--) {
            tasks.push(new Check(parts.get(index), check.value(), check.path(), frames.get(index + 1), start));
        }
        return new Check(schema, check.value(), check.path(), frames.getFirst(), start);
    }

    /** The dependent shapes whose key is present, in declaration order. */
    private static List<Schema> dependentParts(ObjectSchema schema, Set<String> present) {
        final List<Schema> parts = new ArrayList<>();
        schema.dependentSchemas().forEach((key, dependent) -> {
            if (present.contains(key)) parts.add(dependent);
        });
        return parts;
    }

    /** Tells whether an object has a keyword that depends on which keys are present. */
    private static boolean hasKeyRules(ObjectSchema schema) {
        return !schema.required().isEmpty() || !schema.dependentRequired().isEmpty() || !schema.dependentSchemas().isEmpty();
    }

    /**
     * The required keys of an object: one {@code missing-key} per absent key, in the order of {@code required}. A key is present when the map holds it as a
     * text key, whatever its value: a present {@code null} is the {@code missing-value} of its property, never a missing key.
     */
    private void checkRequired(ObjectSchema schema, Set<String> present, Check check) {
        for (String name : schema.required()) {
            if (!present.contains(name)) report(check, missingKey(check, name, ""));
        }
    }

    /** The keys required by the presence of another: for each dependency in declaration order whose key is present, one {@code missing-key} per absent key. */
    private void checkDependentRequired(ObjectSchema schema, Set<String> present, Check check) {
        schema.dependentRequired().forEach((key, names) -> {
            if (!present.contains(key)) return;
            for (String name : names) {
                if (!present.contains(name)) report(check, missingKey(check, name, key));
            }
        });
    }

    /**
     * The text keys of a map. The lookup of the map itself is not used: an {@link IdentityHashMap} would not find a key equal to a required name but held by
     * another instance.
     */
    private static Set<String> textKeys(Map<?, ?> map) {
        final Set<String> keys = new HashSet<>();
        for (Object key : map.keySet()) {
            if (key instanceof String name) keys.add(name);
        }
        return keys;
    }

    /** A {@code missing-key} at the path of the object: {@code expected} is the name, followed by what requires it when another key does. */
    private Anomaly missingKey(Check check, String name, String requiredBy) {
        final StringBuilder message = new StringBuilder("Missing key ").append(JsonText.quote(name));
        String expected = name;
        if (!requiredBy.isEmpty()) {
            expected = name + " (required by " + requiredBy + ")";
            message.append(", required by ").append(JsonText.quote(requiredBy));
        }
        return Anomaly.builder(check.path(), Category.MISSING_KEY).severity(options.severityOf(Category.MISSING_KEY)).expected(expected)
                .foundValue(check.value()).message(message.append('.').toString()).build();
    }

    private void checkArray(ArraySchema schema, Check check, Deque<Task> tasks, Containers containers) {
        final Object value = check.value();
        final Path path = check.path();
        final String kind = schema.unique() ? "set" : "list";
        if (!(value instanceof List<?> list)) {
            report(check, anomaly(path, Category.WRONG_TYPE, kind, value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            report(check, cyclic(path, "list", first));
            return;
        }
        if (containers.replays(check, schema)) return;
        final int before = check.frame().size();
        checkSize(check, list.size(), schema.minItems(), schema.maxItems());
        if (schema.unique()) checkDuplicates(list, check);
        final List<Task> children = new ArrayList<>(list.size());
        int index = 0;
        for (Object item : list) {
            children.add(check.child(schema.items(), item, path.index(index), index++));
        }
        tasks.push(new Exit(value, schema, check, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkTuple(TupleSchema schema, Check check, Deque<Task> tasks, Containers containers) {
        final Object value = check.value();
        final Path path = check.path();
        final List<Schema> shapes = schema.items();
        if (!(value instanceof List<?> list)) {
            report(check, anomaly(path, Category.WRONG_TYPE, items(shapes.size()), value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            report(check, cyclic(path, "list", first));
            return;
        }
        if (containers.replays(check, schema)) return;
        final int before = check.frame().size();
        if (list.size() != shapes.size()) {
            report(check, sized(path, "size == " + shapes.size(), Anomaly.render(value)));
        }
        final List<Task> children = new ArrayList<>();
        final Iterator<?> items = list.iterator();
        for (int index = 0; index < shapes.size() && items.hasNext(); index++) {
            children.add(check.child(shapes.get(index), items.next(), path.index(index), index));
        }
        tasks.push(new Exit(value, schema, check, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkDictionary(MapSchema schema, Check check, Deque<Task> tasks, Containers containers) {
        final Object value = check.value();
        final Path path = check.path();
        if (!(value instanceof Map<?, ?> map)) {
            report(check, anomaly(path, Category.WRONG_TYPE, "object", value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            report(check, cyclic(path, "object", first));
            return;
        }
        if (containers.replays(check, schema)) return;
        final int before = check.frame().size();
        checkSize(check, map.size(), schema.minEntries(), schema.maxEntries());
        final List<Task> children = new ArrayList<>();
        final Map<String, Boolean> texts = texts(map);
        int index = 0;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            final int at = index++;
            if (admits(check, at, entry.getKey(), texts, children)) {
                children.add(check.child(schema.values(), entry.getValue(), path.key((String) entry.getKey()), at));
            }
        }
        tasks.push(new Exit(value, schema, check, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    /**
     * The size of a container: one anomaly per bound, {@code found} being the rendering of the value itself ({@code list (6 items)},
     * {@code object (2 entries)}).
     */
    private void checkSize(Check check, int size, OptionalInt minimum, OptionalInt maximum) {
        if (minimum.isPresent() && size < minimum.getAsInt()) {
            report(check, sized(check.path(), "size >= " + minimum.getAsInt(), Anomaly.render(check.value())));
        }
        if (maximum.isPresent() && size > maximum.getAsInt()) {
            report(check, sized(check.path(), "size <= " + maximum.getAsInt(), Anomaly.render(check.value())));
        }
    }

    /**
     * The items of a set equal to a previous one, each reported on itself. The items are bucketed by their whole {@link JsonHash}, consistent with the JSON
     * equality and keyed by the secret of this traversal, so an item is only compared with the previous items of its bucket, which hold the items equal to it
     * and the rare ones whose hash it shares by chance. An item equal to a previous one stays out of the bucket: the equality is transitive, so the first one
     * is enough to find the next duplicates. A cyclic item is a duplicate only of itself: it is looked for among the previous cyclic items by its identity, and
     * never compared with an acyclic one, which it never equals.
     */
    private void checkDuplicates(List<?> list, Check check) {
        final Path path = check.path();
        final JsonHash.Items hashes = hash.items();
        final Map<Long, List<Object>> buckets = new HashMap<>();
        final Set<Object> cyclic = Collections.newSetFromMap(new IdentityHashMap<>());
        int index = 0;
        for (Object item : list) {
            final int position = index++;
            if (!isComparable(item)) continue;
            final long code = hashes.hash(item);
            final boolean duplicate = hashes.isCyclic(item) ? !cyclic.add(item) : !addDistinct(buckets.computeIfAbsent(code, key -> new ArrayList<>(1)), item);
            if (duplicate) {
                // An own keyword of the list: emitted at the list, before its items, although its path is the item.
                report(check, Anomaly.builder(path.index(position), Category.DUPLICATE).severity(options.severityOf(Category.DUPLICATE))
                        .expected("unique items").foundValue(item).build());
            }
        }
    }

    /** Adds an acyclic item to its bucket, unless the bucket holds an item equal to it. */
    private static boolean addDistinct(List<Object> bucket, Object item) {
        for (Object previous : bucket) {
            if (JsonValues.equalsJson(previous, item)) return false;
        }
        return bucket.add(item);
    }

    private Anomaly sized(Path path, String expected, String found) {
        return Anomaly.builder(path, Category.INVALID_SIZE).severity(options.severityOf(Category.INVALID_SIZE)).expected(expected).found(found).build();
    }

    /**
     * The texts met among the keys of a map, each mapped to whether its repetition has been reported, or {@code null} when the lookup of the map cannot hold
     * one text twice: the keys of the maps of the usual classes are never collected (see {@link JsonValues#mayRepeatText(Map)}).
     */
    private static Map<String, Boolean> texts(Map<?, ?> map) {
        return JsonValues.mayRepeatText(map) ? new HashMap<>() : null;
    }

    /**
     * Tells whether the entry of a key is checked. A key that is not a text, and a text the map already holds under another key (two distinct {@code String}
     * instances of an {@link IdentityHashMap}), are reported at the path of the map, in the place of their entry, which is not checked: the first has no path,
     * and the second would share the path of the first entry of its text. A text held three times is reported once, at its second entry.
     *
     * @param check the check of the map
     * @param at the place of the entry in the map
     * @param key the key of the entry
     * @param texts the texts already met, or {@code null} when the map cannot hold one text twice
     * @param children the tasks of the map, which receive the anomaly of a refused key
     * @return {@code true} if the value of the entry is to be checked
     */
    private boolean admits(Check check, int at, Object key, Map<String, Boolean> texts, List<Task> children) {
        final Path path = check.path();
        if (!(key instanceof String name)) {
            children.add(check.emit(textKey(path, key), at));
            return false;
        }
        if (texts == null) return true;
        final Boolean reported = texts.putIfAbsent(name, Boolean.FALSE);
        if (reported == null) return true;
        if (!reported) {
            texts.put(name, Boolean.TRUE);
            children.add(check.emit(Anomaly.builder(path, Category.WRONG_TYPE).severity(options.severityOf(Category.WRONG_TYPE)).expected("unique key")
                    .foundValue(name).build(), at));
        }
        return false;
    }

    /**
     * A key of a {@code Map} that is not a text, reported at the path of the container that holds it: a path segment is a key or an index, and has no form for
     * a non-text key (gap E10).
     */
    private Anomaly textKey(Path path, Object key) {
        return Anomaly.builder(path, Category.WRONG_TYPE).severity(options.severityOf(Category.WRONG_TYPE)).expected("text key").foundValue(key).build();
    }

    private Anomaly unknownKey(Path path, String name, List<String> declared) {
        final String found = Anomaly.render(name);
        final StringBuilder message = new StringBuilder("Unknown key ").append(found);
        final StringBuilder withSuggestion = new StringBuilder(message);
        suggestion(name, declared, withSuggestion);
        final String text = withSuggestion.length() > message.length() ? withSuggestion.toString() : message.append('.').toString();
        return Anomaly.builder(path, Category.UNKNOWN_KEY).severity(options.severityOf(Category.UNKNOWN_KEY))
                .expected(declared.isEmpty() ? "no key" : "one of: " + String.join(", ", declared)).found(found).message(text).build();
    }

    /**
     * The keys a closed object admits: the declared properties, then the extra names, in model order. The model refuses an extra name that is already a
     * property, so the second list never repeats the first.
     */
    private static List<String> admittedKeys(ObjectSchema schema) {
        final List<String> keys = new ArrayList<>(schema.properties().keySet());
        keys.addAll(schema.extraNames());
        return keys;
    }

    /** {@code list of N items}, with the singular for a tuple of one shape. */
    private static String items(int size) {
        return "list of " + size + (size == 1 ? " item" : " items");
    }

    /**
     * Tells whether a value of a container can be compared with another: a value outside the model, a map with a key that is not a text and a map that holds
     * one text under two keys are reported as {@code wrong-type} on their own, and never as a duplicate, even of the same instance (data-model.md, "JSON
     * equality").
     */
    private static boolean isComparable(Object value) {
        if (value instanceof Map<?, ?> map) return JsonValues.hasTextKeys(map) && !JsonValues.repeatsText(map);
        return value == null || JsonValues.isScalar(value) || value instanceof List<?>;
    }

    /** The compiled pattern of a shape: the constructor compiles every pattern the document declares. */
    private Pattern patternOf(StringSchema schema) {
        return Objects.requireNonNull(patterns.get(schema), "The pattern of a text shape of the document.");
    }

    /** Appends {@code ; did you mean "x"?} to a message when a candidate is close enough. */
    private static void suggestion(String value, Collection<String> candidates, StringBuilder message) {
        Suggestions.closest(value, candidates).ifPresent(suggestion -> message.append("; did you mean ").append(JsonText.quote(suggestion)).append('?'));
    }

    private static void pushReverse(Deque<Task> tasks, List<Task> children) {
        for (int index = children.size() - 1; index >= 0; index--) {
            tasks.push(children.get(index));
        }
    }

    private Anomaly cyclic(Path path, String kind, Path first) {
        return Anomaly.builder(path, Category.CYCLIC_VALUE).severity(options.severityOf(Category.CYCLIC_VALUE)).expected("acyclic value")
                .foundCycle(kind, first).build();
    }

    private Anomaly anomaly(Path path, Category category, String expected, Object found) {
        return Anomaly.builder(path, category).severity(options.severityOf(category)).expected(expected).foundValue(found).build();
    }

    /**
     * The readable expectation of a shape, used by {@code missing-value} and {@code wrong-type}. A reference names the shape at the end of its chain, followed
     * in a loop: the chain has no length limit, and the document refuses a cycle of references without a container.
     */
    private String typeName(Schema shape) {
        Schema schema = shape;
        while (schema instanceof RefSchema ref) schema = document.resolve(ref);
        if (schema instanceof StringSchema) return "text";
        if (schema instanceof IntegerSchema) return "integer";
        if (schema instanceof NumberSchema) return "decimal";
        if (schema instanceof BooleanSchema) return "boolean";
        if (schema instanceof NullSchema) return "null";
        if (schema instanceof ObjectSchema) return "object";
        if (schema instanceof ArraySchema array) return array.unique() ? "set" : "list";
        if (schema instanceof TupleSchema tuple) return items(tuple.items().size());
        if (schema instanceof MapSchema) return "object";
        if (schema instanceof EnumSchema enumeration) return oneOf(enumeration.values());
        return "any value";
    }

    /** The readable list of an enumeration: {@code one of: "easy", "normal", "hard"}. */
    private static String oneOf(List<Object> values) {
        final StringBuilder expected = new StringBuilder("one of: ");
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) expected.append(", ");
            expected.append(Anomaly.render(values.get(index)));
        }
        return expected.toString();
    }

    /**
     * The bounds of a numeric shape, exact beyond 64 bits. One shape gives one {@code out-of-range} anomaly at most, whose expectation lists the bounds it
     * declares.
     */
    private record Bounds(Number minimum, Number maximum, Number exclusiveMinimum, Number exclusiveMaximum, Number multipleOf) {

        boolean respected(BigDecimal value) {
            if (minimum != null && value.compareTo(JsonValues.toBigDecimal(minimum)) < 0) return false;
            if (maximum != null && value.compareTo(JsonValues.toBigDecimal(maximum)) > 0) return false;
            if (exclusiveMinimum != null && value.compareTo(JsonValues.toBigDecimal(exclusiveMinimum)) <= 0) {
                return false;
            }
            return exclusiveMaximum == null || value.compareTo(JsonValues.toBigDecimal(exclusiveMaximum)) < 0;
        }

        String expected() {
            final List<String> clauses = new ArrayList<>();
            if (exclusiveMinimum != null) clauses.add("> " + Anomaly.render(exclusiveMinimum));
            if (minimum != null) clauses.add(">= " + Anomaly.render(minimum));
            if (maximum != null) clauses.add("<= " + Anomaly.render(maximum));
            if (exclusiveMaximum != null) clauses.add("< " + Anomaly.render(exclusiveMaximum));
            return String.join(" and ", clauses);
        }
    }

    private static Bounds bounds(IntegerSchema schema) {
        return new Bounds(schema.minimum().orElse(null), schema.maximum().orElse(null), schema.exclusiveMinimum().orElse(null),
                schema.exclusiveMaximum().orElse(null), schema.multipleOf().orElse(null));
    }

    private static Bounds bounds(NumberSchema schema) {
        return new Bounds(schema.minimum().orElse(null), schema.maximum().orElse(null), schema.exclusiveMinimum().orElse(null),
                schema.exclusiveMaximum().orElse(null), schema.multipleOf().orElse(null));
    }

    /**
     * Compiles the pattern of every text shape of the document. A shape shared by several paths is visited once, by its identity ({@link ModelGraph}): a tuple
     * of a shape and itself nested forty times holds 41 shapes, and 2^41 paths through them.
     */
    private static Map<StringSchema, Pattern> compilePatterns(SchemaDocument document) {
        final Map<StringSchema, Pattern> compiled = new IdentityHashMap<>();
        for (ModelGraph.Node node : ModelGraph.of(document).shapes()) {
            if (node.schema() instanceof StringSchema text) {
                text.pattern().ifPresent(pattern -> compiled.put(text, Patterns.compile(pattern, "pattern")));
            }
        }
        return compiled;
    }

    /** One unit of work of the traversal: a check of a value, an anomaly to emit in its turn, an exit, or the join of the parts of a shape. */
    private sealed interface Task permits Check, Emit, Exit, Join {
    }

    /**
     * A value to check against a shape.
     *
     * @param schema the shape
     * @param value the value, {@code null} included
     * @param path the path of the value
     * @param frame the frame that receives the anomalies of the check
     * @param position the place of the value under the {@code Join} the frame belongs to, {@code null} when the frame records no position
     */
    private record Check(Schema schema, Object value, Path path, Frame frame, Position position) implements Task {

        /** The check of the same value against another shape, into the same frame: a reference and its target. */
        Check with(Schema other) {
            return new Check(other, value, path, frame, position);
        }

        /** The check of a child of the value, into the same frame, at the place {@code index} of the iteration of the value. */
        Check child(Schema shape, Object child, Path at, int index) {
            return new Check(shape, child, at, frame, position == null ? null : position.child(index));
        }

        /** An anomaly emitted in the place {@code index} of the iteration of the value, into the frame of this check. */
        Emit emit(Anomaly anomaly, int index) {
            return new Emit(anomaly, frame, position == null ? null : position.child(index));
        }
    }

    /**
     * An anomaly emitted in the order of the data, not at the time it is computed.
     *
     * @param anomaly the anomaly
     * @param frame the frame that receives it
     * @param position its place under the {@code Join} of the frame, {@code null} when the frame records no position
     */
    private record Emit(Anomaly anomaly, Frame frame, Position position) implements Task {
    }

    /**
     * The end of the traversal of a container, which leaves the set of the containers of the current path.
     *
     * @param container the container
     * @param schema the shape the container was checked against, {@code null} when its {@code Join} decides whether it is clean
     * @param check the check of the container
     * @param anomalies the number of anomalies of the frame when the container was entered
     */
    private record Exit(Object container, Schema schema, Check check, int anomalies) implements Task {

        /** The frame of the check of the container. */
        Frame frame() {
            return check.frame();
        }
    }

    /**
     * The end of the evaluation of the parts of a shape on one value: their frames are complete, and are merged into the frame of the check.
     *
     * @param schema the shape whose parts are joined
     * @param check the check of the value, whose frame receives the merge
     * @param anomalies the number of anomalies of that frame when the parts started
     * @param parts the frames of the own keywords of the shape, then of each part, in keyword order
     */
    private record Join(Schema schema, Check check, int anomalies, List<Frame> parts) implements Task {

        /** The value whose parts are joined. */
        Object value() {
            return check.value();
        }

        /** The frame of the check of the value, which receives the merge. */
        Frame target() {
            return check.frame();
        }
    }

    /**
     * The containers of one validation: those of the current path, which detect a cycle, and those already validated against a shape without a single anomaly.
     *
     * <p>
     * A container shared by several paths (the same instance under two keys, or a YAML alias) would otherwise be traversed once per path, and a value that
     * nests {@code x = [x', x']} forty times has 2^40 paths. A container validated <em>without anomalies</em> against a shape is skipped when it is met again
     * against the same shape: its result does not depend on the path. Only a clean result is remembered, since an anomaly is reported at the path of each
     * occurrence. A clean validation has checked every value the container reaches, since a value that is not checked is an anomaly ({@code unknown-key},
     * {@code invalid-size}, {@code wrong-type}); so the container reaches none of the containers of any path that leads to it, which would make it cyclic and
     * give a {@code cyclic-value} anomaly. A container met again with anomalies is traversed again, and the report holds one anomaly per path.
     */
    private static final class Containers {

        private final Map<Object, Path> path = new IdentityHashMap<>();
        private final Map<Object, Set<Schema>> clean = new IdentityHashMap<>();
        private final Map<Finished, Result> finished = new HashMap<>();

        /** The path of a container on the current path, or {@code null}. */
        Path first(Object container) {
            return path.get(container);
        }

        /** Tells whether a container has been validated against the shape without anomalies, on another path. */
        boolean isClean(Object container, Schema schema) {
            final Set<Schema> shapes = clean.get(container);
            return shapes != null && shapes.contains(schema);
        }

        void enter(Object container, Path at) {
            path.put(container, at);
        }

        /** Leaves the path, and remembers the result of the check of the container unless a {@code Join} decides it. */
        void leave(Exit exit) {
            path.remove(exit.container());
            if (exit.schema() != null) finish(exit.container(), exit.schema(), exit.check(), exit.anomalies());
        }

        /**
         * Remembers the finished check of a container: clean for its shape when it added no anomaly to its frame; otherwise, in a frame under a {@code Join},
         * its anomalies and their positions relative to the container, for that container, shape and path.
         *
         * @param container the container
         * @param schema the shape it was checked against
         * @param check the check, whose frame received its anomalies after the first {@code from}
         * @param from the number of anomalies of the frame when the check started
         */
        void finish(Object container, Schema schema, Check check, int from) {
            final Frame frame = check.frame();
            if (frame.size() == from) {
                clean.computeIfAbsent(container, key -> Collections.newSetFromMap(new IdentityHashMap<>())).add(schema);
            } else if (frame.records()) {
                finished.put(new Finished(container, schema, check.path()), new Result(frame, from, check.position()));
            }
        }

        /**
         * Replays a finished check of the same container, shape and path under a {@code Join}, and tells whether it did. The result of a check depends only on
         * them (the path decides the containers above it), so the replay is exact: without it, two parts that check one child against one shape at each level
         * of a recursive model would check the child 2^depth times when one leaf fails, since only a clean result is remembered by container and shape.
         *
         * @param check the check
         * @param schema the shape of the check
         * @return {@code true} if the anomalies of a finished check were replayed into the frame of the check
         */
        boolean replays(Check check, Schema schema) {
            if (check.position() == null) return false;
            final Result result = finished.get(new Finished(check.value(), schema, check.path()));
            if (result == null) return false;
            result.replay(check.frame(), check.position());
            return true;
        }

        /**
         * A finished check: the container and the shape by identity, and the path.
         */
        private static final class Finished {

            private final Object container;
            private final Schema schema;
            private final Path path;

            Finished(Object container, Schema schema, Path path) {
                this.container = container;
                this.schema = schema;
                this.path = path;
            }

            @Override
            public boolean equals(Object other) {
                return other instanceof Finished that && container == that.container && schema == that.schema && path.equals(that.path);
            }

            @Override
            public int hashCode() {
                return 31 * (31 * System.identityHashCode(container) + System.identityHashCode(schema)) + path.hashCode();
            }
        }

        /**
         * The anomalies of a finished check and their positions, relative to the place of its container.
         */
        private static final class Result {

            private final List<Anomaly> anomalies;
            private final List<Position> positions;

            Result(Frame frame, int from, Position base) {
                this.anomalies = List.copyOf(frame.anomalies().subList(from, frame.size()));
                final List<Position> relative = new ArrayList<>(anomalies.size());
                for (Position position : frame.positions().subList(from, frame.size())) {
                    relative.add(position.relativeTo(base));
                }
                this.positions = relative;
            }

            void replay(Frame frame, Position base) {
                for (int index = 0; index < anomalies.size(); index++) {
                    frame.add(anomalies.get(index), positions.get(index).under(base));
                }
            }
        }
    }
}
