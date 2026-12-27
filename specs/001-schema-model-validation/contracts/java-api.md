# Contract: core Java API (`ntschema-core`)

This is the public API that NTConfig and third parties consume. The signatures below are normative (names,
types, nullability). The bodies and the private members are not. Everything not listed here (in particular
`re.neotamia.schema.internal`) is not an API.

General conventions:

- No public parameter nor return is `null`, unless explicitly mentioned (`@Nullable` in the Javadoc). A
  forbidden `null` argument throws `NullPointerException` (programming error).
- The returned collections are unmodifiable. The collections passed as arguments are copied: at the call, or at
  `build()` for a JSON value given to a schema builder (a default value, an example, an extension, a constant), so a
  change made to it before `build()` is kept. The value given to `Validator.validate` is the exception: it is
  read in place and must not be modified during the call.
- The built objects are immutable and thread-safe; the builders are not.
- A model inconsistency throws `InvalidSchemaException` (at the `build()` of a shape or of the document). A
  non-conforming value **never** throws an exception.
- A setter called twice keeps its last value, and that holds for an invalid value too: an error a setter
  finds itself (`number().minimum(Double.NaN)`) is reported at `build()`, and a later valid call of the same
  setter withdraws it (`minimum(Double.NaN).minimum(1.0)` builds). A name is different: declaring a property
  or a definition again is the duplicate the model refuses, never a correction, even when the first
  declaration was itself refused.

## Package `re.neotamia.schema`: model

```java
public sealed interface Schema
        permits StringSchema, IntegerSchema, NumberSchema, BooleanSchema, NullSchema, EnumSchema,
                ObjectSchema, ArraySchema, TupleSchema, MapSchema, AnySchema, RefSchema {
    Metadata metadata();
    boolean nullable();
}

/** Entry point: builder factories. */
public final class Schemas {
    public static StringSchema.Builder string();
    public static IntegerSchema.Builder integer();
    public static NumberSchema.Builder number();
    public static BooleanSchema.Builder bool();
    public static NullSchema.Builder nul();
    public static EnumSchema.Builder enumOf(Object... values);        // JSON scalars
    public static EnumSchema.Builder enumOf(Collection<?> values);
    public static ObjectSchema.Builder object();                      // closed by default
    public static ArraySchema.Builder list(Schema items);
    public static ArraySchema.Builder list(SchemaBuilder<?, ?> items);
    public static ArraySchema.Builder set(Schema items);              // list + unique
    public static ArraySchema.Builder set(SchemaBuilder<?, ?> items);
    public static TupleSchema.Builder tuple(Schema... items);
    public static MapSchema.Builder map(Schema values);
    public static MapSchema.Builder map(SchemaBuilder<?, ?> values);
    public static AnySchema.Builder any();
    public static RefSchema.Builder ref(String definitionName);
}

/** Common base of the builders (self-typed). */
public abstract sealed class SchemaBuilder<B extends SchemaBuilder<B, S>, S extends Schema>
        permits StringSchema.Builder, /* … one per shape … */ RefSchema.Builder {
    public final B title(String title);
    public final B description(String description);
    public final B markdownDescription(String markdown);
    public final B defaultValue(@Nullable Object value);              // generic JSON value
    public final B examples(Object... values);
    public final B deprecated();                                      // default message
    public final B deprecated(String message);
    public final B nullable(boolean nullable);
    public final B extension(String keyword, @Nullable Object value); // not a standard keyword of either dialect
    public abstract S build();                                        // InvalidSchemaException
}

public final class Metadata {
    public Optional<String> title();
    public Optional<String> description();
    public Optional<String> markdownDescription();
    public boolean hasDefault();
    public @Nullable Object defaultValue();                           // meaningful only if hasDefault()
    public List<Object> examples();
    public boolean deprecated();
    public Optional<String> deprecationMessage();
    public SequencedMap<String, Object> extensions();
}
```

### Shapes

Each shape exposes its fields (see [data-model.md](../data-model.md)), `toBuilder()`, `equals`, `hashCode`
(structural equality) and `toString()`.

The structural equality of the shapes, of `Metadata` and of `SchemaDocument` follows the written JSON: two
models built from the same fields are `equals`, with the same `hashCode`, exactly when the writer gives them
the same text.

- Numbers compare by value, whatever their Java type or scale: `number().minimum(1.0)` equals
  `minimum(BigDecimal.ONE)` (`BigDecimal.equals` would compare the scale), `defaultValue(1)` equals
  `defaultValue(1L)`, `enumOf(1)` equals `enumOf(1L)`; all of them are written `1`. The hash code hashes the
  value without trailing zeros, so it agrees.
- Every ordered collection compares in its order, because the writer keeps it: the properties and the extra
  names of an object, the definitions of a document, the extensions, the examples, the values of an
  enumeration, and the objects inside a default, an example or an extension. The same properties declared in
  another order are another model. The JSON equality of [data-model.md](../data-model.md) (enumeration
  duplicates, check of the defaults) still ignores the order of the keys of an object.
- The accessors keep what was given: `defaultValue()` of `defaultValue(1)` stays an `Integer`. Two equal
  models may therefore hand back values of another Java type or scale.
- The equality compares the fields of the model, not the text alone: a `description` equal to the
  `markdownDescription` that would fill it writes the same `description` keyword as no `description`, and
  the two models stay different.

Builders (methods in addition to `SchemaBuilder`):

```java
public final class StringSchema implements Schema {
    public OptionalInt minLength();  public OptionalInt maxLength();
    public Optional<String> pattern();  public Optional<StringFormat> format();
    public Builder toBuilder();
    public static final class Builder extends SchemaBuilder<Builder, StringSchema> {
        public Builder minLength(int n);  public Builder maxLength(int n);
        public Builder pattern(String regex);  public Builder format(StringFormat format);
    }
}

public final class IntegerSchema implements Schema {
    public Optional<BigInteger> minimum();  public Optional<BigInteger> maximum();
    public Optional<BigInteger> exclusiveMinimum();  public Optional<BigInteger> exclusiveMaximum();
    public Optional<BigInteger> multipleOf();
    public static final class Builder extends SchemaBuilder<Builder, IntegerSchema> {
        public Builder minimum(long v);  public Builder minimum(BigInteger v);
        public Builder maximum(long v);  public Builder maximum(BigInteger v);
        public Builder exclusiveMinimum(long v);  public Builder exclusiveMinimum(BigInteger v);
        public Builder exclusiveMaximum(long v);  public Builder exclusiveMaximum(BigInteger v);
        public Builder range(long min, long max);                     // inclusive
        public Builder multipleOf(long v);  public Builder multipleOf(BigInteger v);
    }
}

public final class NumberSchema implements Schema {   // same accessors in BigDecimal
    public static final class Builder extends SchemaBuilder<Builder, NumberSchema> {
        public Builder minimum(double v);  public Builder minimum(BigDecimal v);
        // maximum, exclusiveMinimum, exclusiveMaximum, range, multipleOf: same
    }
}

public final class EnumSchema implements Schema { public List<Object> values(); }

public final class ObjectSchema implements Schema {
    public SequencedMap<String, Schema> properties();
    public Additional additional();
    public SequencedSet<String> extraNames();
    public static final class Builder extends SchemaBuilder<Builder, ObjectSchema> {
        public Builder property(String name, Schema schema);
        public Builder property(String name, SchemaBuilder<?, ?> schema);
        public Builder closed();                                      // default
        public Builder open();
        public Builder additional(Schema schema);                     // typed object
        public Builder allowExtra(String... names);                   // closed object only
    }
    public sealed interface Additional {
        record Closed() implements Additional {}
        record Open() implements Additional {}
        record Typed(Schema schema) implements Additional {}
    }
}

public final class ArraySchema implements Schema {
    public Schema items();  public boolean unique();
    public OptionalInt minItems();  public OptionalInt maxItems();
    public static final class Builder extends SchemaBuilder<Builder, ArraySchema> {
        public Builder unique(boolean unique);
        public Builder minItems(int n);  public Builder maxItems(int n);
    }
}

public final class TupleSchema implements Schema { public List<Schema> items(); }

public final class MapSchema implements Schema {
    public Schema values();  public OptionalInt minEntries();  public OptionalInt maxEntries();
    public static final class Builder extends SchemaBuilder<Builder, MapSchema> {
        public Builder minEntries(int n);  public Builder maxEntries(int n);
    }
}

public final class BooleanSchema implements Schema {}
public final class NullSchema implements Schema {}
public final class AnySchema implements Schema {}
public final class RefSchema implements Schema { public String name(); }

public enum StringFormat { DATE, TIME, DATE_TIME, URI, EMAIL, UUID, LOCAL_DATE_TIME, LOCAL_TIME }
```

The internal records of `Additional` are the only exception to "no public record": they are frozen
single-component markers.

### Document

```java
public final class SchemaDocument {
    public static SchemaDocument of(Schema root);
    public static Builder builder();
    public Schema root();
    public SequencedMap<String, Schema> definitions();
    public Optional<String> id();
    public Schema resolve(RefSchema ref);                             // never fails after build()
    public Builder toBuilder();
    public static final class Builder {
        public Builder root(Schema root);  public Builder root(SchemaBuilder<?, ?> root);
        public Builder define(String name, Schema schema);
        public Builder define(String name, SchemaBuilder<?, ?> schema);
        public Builder id(String id);                                 // URI reference, no non-empty fragment
        public SchemaDocument build();                                // InvalidSchemaException
    }
}

public final class InvalidSchemaException extends IllegalArgumentException {
    /** The message is "<location>: <reason>". Public: internal.Patterns builds it from the internal package. */
    public InvalidSchemaException(String location, String reason);
    /** Location in the model, e.g. "definitions.Server.properties.port". */
    public String location();
}
```

## Package `re.neotamia.schema.write`: writer

```java
public enum Dialect {
    DRAFT_07, DRAFT_2020_12;
    public static Dialect defaultDialect();                           // DRAFT_07
    public String metaSchemaUri();
}

public final class SchemaWriter {
    public static SchemaWriter draft07();
    public static SchemaWriter of(Dialect dialect);
    public Dialect dialect();
    /** Indented JSON text, LF, final line break. Deterministic. */
    public String toJson(SchemaDocument document);
    public void writeJson(SchemaDocument document, Appendable out) throws IOException;
    /** Unmodifiable generic tree: Map (fixed order), List, String, Long/BigInteger/BigDecimal, Boolean. */
    public Map<String, Object> toTree(SchemaDocument document);
}
```

Output rules: [json-schema-output.md](json-schema-output.md).

## Package `re.neotamia.schema.validate`: validation and report

```java
public final class Validator {
    public static Validator of(SchemaDocument document);
    public static Validator of(SchemaDocument document, ValidationOptions options);
    /** Never throws an exception because of data, as long as it is not modified during the call. */
    public ValidationReport validate(@Nullable Object data);
}

public final class ValidationOptions {
    public static ValidationOptions defaults();
    public static Builder builder();
    public Severity severityOf(Category category);                    // replacement or default
    public static final class Builder {
        public Builder severity(Category category, Severity severity);
        public ValidationOptions build();
    }
}

public enum Severity { ERROR, WARNING }

public final class Category {
    // Core constants: see report-format.md (MISSING_VALUE, UNKNOWN_KEY, WRONG_TYPE, …)
    public static Category of(String namespacedCode, Severity defaultSeverity); // "ntconfig:precision-loss"
    public String code();
    public Severity defaultSeverity();
    // equals/hashCode by code; toString() = code
}

public final class Path {
    public static Path root();
    public static Path of(Object... segments);                        // String = key, Integer = index
    public Path key(String name);
    public Path index(int index);
    public Path resolve(Path relative);
    public Optional<Path> parent();
    public List<PathSegment> segments();
    public boolean isRoot();
    public String toString();                                         // RFC 9535 JSONPath, shorthand form
    public String toNormalizedPath();                                 // normalized RFC 9535 JSONPath
}

public sealed interface PathSegment {
    record Key(String name) implements PathSegment {}
    record Index(int index) implements PathSegment {}
}

public final class Anomaly {
    public static Builder builder(Path path, Category category);
    public Path path();
    public Category category();
    public Severity severity();
    public String expected();
    public String found();
    public String message();
    public Optional<Path> cycleTarget();                              // first occurrence of a cyclic-value container
    public Anomaly withSeverity(Severity severity);
    public Anomaly prefixed(Path base);                               // moves path and cycleTarget
    public static String render(@Nullable Object value);              // standard "found" rendering
    public static final class Builder {
        public Builder severity(Severity severity);                   // default: the one of the category
        public Builder expected(String expected);
        public Builder found(String found);
        public Builder foundValue(@Nullable Object value);            // = found(render(value))
        public Builder foundCycle(String kind, Path target);          // found = "<kind> (cycle to <target>)"
        public Builder message(String message);                       // default: generated
        public Anomaly build();
    }
}

public final class ValidationReport {
    public static ValidationReport empty();
    public static ValidationReport of(List<Anomaly> anomalies);
    public static ValidationReport merge(ValidationReport... reports);
    public List<Anomaly> anomalies();
    public List<Anomaly> errors();
    public List<Anomaly> warnings();
    public boolean isSuccess();
    public ValidationReport prefixed(Path base);
    public ValidationReport withSeverity(Category category, Severity severity);
    public String format();                                           // one line per anomaly
}
```

`PathSegment.Key`/`Index` are frozen single-component records, like `Additional`.

## Compatibility

Rules to judge whether a change is a break (`!` in the commit and the changelog, principle III):

| Change | Break? |
|---|---|
| Add a method to a builder, an accessor to a shape, a core `Category` constant | no |
| Add a value to `StringFormat` or `Dialect` | no for the callers; documented (the exhaustive `switch` of integrators must have a `default` branch) |
| Add a shape to `Schema` (sealed) or a value to `Severity` | **yes** |
| Change the code of a category, its default severity, the rendering of a path, the form of a line of `format()` | **yes** |
| Change the text of a message | no (the messages are not contractual; only category, path, expected, found are) |
| Change the JSON output of an existing model | **yes** (except a fix of an output not conforming to the meta-schema, which is a `fix`) |

## Usage example (non-normative)

```java
SchemaDocument doc = SchemaDocument.builder()
    .define("Server", Schemas.object()
        .property("host", Schemas.string().minLength(1).description("Host name"))
        .property("port", Schemas.integer().range(1, 65535).defaultValue(25565)))
    .root(Schemas.object()
        .property("servers", Schemas.list(Schemas.ref("Server")))
        .allowExtra("$schema"))
    .build();

String json = SchemaWriter.draft07().toJson(doc);

ValidationReport report = Validator.of(doc, ValidationOptions.builder()
        .severity(Category.UNKNOWN_KEY, Severity.WARNING)
        .build())
    .validate(data);
if (!report.isSuccess()) System.err.print(report.format());
```
