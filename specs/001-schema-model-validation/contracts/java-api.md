# Contrat : API Java du core (`ntschema-core`)

C'est l'API publique que NTConfig et les tiers consomment. Les signatures ci-dessous sont normatives
(noms, types, nullabilité). Les corps et les membres privés ne le sont pas. Tout ce qui n'est pas listé
ici (notamment `re.neotamia.schema.internal`) n'est pas une API.

Conventions générales :

- Aucun paramètre ni retour public n'est `null`, sauf mention explicite (`@Nullable` dans la Javadoc).
  Un argument `null` non permis lève `NullPointerException` (erreur de programmation).
- Les collections retournées sont non modifiables. Les collections passées en argument sont copiées.
- Les objets construits sont immuables et sûrs entre threads ; les builders ne le sont pas.
- Une incohérence de modèle lève `InvalidSchemaException` (au `build()` d'une forme ou du document).
  Une donnée non conforme ne lève **jamais** d'exception.

## Paquet `re.neotamia.schema` : modèle

```java
public sealed interface Schema
        permits StringSchema, IntegerSchema, NumberSchema, BooleanSchema, NullSchema, EnumSchema,
                ObjectSchema, ArraySchema, TupleSchema, MapSchema, AnySchema, RefSchema {
    Metadata metadata();
    boolean nullable();
}

/** Point d'entrée : fabriques de builders. */
public final class Schemas {
    public static StringSchema.Builder string();
    public static IntegerSchema.Builder integer();
    public static NumberSchema.Builder number();
    public static BooleanSchema.Builder bool();
    public static NullSchema.Builder nul();
    public static EnumSchema.Builder enumOf(Object... values);        // scalaires JSON
    public static EnumSchema.Builder enumOf(Collection<?> values);
    public static ObjectSchema.Builder object();                      // fermé par défaut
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

/** Base commune des builders (auto-typée). */
public abstract sealed class SchemaBuilder<B extends SchemaBuilder<B, S>, S extends Schema>
        permits StringSchema.Builder, /* … un par forme … */ RefSchema.Builder {
    public final B title(String title);
    public final B description(String description);
    public final B markdownDescription(String markdown);
    public final B defaultValue(@Nullable Object value);              // valeur JSON générique
    public final B examples(Object... values);
    public final B deprecated();                                      // message par défaut
    public final B deprecated(String message);
    public final B nullable(boolean nullable);
    public final B extension(String keyword, @Nullable Object value);
    public abstract S build();                                        // InvalidSchemaException
}

public final class Metadata {
    public Optional<String> title();
    public Optional<String> description();
    public Optional<String> markdownDescription();
    public boolean hasDefault();
    public @Nullable Object defaultValue();                           // sens seulement si hasDefault()
    public List<Object> examples();
    public boolean deprecated();
    public Optional<String> deprecationMessage();
    public SequencedMap<String, Object> extensions();
}
```

### Formes

Chaque forme expose ses champs (voir [data-model.md](../data-model.md)), `toBuilder()`, `equals`,
`hashCode` (égalité structurelle) et `toString()`. Builders (méthodes en plus de `SchemaBuilder`) :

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
        public Builder range(long min, long max);                     // inclusif
        public Builder multipleOf(long v);  public Builder multipleOf(BigInteger v);
    }
}

public final class NumberSchema implements Schema {   // mêmes accesseurs en BigDecimal
    public static final class Builder extends SchemaBuilder<Builder, NumberSchema> {
        public Builder minimum(double v);  public Builder minimum(BigDecimal v);
        // maximum, exclusiveMinimum, exclusiveMaximum, range, multipleOf : idem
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
        public Builder closed();                                      // défaut
        public Builder open();
        public Builder additional(Schema schema);                     // objet typé
        public Builder allowExtra(String... names);                   // objet fermé seulement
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

Les records internes de `Additional` sont la seule exception à « pas de record public » : ce sont des
marqueurs à composant unique et figé.

### Document

```java
public final class SchemaDocument {
    public static SchemaDocument of(Schema root);
    public static Builder builder();
    public Schema root();
    public SequencedMap<String, Schema> definitions();
    public Optional<String> id();
    public Schema resolve(RefSchema ref);                             // jamais en échec après build()
    public Builder toBuilder();
    public static final class Builder {
        public Builder root(Schema root);  public Builder root(SchemaBuilder<?, ?> root);
        public Builder define(String name, Schema schema);
        public Builder define(String name, SchemaBuilder<?, ?> schema);
        public Builder id(String id);
        public SchemaDocument build();                                // InvalidSchemaException
    }
}

public final class InvalidSchemaException extends IllegalArgumentException {
    /** Emplacement dans le modèle, ex. "definitions.Server.properties.port". */
    public String location();
}
```

## Paquet `re.neotamia.schema.write` : écrivain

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
    /** Texte JSON indenté, LF, saut de ligne final. Déterministe. */
    public String toJson(SchemaDocument document);
    public void writeJson(SchemaDocument document, Appendable out) throws IOException;
    /** Arbre générique non modifiable : Map (ordre fixe), List, String, Long/BigInteger/BigDecimal, Boolean. */
    public Map<String, Object> toTree(SchemaDocument document);
}
```

Règles de sortie : [json-schema-output.md](json-schema-output.md).

## Paquet `re.neotamia.schema.validate` : validation et rapport

```java
public final class Validator {
    public static Validator of(SchemaDocument document);
    public static Validator of(SchemaDocument document, ValidationOptions options);
    /** Ne lève jamais d'exception à cause de data. */
    public ValidationReport validate(@Nullable Object data);
}

public final class ValidationOptions {
    public static ValidationOptions defaults();
    public static Builder builder();
    public Severity severityOf(Category category);                    // remplacement ou défaut
    public static final class Builder {
        public Builder severity(Category category, Severity severity);
        public ValidationOptions build();
    }
}

public enum Severity { ERROR, WARNING }

public final class Category {
    // Constantes core : voir report-format.md (MISSING_VALUE, UNKNOWN_KEY, WRONG_TYPE, …)
    public static Category of(String namespacedCode, Severity defaultSeverity); // "ntconfig:precision-loss"
    public String code();
    public Severity defaultSeverity();
    // equals/hashCode par code ; toString() = code
}

public final class Path {
    public static Path root();
    public static Path of(Object... segments);                        // String = clé, Integer = index
    public Path key(String name);
    public Path index(int index);
    public Path resolve(Path relative);
    public Optional<Path> parent();
    public List<PathSegment> segments();
    public boolean isRoot();
    public String toString();                                         // JSONPath RFC 9535, forme abrégée
    public String toNormalizedPath();                                 // JSONPath RFC 9535 normalisé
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
    public Anomaly withSeverity(Severity severity);
    public Anomaly prefixed(Path base);
    public static String render(@Nullable Object value);              // rendu « trouvé » standard
    public static final class Builder {
        public Builder severity(Severity severity);                   // défaut : celle de la catégorie
        public Builder expected(String expected);
        public Builder found(String found);
        public Builder foundValue(@Nullable Object value);            // = found(render(value))
        public Builder message(String message);                       // défaut : généré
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
    public String format();                                           // une ligne par anomalie
}
```

`PathSegment.Key`/`Index` sont des records à composant unique et figé, comme `Additional`.

## Compatibilité

Règles pour juger si un changement est une rupture (`!` dans le commit et le changelog, principe III) :

| Changement | Rupture ? |
|---|---|
| Ajouter une méthode à un builder, un accesseur à une forme, une constante `Category` core | non |
| Ajouter une valeur à `StringFormat` ou `Dialect` | non pour les appelants ; documenté (les `switch` exhaustifs des intégrateurs doivent avoir une branche `default`) |
| Ajouter une forme à `Schema` (sealed) ou une valeur à `Severity` | **oui** |
| Changer le code d'une catégorie, sa gravité par défaut, le rendu d'un chemin, la forme d'une ligne de `format()` | **oui** |
| Changer le texte d'un message | non (les messages ne sont pas contractuels ; seuls catégorie, chemin, attendu, trouvé le sont) |
| Changer la sortie JSON d'un modèle existant | **oui** (sauf correction d'une sortie non conforme au méta-schéma, qui est un `fix`) |

## Exemple d'usage (non normatif)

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
