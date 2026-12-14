# Research: Modèle de schéma, écriture JSON Schema et validation

Chaque entrée : décision, justification, alternatives écartées. Aucune clarification ne reste ouverte
dans le Technical Context du [plan](plan.md).

## R1. Organisation du build

- **Décision** : remplacer `ntschema-build` par deux plugins de convention : `ntschema-java`
  (java-library, Spotless Java, jacoco, publication, JUnit) et `ntschema-kotlin` (applique
  `ntschema-java` + `kotlin("jvm")`, `explicitApi()`, ktlint). Shadow reste dans `buildSrc` et au
  catalogue : seule la convention `ntschema-application` l'applique, aucune bibliothèque, donc aucun
  fat JAR. `modules/core` passe en Java pur ; `modules/kotlin` est créé.
- **Justification** : la constitution impose un core Java sans runtime Kotlin, Kotlin seulement là où il
  y a du Kotlin, et pas de fat JAR. Un seul plugin paramétré par des drapeaux serait plus opaque que deux
  conventions composées. C'est le même découpage que `ntconfig-build` / `ntconfig-kotlin` dans NTConfig.
- **Alternatives** : garder `ntschema-build` et désactiver Kotlin par module (fragile, le plugin
  Kotlin s'applique avant la configuration du module) ; plugins binaires dans un `build-logic` inclus
  (inutile pour deux conventions).

## R2. Validateur de référence (tests uniquement)

- **Décision** : `com.networknt:json-schema-validator`, ligne 3.x (Java 17+, Jackson 3), en
  `testImplementation`, avec l'assertion de `format` activée par configuration.
- **Justification** :
  - il gère draft-07 **et** 2020-12 dans une même bibliothèque, ce que demandent SC-001 et US3 sc. 3 ;
  - c'est l'implémentation Java la plus utilisée, et elle est suivie par Bowtie (conformité au
    JSON-Schema-Test-Suite publiée par dialecte) ;
  - `format` est une annotation par défaut en 2020-12 : networknt permet de l'activer en assertion, ce
    qui est nécessaire pour comparer nos verdicts « format invalide » ;
  - ses dépendances (Jackson 3) restent en test et ne touchent pas le classpath d'exécution
    (constitution I, vérifié par `verifyNoRuntimeDependencies`).
- **Alternatives** :
  - `dev.harrel:json-schema` : très bonne conformité Bowtie et léger, mais adoption plus faible ; c'est
    le repli si networknt diverge du JSON-Schema-Test-Suite sur un cas utile (on garde l'adaptateur de
    test derrière une petite interface `ReferenceValidator` pour pouvoir changer) ;
  - everit `org.everit.json.schema` : draft-07 maximum, pas de 2020-12 ;
  - Justify (leadpony) : pas de 2020-12, projet peu actif ;
  - `erosb/json-sKema` : 2020-12 seulement, en Kotlin.

## R3. Méta-schémas officiels et jeux de tests

- **Décision** : copier dans `modules/core/src/test/resources/metaschemas/` les méta-schémas officiels
  (`http://json-schema.org/draft-07/schema`, `https://json-schema.org/draft/2020-12/schema` et ses
  vocabulaires `meta/*`), avec leur URL d'origine et leur licence en en-tête de dossier. Le chargeur de
  networknt fait correspondre ces URI aux fichiers locaux. Copier aussi les fichiers
  `optional/format/{date,time,date-time,uri,email,uuid}.json` du JSON-Schema-Test-Suite (draft7 et
  draft2020-12) pour tester nos vérifications de format, et `optional/ecmascript-regex.json` de chaque
  dialecte, qui fait référence pour la sémantique des motifs (R8) ; il est lu par `PatternsTest` (T022).
- **Justification** : tests hors ligne et reproductibles ; la validation contre le méta-schéma ne dépend
  pas de la copie interne d'un outil tiers ; le test suite officiel sert d'arbitre si networknt et nous
  divergeons sur un format.
- **Alternatives** : méta-schémas embarqués par networknt (copie non contrôlée) ; téléchargement à
  l'exécution des tests (réseau, non reproductible).

## R4. Style d'API du core (contrat)

- **Décision** : `sealed interface Schema` permettant des classes `final` immuables (une par forme),
  construites par des builders mutables (`Schemas.string()...build()`), avec `toBuilder()`. Pas de
  `record` dans l'API publique. Les getters renvoient `Optional`/`OptionalInt` pour les valeurs
  facultatives, et des collections non modifiables.
- **Justification** : un record public fige ses composants (constructeur canonique, déconstruction) ;
  ajouter une métadonnée casserait les intégrateurs, contre le principe III. Les classes finales à
  constructeur privé permettent d'ajouter des accesseurs et des méthodes de builder sans rupture.
  `sealed` permet le filtrage par motif côté écrivain, validateur et NTConfig ; la liste des formes est
  fermée par FR-001 (en ajouter une sera une rupture `!`).
- **Alternatives** : records (rupture à chaque ajout) ; interface non scellée (perd l'exhaustivité,
  ouvre des formes que l'écrivain ne sait pas écrire) ; une seule classe « nœud » à propriétés
  facultatives (contraintes incohérentes possibles, comme `minLength` sur un entier).

## R5. Écriture JSON sans dépendance

- **Décision** : l'écrivain construit d'abord l'arbre générique (`Map`/`List`/scalaires, ordre
  déterministe), puis le sérialise avec un écrivain texte interne. Une seule implémentation sert les deux
  sorties de FR-012. Règles du texte :
  - indentation de 2 espaces, `": "` entre clé et valeur, retour à la ligne `\n` partout, saut de ligne
    final ; `{}` et `[]` vides sur une ligne ;
  - échappement RFC 8259 : `"` → `\"`, `\` → `\\`, `\b \f \n \r \t` en forme courte, autres caractères
    U+0000-U+001F en `\u00XX` (hexadécimal minuscule), surrogates isolés en `\uXXXX` ; tout le reste
    (non-ASCII, paires de surrogates, `/`, U+007F, U+2028/2029) écrit tel quel ; le texte produit est
    destiné à un encodage UTF-8 ;
  - nombres : voir R6 ; `NaN` et les infinis sont refusés dès la construction du modèle.
- **Justification** : un seul chemin de code garantit que le texte et l'arbre ne divergent pas. Les
  règles d'échappement minimales et fixes donnent un texte lisible et déterministe.
- **Alternatives** : construire le texte directement depuis le modèle (deux chemins à garder
  cohérents) ; tout échapper en `\uXXXX` hors ASCII (illisible dans l'éditeur) ; écrivain configurable
  (inutile, le déterminisme prime).

## R6. Nombres : représentation exacte et classification

- **Décision** :
  - les bornes, `multipleOf` et les comparaisons sont en `BigDecimal` (exact au-delà de 64 bits) ; un
    `Double` est converti par `BigDecimal.valueOf` (représentation décimale la plus courte, celle qu'un
    analyseur JSON a lue), un `Float` par `new BigDecimal(Float.toString(f))` : l'élargissement en
    `double` donnerait `0.30000001192092896` pour `0.3f` et `multipleOf(0.1)` le refuserait à tort ;
  - écriture, selon la **valeur** et non le type Java : une valeur entière (y compris `25565.0` ou
    `BigDecimal("1E+3")`) est écrite en entier plein (`9223372036854775807`, `1000`, jamais
    `9.223372036854776E18` ni `1E+3`) ; une valeur non entière est écrite après `stripTrailingZeros()`,
    avec `toPlainString()` si son exposant décimal est dans [-6, 21], sinon en notation scientifique
    `1.5E+300` (syntaxe JSON valide). Les bornes d'une forme entière sont stockées en `BigInteger`,
    celles d'une forme décimale en `BigDecimal` ;
  - données validées : sont des nombres `Byte`, `Short`, `Integer`, `Long`, `BigInteger` (entiers) et
    `Float`, `Double`, `BigDecimal` (décimaux finis). Un `NaN` ou un infini (`Float` ou `Double`) est
    classé « type incorrect » **avant** toute conversion en `BigDecimal` et n'est donc jamais converti
    (`BigDecimal.valueOf` lèverait `NumberFormatException`) ; il en va de même de toute autre
    sous-classe de `Number` ;
  - forme entière : une valeur décimale à partie fractionnaire nulle donne `decimal-for-integer`
    (avertissement), puis les autres contraintes sont vérifiées sur sa valeur ; une partie fractionnaire
    non nulle donne `wrong-type`.
- **Justification** : exigences FR-004 et edge cases ; la distinction entier/décimal dépend du type Java
  produit par le lecteur (night-config lit `25565.0` en `Double`), et c'est exactement ce que la spec veut
  signaler. JSON Schema (draft-06+) considère `25565.0` comme un entier, d'où l'avertissement qui ne
  change pas le verdict (cohérent avec SC-002).
- **Alternatives** : `double` partout (perte au-delà de 2^53) ; refus des décimaux entiers (contraire à
  la spec) ; accepter tout `Number` via `toString()` (types exotiques imprévisibles).

## R7. Formats de texte

- **Décision** : `StringFormat` = `DATE`, `TIME`, `DATE_TIME`, `URI`, `EMAIL`, `UUID`, `LOCAL_DATE_TIME`,
  `LOCAL_TIME`.
  - Les six premiers sont écrits `"format": "<nom>"` et vérifiés strictement : `date` = RFC 3339
    full-date avec contrôle calendaire (années bissextiles) ; `time` = RFC 3339 full-time avec décalage
    obligatoire (`T` et `Z` insensibles à la casse, seconde intercalaire 60 admise seulement si elle tombe
    à 23:59:60 UTC) ; `date-time` = les deux ; `uri` = RFC 3986 URI absolue (schéma obligatoire) ;
    `email` = RFC 5321 Mailbox (partie locale point-atom ou chaîne entre guillemets, domaine ou littéral
    IP) ; `uuid` = RFC 4122, forme 8-4-4-4-12 hexadécimale insensible à la casse. Le
    JSON-Schema-Test-Suite (R3) sert de référence de tests ; en cas de divergence avec networknt, il
    tranche et la divergence est exclue de SC-002 avec un commentaire.
  - `LOCAL_DATE_TIME` et `LOCAL_TIME` sont écrits sous forme de `pattern` (pas de `format`) et validés
    par ce même motif (FR-009), catégorie `invalid-format` :
    - date-heure locale : `^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])T([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9](\.[0-9]{1,9})?)?$`
    - heure locale : `^([01][0-9]|2[0-3]):[0-5][0-9](:[0-5][0-9](\.[0-9]{1,9})?)?$`
    - secondes et fraction facultatives, parce que `LocalDateTime.toString()` omet les secondes nulles ;
      jusqu'à 9 chiffres de fraction (nanosecondes Java) ; `[0-9]` plutôt que `\d` pour avoir la même
      sémantique en ECMA-262 et en `java.util.regex` ;
    - fin de texte stricte : avec la traduction de `$` de R8, `2026-01-01T10:00\n` et `10:00\n` sont
      refusés (un saut de ligne final ne passe pas, comme dans un éditeur).
  - Une forme ne peut pas cumuler un format local et un `pattern` explicite (refusé à la construction) :
    un seul `pattern` est écrit.
- **Justification** : la clarification Q3 ; les éditeurs et les validateurs tiers ignorent les formats
  inconnus, donc seul un motif donne le même verdict partout.
- **Alternatives** : formats maison (`local-date-time`), ignorés par les éditeurs ; `allOf` de deux
  motifs pour autoriser le cumul (complexité sans besoin identifié).

## R8. Motifs (`pattern`)

- **Décision** : un motif est interprété comme une expression régulière **ECMA-262 avec le drapeau
  `u`**, comme le font ajv et le JSON-Schema-Test-Suite ; le core le compile ensuite avec
  `java.util.regex.Pattern`, en recherchant sans ancrage (`find()`). Le schéma écrit garde toujours le
  motif d'origine ; avant compilation, un contrôle par liste blanche, puis une traduction :
  - **liste blanche** : seules les constructions ci-dessous sont acceptées ; toute autre est refusée à
    la construction (`InvalidSchemaException` à l'emplacement du motif, message nommant la
    construction). Règle générale : quand un sens commun n'est pas démontré, la construction est
    refusée.
    - hors classe : les littéraux, sauf les caractères de syntaxe (`^ $ \ . * + ? ( ) [ ] { } |`), qui
      s'écrivent échappés ; `/` n'en est pas un : un `/` nu est un littéral (`^https?://x` est accepté) ;
      les échappements `\d`, `\D`, `\w`, `\W`, `\s`, `\S`, `\t`, `\n`, `\r`, `\f`, `\xHH`, `\uHHHH`,
      `\u{…}` ; et les échappements d'identité des caractères de syntaxe et de `/` (`\$` est un `$`
      littéral, `\/` une barre oblique). Sont acceptées en outre les assertions `^` et `$`, `\b` et
      `\B` (traduites plus bas), le joker `.` et l'alternance `|` ;
    - dans une classe : les mêmes échappements, plus `\-` ; les assertions `\b` et `\B` n'y sont pas
      admises (elles y valent un caractère en ECMA-262) ; les plages (`a-z`) ; la négation `[^…]`.
      Tout autre caractère y est littéral : seuls `\`, `]` et `[` doivent être échappés, `-` y est
      l'opérateur de plage et `^` la négation en tête de classe. `&&` est refusé. `[(.$^]` est
      accepté ;
    - groupes : `(…)`, `(?:…)`, `(?=…)`, `(?!…)`, `(?<=…)`, `(?<!…)`, `(?<name>…)` ;
    - quantificateurs : `*`, `+`, `?`, `{n}`, `{n,}`, `{n,m}` et leurs formes paresseuses (`*?`, `+?`,
      `??`, `{n,m}?`) ; un quantificateur suit un atome (littéral, échappement, classe, groupe), jamais
      une assertion (`^`, `$`, `\b`, `\B`, lookahead, lookbehind) ni un autre quantificateur, le `?`
      paresseux excepté.
  - **refus explicites**, qui doublent ce que la liste blanche écarte déjà : `]` ou `}` non échappé
    hors classe ; `]` juste après `[` ou `[^`, donc `[]` et `[^]` (classe vide et tout caractère en
    ECMA-262), refusés **par choix** — Java les refuse de toute façon ; une plage dont une borne est une
    classe abrégée (`[\w-a]`) ; les références arrière `\1`…`\9` et `\k<name>` (décision : refusées,
    parce qu'un groupe non participé vaut la chaîne vide en ECMA-262 et fait échouer Java) ; `\cX`
    (refusé par choix) ; `\p{…}` et `\P{…}` (`\p{L}` est valide et quasi identique dans les deux
    moteurs : refusés **par choix**) ; les drapeaux en ligne, dont `(?i)`, `(?x)` et `(?i:…)` (valides
    en ES2025, refusés **par choix**) ; `\N{…}`, `\b{g}`, les échappements octaux (`\01`) et `\0` (NUL
    en ECMA-262, refusé **par choix**) ; `\A`, `\z`, `\Z`, `\G` ; les quantificateurs possessifs (`*+`,
    `{n,m}+`) et les groupes atomiques (`(?>…)`) ; `\Q…\E` ; l'intersection et les classes imbriquées
    (`[a-z&&[^e]]`, `[a[b]]`) ; `\h`, `\H`, `\v`, `\V`, `\R`, `\X`, `\e`, `\a` ; `\x{…}`.
  - **traduction** des constructions communes dont le sens diffère : `$` et `.` non échappés et hors
    classe. `$` devient la fin de texte stricte (`\z` en Java, soit `(?![\s\S])`) ; `.` devient
    `[^\n\r\u2028\u2029]` (le `.` de Java exclut aussi U+0085, ECMA-262 non) ; `\$`, `[$]` et `[.]`
    restent des littéraux. `\s` et `\S` deviennent l'ensemble WhiteSpace + LineTerminator d'ECMA-262
    et son complément, **y compris dans une classe** (la forme de classe imbriquée est correcte sur
    JDK 21, `[^…]` compris) : `\t`, `\n`, `\u000B`, `\f`, `\r`, espace, `\u00A0`, `\u1680`,
    `\u2000`–`\u200A`, `\u2028`, `\u2029`, `\u202F`, `\u205F`, `\u3000`, `\uFEFF` ; `\u{…}` devient
    `\x{…}`. `\b` et `\B` deviennent les assertions construites sur le `\w` d'ECMA-262 (`[A-Za-z0-9_]`,
    qui est aussi celui de Java par défaut) : `\b` → `(?:(?<=\w)(?!\w)|(?<!\w)(?=\w))`, `\B` →
    `(?:(?<=\w)(?=\w)|(?<!\w)(?!\w))`. Java traite en effet une marque combinante comme la suite du
    mot : `\bcafe\b` ne reconnaît pas `cafe` suivi de U+0301 alors qu'ECMA-262 le reconnaît, et `e\B`
    reconnaît `e` suivi de U+0301 alors qu'ECMA-262 ne le reconnaît pas. `^` sans multiligne et `\w`
    ont le même sens des deux côtés.
  - Un lookbehind est accepté si `java.util.regex` le compile : le verdict est alors le même que
    celui d'ECMA-262 tant que le motif ne porte pas de référence arrière, et celles-ci sont refusées.
  - Les longueurs de texte sont comptées en points de code (`codePointCount`), comme JSON Schema, et
    non en unités UTF-16.
- **Justification** : la section « Regular Expressions » de JSON Schema (draft-07 comme 2020-12)
  demande des motifs ECMA-262 valides, et les éditeurs (VS Code, yaml-language-server, ajv) les
  évaluent avec un moteur JavaScript. Deux divergences suffisent à séparer l'éditeur du serveur :
  `\A` et `\z` (acceptés par Java, `SyntaxError` en ECMA-262 avec `u` ; sans `u`, `\Afoo\z` se lirait
  « Afooz ») et `$` (Java accepte `10:00\n` pour `^…$`, ECMA-262 non). Zéro dépendance ; networknt
  compile aussi par le moteur du JDK et réécrit les ancres `$`, donc il s'accorde sur `$` mais diverge
  encore sur `.` (U+0085) et `\s` (U+00A0, U+FEFF) : les jeux de données de T050 évitent ces
  caractères dans les cas de motif, ou la divergence est listée en exclusion de SC-002.
- **Alternatives** : garder Java comme référence et documenter la divergence (refusé : l'éditeur
  contredirait le serveur sur des motifs qu'il accepte) ; moteur ECMA-262 embarqué (refusé :
  dépendance ou gros code dans un core sans dépendance d'exécution).

## R9. Définitions et références

- **Décision** :
  - `SchemaDocument` = racine + définitions nommées ordonnées (ordre de déclaration). Noms explicites
    limités à `[A-Za-z0-9._-]+` (pas d'échappement JSON Pointer ni d'encodage d'URI à gérer, sûr pour
    tous les éditeurs).
  - Toute définition nommée est écrite (même utilisée une seule fois, même jamais référencée), puis
    référencée à chaque usage (Q4).
  - Extraction automatique : une même **instance** de forme anonyme (identité Java) rencontrée au moins
    deux fois pendant le parcours de l'écrivain (racine d'abord, puis définitions dans l'ordre, propriétés
    dans l'ordre du modèle) est écrite en définition. Nom généré = chemin de sa première occurrence dans
    le modèle, segments joints par `.` (`servers.items`, `Server.properties.tags`), caractères hors
    `[A-Za-z0-9._-]` remplacés par `_`, suffixe `-2`, `-3`… en cas de collision avec un nom existant.
    Les définitions générées sont écrites après les définitions nommées, dans l'ordre de première
    rencontre. Deux instances distinctes mais égales restent écrites en ligne.
  - Références : `#/definitions/<nom>` (draft-07), `#/$defs/<nom>` (2020-12).
  - En draft-07, un `$ref` ne peut pas avoir de mots-clés voisins (ils sont ignorés). Une référence qui
    porte des métadonnées propres à l'usage (description, défaut…) ou qui accepte `null` est donc
    écrite `{"description": …, "allOf": [{"$ref": …}]}`, ou `anyOf: [{"$ref": …}, {"type": "null"}]`
    pour `null`. En 2020-12, les voisins sont permis tant qu'il n'y a pas d'exclusion de `null` :
    `{"$ref": …, "description": …}`, `null` passe par `anyOf` dans les deux dialectes. Une racine qui
    est une référence suit la même règle.
  - Une définition **accepte `null`** si elle est `nullable()`, ou si c'est un `NullSchema` ou un
    `AnySchema`.
  - Une référence non `nullable` dont la définition cible accepte `null` exclut `null` à la référence,
    dans les deux dialectes : `{"description": …, "allOf": [{"$ref": …}, {"not": {"type": "null"}}]}`.
    Un `$ref` nu accepterait `null`, alors que le validateur rapporte `missing-value` pour une valeur
    non `nullable` (FR-023), y compris quand la cible est un `AnySchema` ; l'écrivain exclut `null` de
    la même manière. L'item `{"not": {"type": "null"}}` rejoint l'`allOf` qui porte déjà les voisins,
    au lieu d'imbriquer un `allOf` dans un autre ; les métadonnées restent à côté de `allOf`. Une
    référence `nullable` garde la forme `anyOf` ci-dessus.
  - Construction du document : toute référence vers une définition inexistante est refusée ; un cycle de
    références qui ne traverse aucun conteneur (objet, liste, tuple, dictionnaire), comme `A = ref(B)` et
    `B = ref(A)`, est refusé (il ferait boucler la validation sans consommer de donnée).
- **Justification** : clarification Q4 ; noms déterministes et lisibles dérivés de la structure, stables
  tant que la première occurrence ne bouge pas ; la règle `allOf` est la manière standard de garder la
  documentation d'usage en draft-07 et VS Code fusionne `allOf` pour le survol.
- **Alternatives** : noms séquentiels `shape1` (instables et illisibles) ; égalité structurelle (écartée
  par Q4) ; voisins de `$ref` en draft-07 (ignorés par les validateurs conformes).

## R10. Chemins (JSONPath RFC 9535)

- **Décision** : `Path` immuable, liste chaînée persistante de `PathSegment` (`Key(String)` /
  `Index(int)`), donc créer un enfant coûte O(1). Rendus :
  - `toString()` : racine `$` ; index `[n]` ; clé en forme pointée `.nom` si `nom` respecte
    `member-name-shorthand` de RFC 9535 (premier caractère `A-Z a-z _` ou ≥ U+0080 hors surrogates,
    suivants idem ou `0-9`), sinon `['…']` ;
  - `toNormalizedPath()` : crochets partout (`$['servers'][2]['port']`), forme normalisée RFC 9535 ;
  - échappement dans `'…'` (RFC 9535, chemins normalisés) : `\'`, `\\`, `\b \f \n \r \t`, autres
    caractères de contrôle en `\u00xx` minuscule, le reste tel quel.
- **Justification** : clarification Q5 ; une seule notation standard, que les outils JSONPath
  comprennent, sans ambiguïté entre clé pointée et imbrication.
- **Alternatives** : notation maison sans `$` (non standard) ; JSON Pointer (index et clé numérique
  confondus).

## R11. Parcours de validation, cycles et profondeur

- **Décision** : parcours en profondeur **itératif** (pile explicite), dans l'ordre de la donnée (ordre
  d'itération des `Map`, ordre des listes). Pour chaque valeur : nul → type → contraintes dans un ordre
  fixe (format, motif, longueur, bornes, multiple, énumération, taille, doublons, clés) → enfants. Après
  `wrong-type` ou `missing-value`, les contraintes de cette valeur sont sautées (pas de cascade).
  Données cycliques : un ensemble d'identité des conteneurs présents sur le chemin courant ; un conteneur
  rencontré à nouveau donne une anomalie `cyclic-value` (erreur) et n'est pas parcouru. L'égalité JSON
  (énumérations, doublons) est aussi itérative. Le modèle validé est préparé une fois (`Validator.of`) et
  réutilisable entre threads.
- **Justification** : FR-020/FR-028 (jamais d'exception, y compris `StackOverflowError` sur une donnée
  très profonde) ; ordre du rapport stable (FR-021).
- **Alternatives** : récursion avec limite de profondeur (nouvelle catégorie, et une limite arbitraire) ;
  rapport par ordre du modèle (ne suit pas la donnée, contraire à FR-021).

## R12. Catégories, gravités et messages

- **Décision** : `Category` = classe finale (code texte + gravité par défaut), égalité par code. Codes
  core sans préfixe (`unknown-key`, …, voir [report-format.md](contracts/report-format.md)) ; codes
  d'intégrateur obligatoirement préfixés par un espace de noms `xxx:` (`ntconfig:precision-loss`), ce qui
  évite toute collision avec une future catégorie core. `Severity` = énumération `ERROR`, `WARNING`.
  `ValidationOptions` remplace la gravité par catégorie (Q1). Messages en anglais ; pour `unknown-key` et
  `not-in-enum`, le message propose la valeur connue la plus proche (distance de Levenshtein ≤ 2, ou
  égalité sans tenir compte de la casse) ; c'est un texte, pas un champ du contrat.
- **Justification** : clarifications Q1 et Q2 ; NTConfig a besoin de la suggestion (spec 002 FR-043) et
  elle sert aussi aux tiers.
- **Alternatives** : énumération Java (écartée par Q2) ; suggestions laissées aux intégrateurs (chacun
  les réécrirait).

## R13. Formatage et outillage

- **Décision** : Spotless Java = `removeUnusedImports` + `cleanthat` + `palantirJavaFormat` +
  `formatAnnotations` ; ktlint pour Kotlin et `*.gradle.kts` ; tests inclus dans le formatage. JUnit 6
  (BOM) pour les deux modules ; `kotlin-test-junit5` en test dans le module Kotlin.
- **Justification** : la constitution exige « Cleanthat et formatage Java » alors que la configuration
  actuelle n'a aucun formateur Java. Palantir (4 espaces, 120 colonnes) est le plus proche du style
  Kotlin/ktlint du dépôt.
- **Alternatives** : google-java-format (2 espaces, détonne avec le reste) ; Eclipse JDT (configuration
  à maintenir).
