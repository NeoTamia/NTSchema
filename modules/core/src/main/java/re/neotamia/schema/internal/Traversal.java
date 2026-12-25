package re.neotamia.schema.internal;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Pattern;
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
 * and ten thousand anomalies all produce a report instead of a {@code StackOverflowError} or an exception. The order is the one of the report-format contract
 * "Order and no cascade": depth-first, in the order of the data; for one value, {@code missing-value} or {@code wrong-type} and nothing else, otherwise the
 * constraints in a fixed order (format, pattern, length, bounds, multiple, enumeration, size, duplicates), then the unknown keys and the children <em>in the
 * order of the data</em>.
 *
 * <p>
 * Anomalies are pushed onto the same stack as the checks, so that the unknown keys and the children of an object interleave exactly as the data orders them. A
 * container pushes an exit marker under its children, which keeps the set of the containers of the current path: a container met again gives one
 * {@code cyclic-value} anomaly and is not traversed. The exit also remembers a container whose traversal added no anomaly, which is not traversed again when
 * another path leads to it against the same shape (see {@link Containers}).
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
        final List<Anomaly> anomalies = new ArrayList<>();
        final Deque<Task> tasks = new ArrayDeque<>();
        final Containers containers = new Containers();
        tasks.push(new Check(schema, data, Path.root()));
        while (!tasks.isEmpty()) {
            final Task task = tasks.pop();
            switch (task) {
                case Exit exit -> containers.leave(exit, anomalies.size());
                case Emit emit -> anomalies.add(emit.anomaly());
                case null, default -> check((Check) task, tasks, containers, anomalies);
            }
        }
        return ValidationReport.of(anomalies);
    }

    private void check(Check check, Deque<Task> tasks, Containers containers, List<Anomaly> anomalies) {
        final Schema schema = check.schema();
        final Object value = check.value();
        final Path path = check.path();
        if (schema instanceof AnySchema) {
            if (value != null) checkGeneric(value, path, tasks, containers, anomalies);
            return;
        }
        if (value == null) {
            if (schema.nullable()) return;
            anomalies.add(anomaly(path, Category.MISSING_VALUE, typeName(schema), null));
            return;
        }
        if (schema instanceof NullSchema) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "null", value));
            return;
        }
        if (schema instanceof StringSchema text) {
            checkText(text, value, path, anomalies);
            return;
        }
        if (schema instanceof IntegerSchema integer) {
            checkInteger(integer, value, path, anomalies);
            return;
        }
        if (schema instanceof NumberSchema number) {
            checkNumber(number, value, path, anomalies);
            return;
        }
        if (schema instanceof BooleanSchema) {
            if (!(value instanceof Boolean)) anomalies.add(anomaly(path, Category.WRONG_TYPE, "boolean", value));
            return;
        }
        if (schema instanceof EnumSchema enumeration) {
            checkEnumeration(enumeration, value, path, anomalies);
            return;
        }
        if (schema instanceof ObjectSchema object) {
            checkObject(object, value, path, tasks, containers, anomalies);
            return;
        }
        if (schema instanceof ArraySchema array) {
            checkArray(array, value, path, tasks, containers, anomalies);
            return;
        }
        if (schema instanceof TupleSchema tuple) {
            checkTuple(tuple, value, path, tasks, containers, anomalies);
            return;
        }
        if (schema instanceof MapSchema dictionary) {
            checkDictionary(dictionary, value, path, tasks, containers, anomalies);
            return;
        }
        // A reference is the last shape of the sealed hierarchy: every other one has returned above.
        tasks.push(new Check(document.resolve((RefSchema) schema), value, path));
    }

    /**
     * A value of a free shape, of an undeclared key of an open object or of an extra name: any generic value (data-model.md), so a scalar passes, a container
     * is traversed like the others, with the same set of the containers of the path, and anything else is {@code wrong-type}.
     */
    private void checkGeneric(Object value, Path path, Deque<Task> tasks, Containers containers, List<Anomaly> anomalies) {
        if (JsonValues.isScalar(value) || containers.isClean(value, ANY)) return;
        final int before = anomalies.size();
        final List<Task> children = new ArrayList<>();
        if (value instanceof Map<?, ?> map) {
            final Path first = containers.first(value);
            if (first != null) {
                anomalies.add(cyclic(path, "object", first));
                return;
            }
            final Map<String, Boolean> texts = texts(map);
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (admits(path, entry.getKey(), texts, children)) {
                    children.add(new Check(ANY, entry.getValue(), path.key((String) entry.getKey())));
                }
            }
        } else if (value instanceof List<?> list) {
            final Path first = containers.first(value);
            if (first != null) {
                anomalies.add(cyclic(path, "list", first));
                return;
            }
            int index = 0;
            for (Object item : list) {
                children.add(new Check(ANY, item, path.index(index++)));
            }
        } else {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "generic value", value));
            return;
        }
        tasks.push(new Exit(value, ANY, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkText(StringSchema schema, Object value, Path path, List<Anomaly> anomalies) {
        if (!(value instanceof String text)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "text", value));
            return;
        }
        final Optional<StringFormat> format = schema.format();
        if (format.isPresent() && !Formats.matches(format.get(), text)) {
            anomalies.add(anomaly(path, Category.INVALID_FORMAT, Formats.expected(format.get()), value));
        }
        final Optional<String> declared = schema.pattern();
        if (declared.isPresent()) checkPattern(schema, declared.get(), text, path, anomalies);
        final int length = text.codePointCount(0, text.length());
        if (schema.minLength().isPresent() && length < schema.minLength().getAsInt()) {
            anomalies.add(anomaly(path, Category.INVALID_LENGTH, "length >= " + schema.minLength().getAsInt(), value));
        }
        if (schema.maxLength().isPresent() && length > schema.maxLength().getAsInt()) {
            anomalies.add(anomaly(path, Category.INVALID_LENGTH, "length <= " + schema.maxLength().getAsInt(), value));
        }
    }

    /**
     * The pattern of a text shape. The pattern belongs to the author of the model, and {@code java.util.regex} recurses once per repetition of a group: a long
     * enough text overflows the stack whatever the pattern is checked with. The validation never throws (FR-020), so that text gets a {@code pattern-mismatch}
     * anomaly whose message says the match could not be decided.
     */
    private void checkPattern(StringSchema schema, String declared, String text, Path path, List<Anomaly> anomalies) {
        final String expected = "match for " + declared;
        try {
            if (patternOf(schema).matcher(text).find()) return;
        } catch (StackOverflowError e) {
            final String found = Anomaly.render(text);
            anomalies.add(Anomaly.builder(path, Category.PATTERN_MISMATCH).severity(options.severityOf(Category.PATTERN_MISMATCH)).expected(expected)
                    .found(found).message("Expected " + expected + ", found " + found + ": the text is too long to decide the match.").build());
            return;
        }
        anomalies.add(anomaly(path, Category.PATTERN_MISMATCH, expected, text));
    }

    private void checkInteger(IntegerSchema schema, Object value, Path path, List<Anomaly> anomalies) {
        final Bounds bounds = bounds(schema);
        if (JsonValues.isIntegerNumber(value)) {
            checkBounds(bounds, value, path, anomalies);
            return;
        }
        if (!JsonValues.isDecimalNumber(value)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "integer", value));
            return;
        }
        if (!isWhole(JsonValues.toBigDecimal((Number) value))) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "integer", value));
            return;
        }
        anomalies.add(anomaly(path, Category.DECIMAL_FOR_INTEGER, "integer", value));
        checkBounds(bounds, value, path, anomalies);
    }

    private void checkNumber(NumberSchema schema, Object value, Path path, List<Anomaly> anomalies) {
        if (!JsonValues.isIntegerNumber(value) && !JsonValues.isDecimalNumber(value)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "decimal", value));
            return;
        }
        checkBounds(bounds(schema), value, path, anomalies);
    }

    /** The bounds and the multiple of a numeric shape, in the order of the report-format contract. */
    private void checkBounds(Bounds bounds, Object value, Path path, List<Anomaly> anomalies) {
        final BigDecimal decimal = JsonValues.toBigDecimal((Number) value);
        if (!bounds.respected(decimal)) {
            anomalies.add(anomaly(path, Category.OUT_OF_RANGE, bounds.expected(), value));
        }
        if (bounds.multipleOf() != null) {
            final BigDecimal multiple = JsonValues.toBigDecimal(bounds.multipleOf());
            if (!isMultiple(decimal, multiple)) {
                anomalies.add(anomaly(path, Category.NOT_MULTIPLE_OF, "multiple of " + Anomaly.render(bounds.multipleOf()), value));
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

    private void checkEnumeration(EnumSchema schema, Object value, Path path, List<Anomaly> anomalies) {
        if (!JsonValues.isScalar(value)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, oneOf(schema.values()), value));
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
                anomalies.add(Anomaly.builder(path, Category.NOT_IN_ENUM).severity(options.severityOf(Category.NOT_IN_ENUM)).expected(expected).found(found)
                        .message(withSuggestion.toString()).build());
                return;
            }
        }
        anomalies.add(Anomaly.builder(path, Category.NOT_IN_ENUM).severity(options.severityOf(Category.NOT_IN_ENUM)).expected(expected).found(found)
                .message(message.append('.').toString()).build());
    }

    private void checkObject(ObjectSchema schema, Object value, Path path, Deque<Task> tasks, Containers containers, List<Anomaly> anomalies) {
        if (!(value instanceof Map<?, ?> map)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "object", value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            anomalies.add(cyclic(path, "object", first));
            return;
        }
        final int before = anomalies.size();
        final List<Task> children = new ArrayList<>();
        final List<String> declared = admittedKeys(schema);
        final Map<String, Boolean> texts = texts(map);
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!admits(path, entry.getKey(), texts, children)) continue;
            final String name = (String) entry.getKey();
            final Schema property = schema.properties().get(name);
            if (property != null) {
                children.add(new Check(property, entry.getValue(), path.key(name)));
                continue;
            }
            if (schema.additional() instanceof ObjectSchema.Additional.Typed typed) {
                children.add(new Check(typed.schema(), entry.getValue(), path.key(name)));
            } else if (schema.additional() instanceof ObjectSchema.Additional.Closed && !schema.extraNames().contains(name)) {
                children.add(new Emit(unknownKey(path.key(name), name, declared)));
            } else {
                children.add(new Check(ANY, entry.getValue(), path.key(name)));
            }
        }
        tasks.push(new Exit(value, schema, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkArray(ArraySchema schema, Object value, Path path, Deque<Task> tasks, Containers containers, List<Anomaly> anomalies) {
        final String kind = schema.unique() ? "set" : "list";
        if (!(value instanceof List<?> list)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, kind, value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            anomalies.add(cyclic(path, "list", first));
            return;
        }
        final int before = anomalies.size();
        checkSize(path, value, list.size(), schema.minItems(), schema.maxItems(), anomalies);
        if (schema.unique()) checkDuplicates(list, path, anomalies);
        final List<Task> children = new ArrayList<>(list.size());
        int index = 0;
        for (Object item : list) {
            children.add(new Check(schema.items(), item, path.index(index++)));
        }
        tasks.push(new Exit(value, schema, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkTuple(TupleSchema schema, Object value, Path path, Deque<Task> tasks, Containers containers, List<Anomaly> anomalies) {
        final List<Schema> shapes = schema.items();
        if (!(value instanceof List<?> list)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, items(shapes.size()), value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            anomalies.add(cyclic(path, "list", first));
            return;
        }
        final int before = anomalies.size();
        if (list.size() != shapes.size()) {
            anomalies.add(sized(path, "size == " + shapes.size(), Anomaly.render(value)));
        }
        final List<Task> children = new ArrayList<>();
        final Iterator<?> items = list.iterator();
        for (int index = 0; index < shapes.size() && items.hasNext(); index++) {
            children.add(new Check(shapes.get(index), items.next(), path.index(index)));
        }
        tasks.push(new Exit(value, schema, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    private void checkDictionary(MapSchema schema, Object value, Path path, Deque<Task> tasks, Containers containers, List<Anomaly> anomalies) {
        if (!(value instanceof Map<?, ?> map)) {
            anomalies.add(anomaly(path, Category.WRONG_TYPE, "object", value));
            return;
        }
        if (containers.isClean(value, schema)) return;
        final Path first = containers.first(value);
        if (first != null) {
            anomalies.add(cyclic(path, "object", first));
            return;
        }
        final int before = anomalies.size();
        checkSize(path, value, map.size(), schema.minEntries(), schema.maxEntries(), anomalies);
        final List<Task> children = new ArrayList<>();
        final Map<String, Boolean> texts = texts(map);
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (admits(path, entry.getKey(), texts, children)) {
                children.add(new Check(schema.values(), entry.getValue(), path.key((String) entry.getKey())));
            }
        }
        tasks.push(new Exit(value, schema, before));
        pushReverse(tasks, children);
        containers.enter(value, path);
    }

    /**
     * The size of a container: one anomaly per bound, {@code found} being the rendering of the value itself ({@code list (6 items)},
     * {@code object (2 entries)}).
     */
    private void checkSize(Path path, Object value, int size, OptionalInt minimum, OptionalInt maximum, List<Anomaly> anomalies) {
        if (minimum.isPresent() && size < minimum.getAsInt()) {
            anomalies.add(sized(path, "size >= " + minimum.getAsInt(), Anomaly.render(value)));
        }
        if (maximum.isPresent() && size > maximum.getAsInt()) {
            anomalies.add(sized(path, "size <= " + maximum.getAsInt(), Anomaly.render(value)));
        }
    }

    /**
     * The items of a set equal to a previous one, each reported on itself. The items are bucketed by their whole {@link JsonHash}, consistent with the JSON
     * equality and keyed by the secret of this traversal, so an item is only compared with the previous items of its bucket, which hold the items equal to it
     * and the rare ones whose hash it shares by chance. An item equal to a previous one stays out of the bucket: the equality is transitive, so the first one
     * is enough to find the next duplicates. A cyclic item is a duplicate only of itself: it is looked for among the previous cyclic items by its identity, and
     * never compared with an acyclic one, which it never equals.
     */
    private void checkDuplicates(List<?> list, Path path, List<Anomaly> anomalies) {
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
                anomalies.add(Anomaly.builder(path.index(position), Category.DUPLICATE).severity(options.severityOf(Category.DUPLICATE))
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
     * @param path the path of the map
     * @param key the key of the entry
     * @param texts the texts already met, or {@code null} when the map cannot hold one text twice
     * @param children the tasks of the map, which receive the anomaly of a refused key
     * @return {@code true} if the value of the entry is to be checked
     */
    private boolean admits(Path path, Object key, Map<String, Boolean> texts, List<Task> children) {
        if (!(key instanceof String name)) {
            children.add(new Emit(textKey(path, key)));
            return false;
        }
        if (texts == null) return true;
        final Boolean reported = texts.putIfAbsent(name, Boolean.FALSE);
        if (reported == null) return true;
        if (!reported) {
            texts.put(name, Boolean.TRUE);
            children.add(new Emit(Anomaly.builder(path, Category.WRONG_TYPE).severity(options.severityOf(Category.WRONG_TYPE)).expected("unique key")
                    .foundValue(name).build()));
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
     * Compiles the pattern of every text shape of the document. A shape shared by several paths is visited once, by its identity: a tuple of a shape and itself
     * nested forty times holds 41 shapes, and 2^41 paths through them.
     */
    private static Map<StringSchema, Pattern> compilePatterns(SchemaDocument document) {
        final Map<StringSchema, Pattern> compiled = new IdentityHashMap<>();
        final Set<Schema> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        final Deque<Schema> pending = new ArrayDeque<>();
        pending.push(document.root());
        for (Schema definition : document.definitions().values()) {
            pending.push(definition);
        }
        while (!pending.isEmpty()) {
            final Schema schema = pending.pop();
            if (!visited.add(schema)) continue;
            switch (schema) {
                case StringSchema text -> text.pattern().ifPresent(pattern -> compiled.put(text, Patterns.compile(pattern, "pattern")));
                case ObjectSchema object -> {
                    pending.addAll(object.properties().values());
                    if (object.additional() instanceof ObjectSchema.Additional.Typed typed) {
                        pending.push(typed.schema());
                    }
                }
                case ArraySchema array -> pending.push(array.items());
                case TupleSchema tuple -> pending.addAll(tuple.items());
                case MapSchema dictionary -> pending.push(dictionary.values());
                case null, default -> {
                }
            }
        }
        return compiled;
    }

    /** One unit of work of the traversal: a check of a value, an anomaly to emit in its turn, or an exit. */
    private sealed interface Task permits Check, Emit, Exit {
    }

    /**
     * A value to check against a shape.
     *
     * @param schema the shape
     * @param value the value, {@code null} included
     * @param path the path of the value
     */
    private record Check(Schema schema, Object value, Path path) implements Task {
    }

    /**
     * An anomaly emitted in the order of the data, not at the time it is computed.
     *
     * @param anomaly the anomaly
     */
    private record Emit(Anomaly anomaly) implements Task {
    }

    /**
     * The end of the traversal of a container, which leaves the set of the containers of the current path.
     *
     * @param container the container
     * @param schema the shape the container was checked against
     * @param anomalies the number of anomalies of the report when the container was entered
     */
    private record Exit(Object container, Schema schema, int anomalies) implements Task {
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

        /** Leaves the path, and remembers the container if its traversal added no anomaly. */
        void leave(Exit exit, int anomalies) {
            path.remove(exit.container());
            if (anomalies == exit.anomalies()) {
                clean.computeIfAbsent(exit.container(), container -> Collections.newSetFromMap(new IdentityHashMap<>())).add(exit.schema());
            }
        }
    }
}
