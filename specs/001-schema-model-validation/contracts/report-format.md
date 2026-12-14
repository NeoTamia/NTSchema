# Contrat : format du rapport de validation

Partagé avec NTConfig (`002-config-validation`). Ce qui est contractuel : le chemin et ses rendus, les
codes et gravités par défaut des catégories, les champs `expected` et `found`, la règle de succès et la
forme d'une ligne de `format()`. Le texte des messages ne l'est pas.

## Anomalie

| Champ | Contenu |
|---|---|
| `path` | chemin de la valeur en cause (pour `unknown-key` : chemin de la clé inconnue elle-même) |
| `category` | code stable (tableau ci-dessous, ou catégorie d'intégrateur `espace:code`) |
| `severity` | `ERROR` ou `WARNING` : gravité par défaut de la catégorie, sauf remplacement par `ValidationOptions` |
| `expected` | texte lisible de ce qui était attendu |
| `found` | rendu de la valeur trouvée (voir « Rendu de la valeur trouvée ») |
| `message` | phrase en anglais, lisible seule ; peut contenir une suggestion |

Le rapport est en **succès** si et seulement s'il ne contient aucune anomalie `ERROR`. Un rapport ne
contenant que des avertissements est donc un succès.

## Catégories

Catégories core. Les constantes Java portent le nom indiqué dans `Category`.

| Code | Constante | Gravité par défaut | Quand | `expected` (exemple) | `found` (exemple) |
|---|---|---|---|---|---|
| `missing-value` | `MISSING_VALUE` | ERROR | valeur `null` présente pour une forme non `nullable` | `integer` | `null` |
| `unknown-key` | `UNKNOWN_KEY` | ERROR | clé non déclarée dans un objet fermé | `one of: host, port` | `"prot"` |
| `wrong-type` | `WRONG_TYPE` | ERROR | type JSON incorrect, type Java hors du modèle générique, `NaN` ou infini, décimal non entier pour un entier, clé de `Map` non textuelle | `integer` | `"abc"`, `<java.time.LocalDate>`, `NaN` |
| `out-of-range` | `OUT_OF_RANGE` | ERROR | borne numérique non respectée | `>= 1 and <= 65535` | `70000` |
| `not-multiple-of` | `NOT_MULTIPLE_OF` | ERROR | `multipleOf` non respecté | `multiple of 5` | `12` |
| `invalid-format` | `INVALID_FORMAT` | ERROR | format de texte non respecté (formats standard et locaux) | `date (RFC 3339 full-date)` | `"2026-13-01"` |
| `pattern-mismatch` | `PATTERN_MISMATCH` | ERROR | motif non respecté | `match for ^[a-z]+$` | `"Abc"` |
| `invalid-length` | `INVALID_LENGTH` | ERROR | longueur de texte (en points de code) hors limites | `length >= 1` | `""` |
| `invalid-size` | `INVALID_SIZE` | ERROR | taille de liste, de dictionnaire ou de tuple hors limites | `size <= 5` | `list (6 items)` |
| `duplicate` | `DUPLICATE` | ERROR | élément égal à un élément précédent dans un ensemble (rapporté sur le second) | `unique items` | `"a"` |
| `not-in-enum` | `NOT_IN_ENUM` | ERROR | valeur hors énumération | `one of: "easy", "normal", "hard"` | `"Hard"` |
| `decimal-for-integer` | `DECIMAL_FOR_INTEGER` | WARNING | décimal à partie fractionnaire nulle pour un entier | `integer` | `25565.0` |
| `cyclic-value` | `CYCLIC_VALUE` | ERROR | conteneur qui se contient lui-même (non parcouru une seconde fois) | `acyclic value` | `list (cycle to $.a)` |

Règles de gravité par défaut : `ERROR` pour toute anomalie qui rend la donnée invalide au sens de JSON
Schema pour le schéma écrit ; `WARNING` pour `decimal-for-integer`, que JSON Schema accepte. Avec les
gravités par défaut, `isSuccess()` donne donc le même verdict qu'un validateur JSON Schema tiers
(SC-002).

**Catégories d'intégrateur** : `Category.of("espace:code", gravité)`, code en `[a-z0-9-]+:[a-z0-9-]+`.
Exemples prévus par NTConfig : `ntconfig:precision-loss`, `ntconfig:number-as-text`,
`ntconfig:adapter`, `ntconfig:assertion`. Le core n'utilise jamais de `:` dans ses codes.

**Mode strict d'un intégrateur** (NTConfig) : options de gravité, par exemple normal =
`unknown-key → WARNING` ; strict = `decimal-for-integer → ERROR` plus ses propres catégories en `ERROR`.

## Ordre et non-cascade

- Ordre du rapport = ordre de parcours en profondeur de la donnée (ordre d'itération des objets, ordre
  des listes). Pour une même valeur : `missing-value` ou `wrong-type` (et rien d'autre pour cette valeur),
  sinon `decimal-for-integer`, puis format, motif, longueur, bornes, multiple, énumération, taille,
  doublons, puis les clés inconnues et les enfants dans l'ordre de la donnée.
- Toutes les anomalies indépendantes sont rapportées (pas d'arrêt à la première).
- Une clé absente ne produit jamais d'anomalie.

## Chemin

Rendu par défaut (`Path.toString()`) : expression JSONPath RFC 9535 qui désigne exactement la valeur.

- racine : `$`
- index : `[n]`
- clé : `.nom` si `nom` respecte `member-name-shorthand` (premier caractère `A-Z`, `a-z`, `_` ou un
  caractère ≥ U+0080 hors surrogates ; caractères suivants : les mêmes ou `0-9`), sinon `['nom']` ;
- échappement dans `'…'` : `\'`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, autres caractères U+0000-U+001F en
  `\u00xx` (hexadécimal minuscule) ; le reste tel quel.

Forme normalisée (`Path.toNormalizedPath()`) : chaque clé en `['…']`, chaque index en `[n]`.

| Donnée | `toString()` | `toNormalizedPath()` |
|---|---|---|
| racine | `$` | `$` |
| `servers` → 2 → `port` | `$.servers[2].port` | `$['servers'][2]['port']` |
| `view-distance` | `$['view-distance']` | `$['view-distance']` |
| `a.b` → `port` (une clé nommée `a.b`) | `$['a.b'].port` | `$['a.b']['port']` |
| `a` → `b` → `port` | `$.a.b.port` | `$['a']['b']['port']` |
| clé vide | `$['']` | `$['']` |
| `it's` | `$['it\'s']` | `$['it\'s']` |
| `_x1` → `é` | `$._x1.é` | `$['_x1']['é']` |
| `1st` | `$['1st']` | `$['1st']` |

## Rendu de la valeur trouvée (`found`)

`Anomaly.render(Object)`, déterministe :

| Valeur | Rendu |
|---|---|
| `null` | `null` |
| `Boolean` | `true` / `false` |
| entier (`Byte` … `BigInteger`) | chiffres décimaux (`9223372036854775807`) |
| `Float`, `Double` finis | `BigDecimal.valueOf(v).toString()` (`25565.0`, `1.0E+20`) pour un `Double` ; `new BigDecimal(Float.toString(v)).toString()` pour un `Float`, pour que `0.3f` donne `0.3` et non `0.30000001192092896` |
| `Float`, `Double` non finis | `NaN`, `Infinity`, `-Infinity` (la valeur est classée `wrong-type` avant toute conversion, jamais convertie en `BigDecimal`) |
| `BigDecimal` | `toString()` |
| `String` | littéral JSON entre guillemets, échappé comme la sortie JSON ; au-delà de 64 points de code, tronqué à 64 suivis de `…` avant le guillemet fermant |
| `Map` | `object (N entries)` |
| `List` | `list (N items)` |
| autre | `<nom.complet.de.la.Classe>` |

## Ligne de `format()`

Une ligne par anomalie, terminée par `\n`, dans l'ordre du rapport :

```text
<SEVERITY> <path> [<code>] <message>
```

Exemples :

```text
ERROR $.servers[2].port [wrong-type] Expected integer, found "abc".
WARNING $.port [decimal-for-integer] Expected integer, found 25565.0 (accepted as 25565).
ERROR $.prot [unknown-key] Unknown key "prot"; did you mean "port"?
ERROR $.difficulty [not-in-enum] Expected one of: "easy", "normal", "hard", found "Hard"; did you mean "hard"?
```

`ValidationReport.format()` d'un rapport vide renvoie une chaîne vide.
