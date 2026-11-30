# Contrat : DSL Kotlin (`ntschema-kotlin`)

Paquet `re.neotamia.schema.kotlin`. Le module dépend de `ntschema-core` (en `api`) et de
`kotlin-stdlib` (en `api`). Chaque fonction du DSL appelle exactement un builder du core : le DSL
n'ajoute **aucun** comportement (constitution II). Mode `explicitApi()` ; KDoc sur tout symbole public.

## Surface

```kotlin
@DslMarker public annotation class SchemaDsl

/** Construit un document (racine + définitions). */
public fun schemaDocument(block: DocumentScope.() -> Unit): SchemaDocument

/** Construit une forme seule (document sans définitions via SchemaDocument.of). */
public fun schema(block: ShapeFactory.() -> Schema): Schema

@SchemaDsl
public class DocumentScope : ShapeFactory {
    public var id: String?
    public fun root(schema: Schema)
    public fun define(name: String, schema: Schema)
}

/** Fabriques de formes, disponibles dans tous les blocs. Paramètres nommés = contraintes ; bloc = métadonnées. */
public interface ShapeFactory {
    public fun string(minLength: Int? = null, maxLength: Int? = null, pattern: String? = null,
                      format: StringFormat? = null, meta: MetaScope.() -> Unit = {}): StringSchema
    public fun integer(min: Long? = null, max: Long? = null, exclusiveMin: Long? = null,
                       exclusiveMax: Long? = null, multipleOf: Long? = null,
                       meta: MetaScope.() -> Unit = {}): IntegerSchema
    /** Bornes au-delà de 64 bits (nom distinct : deux surcharges à défauts seraient ambiguës). */
    public fun bigInteger(min: BigInteger? = null, max: BigInteger? = null, /* … */
                          meta: MetaScope.() -> Unit = {}): IntegerSchema
    public fun number(min: BigDecimal? = null, max: BigDecimal? = null, /* … */
                      meta: MetaScope.() -> Unit = {}): NumberSchema
    public fun bool(meta: MetaScope.() -> Unit = {}): BooleanSchema
    public fun nul(meta: MetaScope.() -> Unit = {}): NullSchema
    public fun enumOf(vararg values: Any?, meta: MetaScope.() -> Unit = {}): EnumSchema
    public fun obj(block: ObjectScope.() -> Unit): ObjectSchema
    public fun list(items: Schema, minItems: Int? = null, maxItems: Int? = null,
                    meta: MetaScope.() -> Unit = {}): ArraySchema
    public fun set(items: Schema, minItems: Int? = null, maxItems: Int? = null,
                   meta: MetaScope.() -> Unit = {}): ArraySchema
    public fun tuple(vararg items: Schema, meta: MetaScope.() -> Unit = {}): TupleSchema
    public fun map(values: Schema, minEntries: Int? = null, maxEntries: Int? = null,
                   meta: MetaScope.() -> Unit = {}): MapSchema
    public fun any(meta: MetaScope.() -> Unit = {}): AnySchema
    public fun ref(name: String, meta: MetaScope.() -> Unit = {}): RefSchema
}

@SchemaDsl
public open class MetaScope {
    public var title: String?
    public var description: String?
    public var markdownDescription: String?
    public var default: Any?            // l'affectation (même à null) marque la présence d'un défaut
    public var examples: List<Any?>
    public var deprecated: String?      // message ; "" = message par défaut
    public var nullable: Boolean
    public fun extension(keyword: String, value: Any?)
}

@SchemaDsl
public class ObjectScope : MetaScope(), ShapeFactory {
    public fun property(name: String, schema: Schema)
    public fun closed()                  // défaut
    public fun open()
    public fun additional(schema: Schema)
    public fun allowExtra(vararg names: String)
}

// Écriture et validation
public fun SchemaDocument.toJson(dialect: Dialect = Dialect.DRAFT_07): String
public fun SchemaDocument.toTree(dialect: Dialect = Dialect.DRAFT_07): Map<String, Any?>
public fun SchemaDocument.validate(data: Any?, options: ValidationOptions = ValidationOptions.defaults()): ValidationReport
public fun validationOptions(block: ValidationOptions.Builder.() -> Unit): ValidationOptions
```

Les types `Path`, `Anomaly`, `ValidationReport`, `Category` du core s'utilisent tels quels (accesseurs
Java vus comme propriétés Kotlin) ; le module n'en crée pas d'équivalent.

## Exemple (même document que l'exemple Java)

```kotlin
val doc = schemaDocument {
    define("Server", obj {
        property("host", string(minLength = 1) { description = "Host name" })
        property("port", integer(min = 1, max = 65535) { default = 25565 })
    })
    root(obj {
        property("servers", list(ref("Server")))
        allowExtra("\$schema")
    })
}
check(doc.toJson() == SchemaWriter.draft07().toJson(javaDoc))   // US5 sc. 1
```

## Vérifications

- Équivalence : pour chaque cas de test du DSL, la sortie `toJson` est identique à celle du même
  document construit avec l'API Java (US5 sc. 1).
- Isolation : `ntschema-core` ne voit jamais `kotlin-stdlib` (US5 sc. 2, `verifyNoRuntimeDependencies`).
