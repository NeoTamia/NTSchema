# Contrat : sortie JSON Schema

Ce que `SchemaWriter` produit pour un `SchemaDocument`. Toute sortie DOIT être valide selon le
méta-schéma officiel de son dialecte (SC-001), et la même entrée DOIT produire le même texte octet pour
octet (FR-014).

## Dialectes

| | draft-07 (défaut) | 2020-12 |
|---|---|---|
| `$schema` | `http://json-schema.org/draft-07/schema#` | `https://json-schema.org/draft/2020-12/schema` |
| définitions | `definitions` | `$defs` |
| référence | `#/definitions/<nom>` | `#/$defs/<nom>` |
| tuple | `items: [...]`, `additionalItems: false` | `prefixItems: [...]`, `items: false` |
| obsolète | `deprecationMessage` | `deprecated: true` + `deprecationMessage` |
| `$ref` avec voisins, sans exclusion de `null` | `allOf: [{"$ref": …}]` + voisins | `$ref` + voisins directement |

Le dialecte ne change jamais les contraintes exprimées (FR-011).

## Correspondance des formes

| Forme | Mots-clés écrits |
|---|---|
| `StringSchema` | `type: "string"`, `format`, `pattern`, `minLength`, `maxLength` |
| — format `LOCAL_DATE_TIME` / `LOCAL_TIME` | `pattern` (motif de [research.md](../research.md) R7), pas de `format` |
| `IntegerSchema` | `type: "integer"`, `minimum`, `exclusiveMinimum`, `maximum`, `exclusiveMaximum`, `multipleOf` |
| `NumberSchema` | `type: "number"`, mêmes bornes |
| `BooleanSchema` | `type: "boolean"` |
| `NullSchema` | `type: "null"` |
| `EnumSchema` | `enum: [...]` (pas de `type`) |
| `ObjectSchema` fermé | `type: "object"`, `properties` (propriétés déclarées, puis chaque nom de `extraNames` → `true`), `additionalProperties: false` |
| `ObjectSchema` ouvert | `type: "object"`, `properties` (pas de `additionalProperties`) |
| `ObjectSchema` typé | `type: "object"`, `properties`, `additionalProperties: {…}` |
| `ArraySchema` | `type: "array"`, `items: {…}`, `minItems`, `maxItems`, `uniqueItems: true` si ensemble |
| `TupleSchema` | `type: "array"`, forme tuple du dialecte, `minItems: N` |
| `MapSchema` | `type: "object"`, `additionalProperties: {…}`, `minProperties`, `maxProperties` |
| `AnySchema` | `{}` (plus les métadonnées éventuelles) |
| `RefSchema` sans voisin ni exclusion de `null` | `{"$ref": "<référence>"}` |

`properties` vide n'est pas écrit. Une borne, une longueur ou une taille absente n'est pas écrite.
Un `pattern` est écrit tel que déclaré dans le modèle, jamais réécrit : les traductions de
[research.md](../research.md) R8 (`$`, `.`, `\s`, `\b`, `\B`, `\u{…}`) ne servent qu'à la compilation
interne.

## Valeur nulle acceptée (`nullable`)

| Forme | Écriture |
|---|---|
| forme avec `type` | `type: ["<type>", "null"]` |
| `EnumSchema` | `null` ajouté en fin de `enum` |
| `AnySchema`, `NullSchema` | inchangée |
| `RefSchema` | `anyOf: [{"$ref": …}, {"type": "null"}]` (les métadonnées restent à côté de `anyOf`) |

## Référence vers une définition qui accepte `null`

Une définition **accepte `null`** si elle est `nullable()`, ou si c'est un `NullSchema` ou un
`AnySchema`. Une `RefSchema` n'accepte `null` que si elle est `nullable()` : sa cible a beau
l'accepter, le validateur rapporte `missing-value` à la référence elle-même (FR-023).

Un `RefSchema` non `nullable` dont la définition cible accepte `null` exclut `null` à la référence :
`allOf: [{"$ref": …}, {"not": {"type": "null"}}]`. Un `$ref` nu accepterait `null`, puisque la cible
l'accepte, alors que le validateur rapporte `missing-value` pour une valeur non `nullable` (FR-023).
C'est vrai aussi quand la cible est un `AnySchema` : donnée `null` sur une référence non `nullable`
vers une définition `AnySchema` → `missing-value`, et l'écrivain exclut `null` de la même manière, par
le même `allOf`.

- L'item `{"not": {"type": "null"}}` rejoint l'`allOf` qui porte déjà les voisins de la référence
  (`description`, `default`…), au lieu d'être imbriqué dans un second `allOf` ; les métadonnées restent
  à côté de `allOf`, comme le veut la règle des voisins de `$ref` ([research.md](../research.md) R9).
- La forme est la même dans les deux dialectes : le dialecte ne change que ses propres mots-clés
  (FR-011), et `not` sous `allOf` est valide partout. En 2020-12 aussi, cette exclusion passe donc par
  `allOf` : les voisins directs de `$ref` ne sont permis que sans exclusion de `null` (ligne du tableau
  des dialectes).
- Un `RefSchema` `nullable` garde la forme `anyOf` du tableau ci-dessus ; une référence dont la cible
  refuse déjà `null` reste un `$ref` nu.

## Métadonnées

| Métadonnée | Écriture |
|---|---|
| titre | `title` |
| description | `description` |
| description formatée | `markdownDescription` ; si aucune description texte n'est fournie, `description` reçoit aussi le texte formaté |
| défaut | `default` |
| exemples | `examples` (liste, absente si vide) |
| obsolète | voir tableau des dialectes ; message par défaut `Deprecated.` |
| extensions | recopiées après les mots-clés standard, dans l'ordre d'ajout |

## Définitions

- Toutes les définitions nommées, dans leur ordre de déclaration, puis les définitions extraites
  automatiquement, dans l'ordre de première rencontre (règles et nommage : [research.md](../research.md) R9).
- Une définition nommée est toujours écrite, même utilisée une fois ou jamais.
- Une même instance de forme anonyme rencontrée au moins deux fois est extraite ; deux instances égales
  mais distinctes restent en ligne.

## Ordre des mots-clés (déterminisme)

Dans chaque objet de schéma, les mots-clés présents apparaissent dans cet ordre :

```text
$schema, $id,                                   (racine seulement)
$ref,                                           (2020-12, référence avec voisins)
title, description, markdownDescription, deprecated, deprecationMessage,
type, enum, format, pattern, minLength, maxLength,
minimum, exclusiveMinimum, maximum, exclusiveMaximum, multipleOf,
properties, additionalProperties, minProperties, maxProperties,
prefixItems, items, additionalItems, minItems, maxItems, uniqueItems,
allOf, anyOf, not,
default, examples,
<extensions dans l'ordre d'ajout>,
definitions | $defs                             (racine seulement)
```

Les propriétés suivent l'ordre du modèle ; les valeurs (défauts, exemples, extensions) gardent l'ordre
d'itération qu'elles avaient à la construction du modèle.

### Mots-clés réservés

Un nom d'extension ne peut être ni un mot-clé de la liste ci-dessus, ni commencer par `$`.

## Texte JSON

- Indentation de 2 espaces ; `"clé": valeur` ; une entrée par ligne ; `{}` et `[]` vides sur une ligne ;
  fins de ligne `\n` ; saut de ligne final.
- Échappement des textes : `\"`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, autres U+0000-U+001F et surrogates
  isolés en `\u00xx` / `\uxxxx` (hexadécimal minuscule) ; tout le reste tel quel (UTF-8 attendu à
  l'écriture du fichier).
- Nombres, selon la valeur : une valeur entière est écrite en chiffres, sans exposant ni `.0`
  (`9223372036854775807`, `25565`). Une valeur non entière est écrite sans zéros finaux, en notation
  décimale si son exposant décimal est dans [-6, 21], sinon en notation scientifique (`1.5E+300`).

## Arbre générique (`toTree`)

Même structure que le texte : `Map<String, Object>` non modifiables (ordre ci-dessus), `List`, `String`,
`Boolean`, nombres entiers en `Long` (ou `BigInteger` au-delà de 64 bits), non entiers en `BigDecimal`.
Écrire cet arbre avec l'écrivain texte redonne exactement `toJson`.

## Exemple (draft-07)

Modèle de l'exemple de [java-api.md](java-api.md#exemple-dusage-non-normatif) :

```json
{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "type": "object",
  "properties": {
    "servers": {
      "type": "array",
      "items": {
        "$ref": "#/definitions/Server"
      }
    },
    "$schema": true
  },
  "additionalProperties": false,
  "definitions": {
    "Server": {
      "type": "object",
      "properties": {
        "host": {
          "description": "Host name",
          "type": "string",
          "minLength": 1
        },
        "port": {
          "type": "integer",
          "minimum": 1,
          "maximum": 65535,
          "default": 25565
        }
      },
      "additionalProperties": false
    }
  }
}
```

En 2020-12, seules changent la valeur de `$schema`, la clé `$defs` et la référence `#/$defs/Server`.
