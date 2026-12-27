# Contract: core Java API (additions of spec 002)

Extends [the API contract of spec 001](../../001-schema-model-validation/contracts/java-api.md), whose general
conventions hold (no `null` unless marked `@Nullable`, unmodifiable returned collections, copied arguments
except the value `Validator.validate` reads in place,
immutable built objects, `InvalidSchemaException` at `build()`, a setter called twice keeps its last value,
a list-valued method appends). The signatures below are normative; everything else, `internal` included, is
not an API. Decisions: [research.md](../research.md) R1 to R5, R7, R13, R15.

## Package `re.neotamia.schema`: model

```java
public sealed interface Schema
        permits StringSchema, IntegerSchema, NumberSchema, BooleanSchema, NullSchema, EnumSchema,
                ObjectSchema, ArraySchema, TupleSchema, MapSchema, AnySchema, RefSchema,
                UnionSchema, ConstSchema, VerdictSchema {                  // ! three new permits
    Metadata metadata();
    boolean nullable();
    Logic logic();                                                      // empty for a reference and a verdict
    Optional<String> anchor();
    Optional<String> dynamicAnchor();
}

public final class Schemas {
    // spec 001 factories unchanged, plus:
    public static UnionSchema.Builder union(Schema... members);         // typed: `type` is the member list
    public static UnionSchema.Builder union(SchemaBuilder<?, ?>... members);
    public static UnionSchema.Builder untyped(Schema... members);       // no `type`
    public static UnionSchema.Builder untyped(SchemaBuilder<?, ?>... members);
    public static ConstSchema.Builder constant(Object value);           // JSON value, not null
    public static VerdictSchema accept();                               // `true`
    public static VerdictSchema reject();                               // `false`
    public static TupleSchema.Builder tuple(Schema... items);           // spec 001; now 0 items allowed with an open or typed rest
    public static RefSchema.Builder ref(Reference target);
    public static RefSchema.Builder refAnchor(String anchor);           // = ref(Reference.anchor(anchor))
    public static RefSchema.Builder dynamicRef(String anchor);          // = ref(Reference.dynamic(anchor))
    public static RefSchema.Builder dynamicRef(String documentId, String anchor);
}

public abstract sealed class SchemaBuilder<B extends SchemaBuilder<B, S>, S extends Schema>
        permits /* spec 001 builders */, UnionSchema.Builder, ConstSchema.Builder {   // ! two new permits
    // spec 001 methods unchanged, plus:
    public final B allOf(Schema... shapes);       public final B allOf(SchemaBuilder<?, ?>... shapes);
    public final B anyOf(Schema... shapes);       public final B anyOf(SchemaBuilder<?, ?>... shapes);
    public final B oneOf(Schema... shapes);       public final B oneOf(SchemaBuilder<?, ?>... shapes);
    public final B not(Schema shape);             public final B not(SchemaBuilder<?, ?> shape);
    // each of when/then/otherwise is kept without the others, with no effect on the verdict
    public final B when(Schema condition);        public final B when(SchemaBuilder<?, ?> condition);   // `if`
    public final B then(Schema shape);            public final B then(SchemaBuilder<?, ?> shape);
    public final B otherwise(Schema shape);       public final B otherwise(SchemaBuilder<?, ?> shape);   // `else`
    public final B anchor(String name);                                 // root or definition shape only
    public final B dynamicAnchor(String name);
    public final B readOnly(boolean readOnly);
    public final B writeOnly(boolean writeOnly);
    public final B comment(String comment);                             // `$comment`
    public final B contentEncoding(String encoding);
    public final B contentMediaType(String mediaType);
    public final B contentSchema(Schema schema);  public final B contentSchema(SchemaBuilder<?, ?> schema);
}

public final class Logic {
    public static Logic empty();
    public List<Schema> allOf();
    public List<Schema> anyOf();
    public List<Schema> oneOf();
    public Optional<Schema> not();
    public Optional<Schema> condition();                                // `if`
    public Optional<Schema> then();
    public Optional<Schema> otherwise();                                // `else`
    public boolean isEmpty();
}

public final class Metadata {
    // spec 001 accessors unchanged, plus:
    public boolean readOnly();
    public boolean writeOnly();
    public Optional<String> comment();
    public Optional<String> contentEncoding();
    public Optional<String> contentMediaType();
    public Optional<Schema> contentSchema();
}
```

A builder overload that takes a `SchemaBuilder` builds it with its location prefixed, as spec 001 does
(`allOf[1].minLength`, `then.properties.volume`, `members[0].maxLength`, `patternProperties.^perm\..type`).

### New shapes

```java
public final class UnionSchema implements Schema {
    public List<Schema> members();
    public boolean typed();
    public Builder toBuilder();
    public static final class Builder extends SchemaBuilder<Builder, UnionSchema> {}
}

public final class ConstSchema implements Schema {
    public Object value();                                              // a JSON value, deeply unmodifiable
    public Builder toBuilder();
    public static final class Builder extends SchemaBuilder<Builder, ConstSchema> {}
}

public final class VerdictSchema implements Schema {
    public boolean accepts();
}
```

### Changed shapes

```java
public final class ObjectSchema implements Schema {
    // spec 001 accessors unchanged, plus:
    public SequencedSet<String> required();
    public SequencedMap<String, Schema> patternProperties();
    public Optional<Schema> propertyNames();
    public SequencedMap<String, SequencedSet<String>> dependentRequired();
    public SequencedMap<String, Schema> dependentSchemas();
    public OptionalInt minProperties();  public OptionalInt maxProperties();
    public Optional<Schema> unevaluatedProperties();
    public static final class Builder extends SchemaBuilder<Builder, ObjectSchema> {
        // spec 001 methods unchanged, plus:
        public Builder required(String... names);
        public Builder requiredProperty(String name, Schema schema);    // property + required
        public Builder requiredProperty(String name, SchemaBuilder<?, ?> schema);
        public Builder patternProperty(String pattern, Schema schema);
        public Builder patternProperty(String pattern, SchemaBuilder<?, ?> schema);
        public Builder propertyNames(Schema schema);  public Builder propertyNames(SchemaBuilder<?, ?> schema);
        public Builder dependentRequired(String key, String... required);   // a key may also have a dependent shape
        public Builder dependentSchema(String key, Schema schema);
        public Builder dependentSchema(String key, SchemaBuilder<?, ?> schema);
        public Builder minProperties(int n);  public Builder maxProperties(int n);
        public Builder unevaluatedProperties(Schema schema);            // reject() for `false`
        public Builder unevaluatedProperties(SchemaBuilder<?, ?> schema);
    }
}

public final class ArraySchema implements Schema {
    // spec 001 accessors unchanged, plus:
    public Optional<Schema> contains();
    public OptionalInt minContains();  public OptionalInt maxContains();
    public Optional<Schema> unevaluatedItems();
    public static final class Builder extends SchemaBuilder<Builder, ArraySchema> {
        public Builder contains(Schema schema);  public Builder contains(SchemaBuilder<?, ?> schema);
        public Builder minContains(int n);  public Builder maxContains(int n);   // kept without contains, no effect
        public Builder unevaluatedItems(Schema schema);  public Builder unevaluatedItems(SchemaBuilder<?, ?> schema);
    }
}

public final class TupleSchema implements Schema {
    public List<Schema> items();                                        // spec 001
    public Rest rest();
    public OptionalInt minItems();  public OptionalInt maxItems();      // minItems defaults to items().size()
    public boolean unique();
    public Optional<Schema> contains();
    public OptionalInt minContains();  public OptionalInt maxContains();
    public Optional<Schema> unevaluatedItems();
    public Builder toBuilder();
    public static final class Builder extends SchemaBuilder<Builder, TupleSchema> {
        public Builder closed();                                        // default: no item after the prefix
        public Builder open();                                          // no `items` keyword: further items free and unevaluated
        public Builder rest(Schema schema);  public Builder rest(SchemaBuilder<?, ?> schema);
        public Builder minItems(int n);  public Builder maxItems(int n);
        public Builder unique(boolean unique);
        public Builder contains(Schema schema);  public Builder contains(SchemaBuilder<?, ?> schema);
        public Builder minContains(int n);  public Builder maxContains(int n);
        public Builder unevaluatedItems(Schema schema);  public Builder unevaluatedItems(SchemaBuilder<?, ?> schema);
    }
    public sealed interface Rest {
        record Closed() implements Rest {}
        record Open() implements Rest {}
        record Typed(Schema schema) implements Rest {}
    }
}

public final class MapSchema implements Schema {
    // spec 001 accessors unchanged, plus:
    public Optional<Schema> propertyNames();
    public static final class Builder extends SchemaBuilder<Builder, MapSchema> {
        public Builder propertyNames(Schema schema);  public Builder propertyNames(SchemaBuilder<?, ?> schema);
    }
}

public final class EnumSchema implements Schema {}                      // values may now be containers

public final class RefSchema implements Schema {
    public String name();                                               // definition or anchor name; the $id for a DOCUMENT reference
    public Reference target();
}

public final class Reference {
    public enum Kind { DEFINITION, ANCHOR, DOCUMENT, DYNAMIC }
    public static Reference definition(String name);                    // spec 001 form
    public static Reference definition(String documentId, String name);
    public static Reference anchor(String name);
    public static Reference anchor(String documentId, String name);
    public static Reference document(String documentId);
    public static Reference dynamic(String anchor);
    public static Reference dynamic(String documentId, String anchor);
    public Kind kind();
    public Optional<String> documentId();
    public Optional<String> name();                                     // empty for DOCUMENT
    // equals/hashCode by kind, documentId and name
}

public enum StringFormat {
    DATE, TIME, DATE_TIME, URI, EMAIL, UUID, LOCAL_DATE_TIME, LOCAL_TIME,          // spec 001
    DURATION, IDN_EMAIL, HOSTNAME, IDN_HOSTNAME, IPV4, IPV6, URI_REFERENCE, IRI,
    IRI_REFERENCE, URI_TEMPLATE, JSON_POINTER, RELATIVE_JSON_POINTER, REGEX        // spec 002
}
```

`TupleSchema.Rest` follows the rule of spec 001 for `ObjectSchema.Additional`: frozen single-component
markers are the only public records.

### Document

```java
public final class SchemaDocument {
    // spec 001 methods unchanged, plus:
    public SequencedMap<String, SchemaDocument> embedded();
    public static final class Builder {
        public Builder embed(String name, SchemaDocument document);     // a resource: needs its own id
    }
}
```

`resolve(RefSchema)` resolves in this document; a dynamic reference resolves to its static target.

## Package `re.neotamia.schema.write`

```java
public final class SchemaWriter {
    // spec 001 methods unchanged; toJson, writeJson and toTree may now throw DialectException
}

public final class DialectException extends IllegalArgumentException {
    public DialectException(Dialect dialect, List<Refusal> refusals);   // at least one refusal; spec 003 throws it too
    public Dialect dialect();
    public List<Refusal> refusals();                                    // at least one, in the order of the writing
    public static final class Refusal {
        public static Refusal of(String location, String construct);
        public String location();                                       // "definitions.Item.unevaluatedProperties"; "root" for the root shape
        public String construct();                                      // "unevaluatedProperties", "minContains: 2"
        // equals/hashCode by location and construct; serializable, like the exception
    }
}
```

## Package `re.neotamia.schema.validate`

```java
public final class Category {
    // spec 001 constants unchanged, plus:
    public static final Category MISSING_KEY;                           // missing-key
    public static final Category NO_ALTERNATIVE_MATCHES;                // no-alternative-matches
    public static final Category SEVERAL_ALTERNATIVES_MATCH;            // several-alternatives-match
    public static final Category FORBIDDEN_SHAPE;                       // forbidden-shape
    public static final Category INVALID_KEY_NAME;                      // invalid-key-name
    public static final Category CONTAINS;                              // contains
    public static final Category FORBIDDEN_VALUE;                       // forbidden-value
}

public final class ValidationOptions {
    public boolean checksFormats();                                     // default true
    public static final class Builder {
        public Builder checkFormats(boolean check);                     // false: annotation mode
    }
}

public final class Anomaly {
    // spec 001 methods unchanged, plus:
    public List<Alternative> alternatives();                            // empty for every other anomaly
    public Optional<Selection> selection();
    public Optional<String> keyword();                                  // anyOf/oneOf for the validator; starts each header of format()
    public static final class Alternative {
        public static Alternative of(int index, List<Anomaly> anomalies);
        public int index();
        public List<Anomaly> anomalies();
    }
    public static final class Selection {
        public static Selection selected(String key, int alternative);
        public static Selection unselected(String key, List<Anomaly> keyAnomalies);
        public String key();
        public OptionalInt alternative();
        public List<Anomaly> anomalies();                               // empty when an alternative is selected
    }
    public static final class Builder {
        public Builder alternative(int index, List<Anomaly> anomalies); // appends; indexes strictly increasing
        public Builder selection(Selection selection);
        public Builder keyword(String keyword);                         // not null nor blank; line breaks become spaces
    }
}

public final class ValidationReport {
    // spec 001 methods unchanged; isSuccess(), errors() and warnings() read the top-level anomalies only;
    // withSeverity(Category, Severity) replaces at every depth; format() adds the held lines
}
```

`prefixed(Path)` of an anomaly and of a report moves the held anomalies and the anomalies of a selection.

## Compatibility

Rows added to the table of spec 001:

| Change | Break? |
|---|---|
| The new permits of `Schema` and `SchemaBuilder` | **yes**: an exhaustive `switch` over `Schema` no longer compiles; marked `!`, announced to NTConfig |
| A method added to `Schema` (sealed: no integrator implements it) | no |
| A new value of `StringFormat` | no for the callers; documented, as in spec 001 |
| A new core `Category` constant, the held alternatives, the selection | no |
| `SchemaWriter` throwing `DialectException` for a draft-07 model of spec 002 | no: a model of spec 001 never holds such a construct |
| A pattern refused by spec 001 that spec 002 accepts | no (a refusal lifted) |

## Usage example (non-normative)

```java
SchemaDocument doc = SchemaDocument.builder()
    .define("Sound", Schemas.object()
        .requiredProperty("type", Schemas.constant("sound"))
        .requiredProperty("volume", Schemas.number().minimum(0)))
    .define("Message", Schemas.object()
        .requiredProperty("type", Schemas.constant("message"))
        .requiredProperty("text", Schemas.string()))
    .root(Schemas.list(Schemas.any().oneOf(Schemas.ref("Sound"), Schemas.ref("Message"))))
    .build();

ValidationReport report = Validator.of(doc).validate(List.of(Map.of("type", "sound", "volum", 2)));
// $[0] no-alternative-matches, selection "type" -> 0, holding missing-key "volume" and unknown-key "volum"
```
