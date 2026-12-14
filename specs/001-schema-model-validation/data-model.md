# Data Model: Modèle de schéma, écriture et validation

Entités du core (paquet `re.neotamia.schema` et sous-paquets). Les signatures exactes sont dans
[contracts/java-api.md](contracts/java-api.md) ; ce document fixe les champs, les relations et les
règles vérifiées à la construction. Tous les objets construits sont immuables et sûrs entre threads.

## Valeur JSON générique

Ce n'est pas une classe : c'est la convention partagée par les valeurs du modèle (défauts, exemples,
énumérations, extensions), l'arbre écrit et les données validées.

| Nature | Types Java acceptés |
|---|---|
| objet | `Map<String, ?>` (toute implémentation ; clés `String` non nulles) |
| liste | `List<?>` |
| texte | `String` |
| entier | `Byte`, `Short`, `Integer`, `Long`, `BigInteger` |
| décimal | `Float`, `Double`, `BigDecimal` (finis) |
| booléen | `Boolean` |
| nul | `null` |

- **Dans le modèle** (défaut, exemples, énumération, extensions) : toute autre valeur, un `NaN`/infini,
  une clé non textuelle ou une structure cyclique fait échouer la construction. La valeur est copiée en
  profondeur dans des `Map` (ordre d'itération d'origine conservé) et `List` non modifiables.
- **Dans les données validées** : toute autre valeur donne une anomalie `wrong-type` (trouvé : nom de
  la classe), jamais une exception. Un `NaN` ou un infini (`Float`, `Double`) est classé `wrong-type`
  avant toute conversion en `BigDecimal`, donc jamais converti ; la valeur trouvée est rendue `NaN`,
  `Infinity` ou `-Infinity`.
- **Égalité JSON** (énumération, doublons, contrôle des défauts) : nombres égaux par valeur
  mathématique (`1` == `1.0` == `BigDecimal("1.00")`), textes par égalité exacte (casse comprise), objets
  par ensemble de clés et valeurs, listes par ordre et valeurs.

## SchemaDocument

| Champ | Type | Règles |
|---|---|---|
| `root` | `Schema` | obligatoire |
| `definitions` | `SequencedMap<String, Schema>` | ordre de déclaration ; noms `[A-Za-z0-9._-]+`, uniques |
| `id` | `Optional<String>` | écrit en `$id` s'il est présent |

Règles vérifiées par `SchemaDocument.Builder.build()` (`InvalidSchemaException`, avec l'emplacement
dans le modèle, ex. `definitions.Server.properties.port`) :

1. Chaque `RefSchema` vise une définition existante.
2. Aucun cycle de références sans conteneur intermédiaire (`A → ref B → ref A`).
3. Chaque valeur par défaut est conforme à sa forme (validation avec les gravités par défaut ; un
   avertissement est toléré, une erreur est refusée). Ce contrôle est fait ici, et non au `build()` de la
   forme, parce qu'une forme peut contenir des références qui ne se résolvent que dans le document.

`SchemaDocument.of(Schema)` crée un document sans définitions.

## Schema (forme) — `sealed interface`

Champs communs à toutes les formes :

| Champ | Type | Règles |
|---|---|---|
| `metadata` | `Metadata` | voir ci-dessous |
| `nullable` | `boolean` | défaut `false` ; `true` : `null` accepté |

Formes (classes `final`) et champs propres :

| Forme | Champs | Règles de construction |
|---|---|---|
| `StringSchema` | `minLength`, `maxLength` (`OptionalInt`, ≥ 0), `pattern` (`Optional<String>`), `format` (`Optional<StringFormat>`) | min ≤ max ; motif lu en ECMA-262 (`u`) et compilable après contrôle et traduction (R8) ; format local et `pattern` exclusifs |
| `IntegerSchema` | `minimum`, `maximum`, `exclusiveMinimum`, `exclusiveMaximum` (`Optional<BigInteger>`), `multipleOf` (`Optional<BigInteger>`, > 0) | intervalle non vide (ex. min 5 / exclusiveMax 5 refusé) |
| `NumberSchema` | mêmes bornes en `Optional<BigDecimal>`, `multipleOf` (`Optional<BigDecimal>`, > 0) | intervalle non vide |
| `BooleanSchema` | — | — |
| `NullSchema` | — | `nullable` sans effet (toujours vrai) |
| `EnumSchema` | `values` (`List<Object>`, scalaires JSON, ordre conservé) | au moins une valeur ; pas de doublon (égalité JSON) ; `null` interdit dans la liste (passer par `nullable`) |
| `ObjectSchema` | `properties` (`SequencedMap<String, Schema>`), `additional` (`Additional` : `CLOSED`, `OPEN` ou `TYPED(Schema)`), `extraNames` (`SequencedSet<String>`) | noms uniques ; `extraNames` seulement si `CLOSED`, sans recouvrement avec `properties` ; défaut : `CLOSED` |
| `ArraySchema` | `items` (`Schema`), `unique` (`boolean` ; vrai = ensemble), `minItems`, `maxItems` (`OptionalInt`) | min ≤ max |
| `TupleSchema` | `items` (`List<Schema>`, ≥ 1) | taille exacte = nombre de formes |
| `MapSchema` | `values` (`Schema`), `minEntries`, `maxEntries` (`OptionalInt`) | min ≤ max |
| `AnySchema` | — | toute valeur générique, `null` compris |
| `RefSchema` | `name` (`String`) | nom syntaxiquement valide ; existence vérifiée par le document |

Remarques :

- Objet par défaut **fermé** : c'est le cas courant de NTConfig (FR-003 de la spec NTConfig 001) ;
  `open()` et `additional(Schema)` sont explicites.
- Un objet n'a jamais de propriété obligatoire (FR-025).
- `TupleSchema` exige exactement autant d'éléments que de formes (`taille incorrecte` sinon).

## Metadata

| Champ | Type | Écrit sous |
|---|---|---|
| `title` | `Optional<String>` | `title` |
| `description` | `Optional<String>` | `description` |
| `markdownDescription` | `Optional<String>` | `markdownDescription` (et `description` si celle-ci est absente) |
| `defaultValue` | `hasDefault()` + `defaultValue()` (peut valoir `null`) | `default` |
| `examples` | `List<Object>` | `examples` |
| `deprecation` | `Optional<String>` (message ; présent = obsolète) | draft-07 : `deprecationMessage` ; 2020-12 : `deprecated: true` + `deprecationMessage` |
| `extensions` | `SequencedMap<String, Object>` | recopiées telles quelles, après les mots-clés standard |

Règles : un nom d'extension ne commence pas par `$` et n'est pas un mot-clé que NTSchema écrit (liste
dans [json-schema-output.md](contracts/json-schema-output.md#mots-clés-réservés)) ; ses valeurs sont des
valeurs JSON génériques.

## StringFormat — `enum`

`DATE`, `TIME`, `DATE_TIME`, `URI`, `EMAIL`, `UUID`, `LOCAL_DATE_TIME`, `LOCAL_TIME`. Écriture et
vérification : [research.md](research.md) R7.

## Dialect — `enum`

`DRAFT_07` (défaut), `DRAFT_2020_12`. Ne change que les mots-clés écrits (FR-011).

## Path et PathSegment

| Entité | Champs | Règles |
|---|---|---|
| `Path` | segments (liste chaînée persistante) | `Path.root()` ; `key(String)`, `index(int ≥ 0)` créent un enfant ; égalité par segments |
| `PathSegment` | `sealed` : `Key(String name)`, `Index(int index)` | — |

Rendus texte : [report-format.md](contracts/report-format.md#chemin).

## Category

| Champ | Type | Règles |
|---|---|---|
| `code` | `String` | core : `[a-z0-9-]+` ; intégrateur : `[a-z0-9-]+:[a-z0-9-]+` (espace de noms obligatoire) |
| `defaultSeverity` | `Severity` | — |

Égalité et `hashCode` par `code`. Liste des catégories core : [report-format.md](contracts/report-format.md#catégories).

## Severity — `enum`

`ERROR`, `WARNING`.

## Anomaly

| Champ | Type | Règles |
|---|---|---|
| `path` | `Path` | obligatoire |
| `category` | `Category` | obligatoire |
| `severity` | `Severity` | obligatoire (celle de la catégorie après options, ou fixée par l'intégrateur) |
| `expected` | `String` | texte lisible, non nul (peut être vide) |
| `found` | `String` | rendu de la valeur trouvée (voir report-format) |
| `message` | `String` | anglais, non vide |

Construite par le validateur, ou par un intégrateur via `Anomaly.builder()`. `withSeverity(Severity)` et
`prefixed(Path)` renvoient une copie.

## ValidationReport

| Champ | Type | Règles |
|---|---|---|
| `anomalies` | `List<Anomaly>` | ordre de parcours de la donnée ; ordre d'ajout pour un rapport construit à la main |

Dérivés : `isSuccess()` ⇔ aucune anomalie `ERROR` (FR-026) ; `errors()`, `warnings()`. Opérations :
`ValidationReport.of(...)`, `empty()`, `merge(ValidationReport...)` (concaténation dans l'ordre des
arguments), `prefixed(Path)` (rebase toutes les anomalies sous un chemin), `format()` (une ligne par
anomalie).

## ValidationOptions

| Champ | Type | Règles |
|---|---|---|
| `severityOverrides` | `Map<Category, Severity>` | toute catégorie, core ou intégrateur |

`ValidationOptions.defaults()` : aucun remplacement (base de SC-002).

## Validator

Préparé une fois à partir d'un `SchemaDocument` et d'options (`Validator.of(document, options)`),
réutilisable et sûr entre threads. `validate(Object data)` → `ValidationReport`, ne lève rien pour une
donnée quelconque (seul un argument `document` nul est une erreur de programmation).

## Relations

```text
SchemaDocument 1 ── root ──> Schema
SchemaDocument 1 ── definitions ──> * Schema (par nom)
ObjectSchema ── properties ──> * Schema ; ── additional(TYPED) ──> Schema
ArraySchema / MapSchema ──> Schema ; TupleSchema ──> * Schema
RefSchema ··· nom ···> définition du document
Validator ──> SchemaDocument + ValidationOptions ──produit──> ValidationReport ──> * Anomaly ──> Path, Category, Severity
SchemaWriter ──> Dialect ──lit──> SchemaDocument ──produit──> texte JSON | arbre générique
```

Pas de cycle de vie : tout objet construit est figé ; « modifier » passe par `toBuilder()` et produit
un nouvel objet.
