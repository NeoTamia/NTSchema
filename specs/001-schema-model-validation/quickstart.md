# Quickstart : vérifier la fonctionnalité de bout en bout

Guide de vérification, pas d'implémentation. Les noms de classes de test sont indicatifs ; `tasks.md`
les fixera.

## Prérequis

- JDK quelconque pour lancer Gradle ; le JDK 21 est provisionné par la toolchain (Foojay).
- Aucun accès réseau pendant les tests : méta-schémas et extraits du JSON-Schema-Test-Suite sont dans
  `modules/core/src/test/resources/`.

## 1. Build et intégrité

```bash
./gradlew spotlessApply
./gradlew build                        # compile, Spotless, tests, Javadoc, jacoco, verifyNoRuntimeDependencies
./gradlew :modules:core:dependencies --configuration runtimeClasspath
```

Attendu : build vert ; la dernière commande n'affiche **aucune** dépendance (SC-004, FR-030). Aucun
`*-all.jar` dans `modules/*/build/libs/` (pas de fat JAR). `modules/core` ne contient aucun fichier
`.kt`.

```bash
./gradlew :modules:core:generatePomFileForMavenJavaPublication -Ppublish   # si la publication est activée
```

Attendu : le POM de `ntschema-core` n'a pas de bloc `<dependencies>` ; celui de `ntschema-kotlin`
dépend de `ntschema-core` et de `kotlin-stdlib` (US5 sc. 2).

## 2. Scénarios par user story

| Story | Commande | Ce qui est vérifié |
|---|---|---|
| US1 écriture draft-07 | `./gradlew :modules:core:test --tests '*Writer*'` | sorties comparées aux fichiers `golden/*.draft-07.json` ; deux écritures identiques octet pour octet ; objet fermé + `allowExtra` ; dictionnaire ; `nullable` ; description formatée (`markdownDescription` + `description`) ; bornes `Long.MAX_VALUE` et au-delà écrites exactement ; échappement (guillemets, contrôles, hors BMP, surrogate isolé) |
| US1/US3 conformité | `./gradlew :modules:core:test --tests '*MetaSchema*'` | chaque golden et chaque schéma généré par les tests valide contre le méta-schéma officiel de son dialecte (SC-001) |
| US2 rapport | `./gradlew :modules:core:test --tests '*Validator*'` | `$.servers[2].port` / `wrong-type` / attendu `integer` / trouvé `"abc"` ; N anomalies → N entrées ; donnée conforme → rapport vide et succès ; énumération listant les valeurs ; `2026-13-01` → `invalid-format` ; `25565.0` → `decimal-for-integer` en `WARNING` et succès ; `$['a.b'].port` ; clé absente → rien ; `null` explicite → `missing-value` |
| US2 verdicts | `./gradlew :modules:core:test --tests '*ReferenceVerdict*'` | pour chaque fichier de `datasets/<cas>/{valid,invalid}/`, `isSuccess()` (gravités par défaut) == verdict de networknt sur le schéma écrit, dans les deux dialectes (SC-002, US3 sc. 3) |
| US2 options | `./gradlew :modules:core:test --tests '*ValidationOptions*' --tests '*ValidationReport*' --tests '*IntegratorReport*'` | `unknown-key` → `WARNING` donne un succès ; catégorie d'intégrateur `test:custom` ; `merge`, `prefixed`, `format()` |
| US3 2020-12 | `./gradlew :modules:core:test --tests '*Dialect*'` | `$defs`, `prefixItems`, `deprecated`, `$schema` 2020-12 ; aucun dialecte précisé → draft-07 |
| US4 définitions | `./gradlew :modules:core:test --tests '*Definitions*' --tests '*RecursiveValidation*'` | définition nommée utilisée 3 fois → 1 définition + 3 `$ref` ; nommée utilisée 1 fois → extraite ; instance anonyme réutilisée → extraite sous un nom déterministe ; instances égales distinctes → en ligne ; récursion : écriture et validation sur 50 niveaux avec chemins complets ; cycle de références sans conteneur refusé |
| Edge cases | `./gradlew :modules:core:test --tests '*EdgeCase*' --tests '*PatternsTest*' --tests '*ValidatorTest*' --tests '*SchemaConstructionRules*' --tests '*SchemaDocumentDefaults*' --tests '*SchemaDocumentTest*'` | motif invalide ou hors de la liste blanche de R8 (références arrière, drapeaux en ligne, quantificateur sur une assertion… refusés en nommant la construction), bornes inversées, défaut non conforme, référence inexistante → `InvalidSchemaException` avec emplacement ; traductions de `$`, `.`, `\s`, `\b` et `\B` (verdict d'ECMA-262, y compris devant une marque combinante) ; objet Java arbitraire → `wrong-type` `<classe>` ; `NaN` et infini → `wrong-type` `NaN` / `Infinity` ; liste qui se contient → `cyclic-value`, sans boucle ; donnée profonde de 100 000 niveaux → pas de `StackOverflowError` ; 10 000 anomalies → toutes rapportées |
| Formats | `./gradlew :modules:core:test --tests '*Format*'` | extraits `optional/format` du JSON-Schema-Test-Suite (draft7, 2020-12) ; motifs locaux (`2026-01-01T10:00` accepté, `2026-13-01T10:00:00` refusé, `2026-02-31T10:00:00` accepté, `2026-01-01T10:00\n` refusé) |
| SC-006 | `./gradlew :modules:core:performanceTest` | validation de 10 000 valeurs (après échauffement) < 100 ms, médiane de 5 mesures |
| US5 Kotlin | `./gradlew :modules:kotlin:test` | même `toJson` pour le DSL et l'API Java sur tous les cas de l'exemple et des golden US1 |

## 3. Essai manuel dans VS Code (facultatif)

1. Écrire le schéma de l'exemple ([contracts/json-schema-output.md](contracts/json-schema-output.md#exemple-draft-07))
   dans `example.schema.json`.
2. Créer `example.json` avec `"$schema": "./example.schema.json"` : l'autocomplétion propose `servers`,
   le survol de `host` affiche « Host name », une clé `prot` est soulignée.
3. Même essai en YAML avec l'extension Red Hat YAML (`# yaml-language-server: $schema=./example.schema.json`),
   en draft-07 puis en 2020-12.

## 4. Ce qui fait échouer la vérification

- Une dépendance apparaît dans `runtimeClasspath` du core, ou le POM du core en déclare une.
- Un golden change sans que le modèle ait changé (non-déterminisme).
- Un schéma écrit est refusé par son méta-schéma.
- Un verdict diffère de networknt sans exclusion documentée (cas de format tranché par le
  JSON-Schema-Test-Suite, voir [research.md](research.md) R7).
- Une exception sort de `Validator.validate`.
