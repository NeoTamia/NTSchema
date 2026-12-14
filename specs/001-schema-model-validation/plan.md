# Implementation Plan: Modèle de schéma, écriture JSON Schema et validation de données génériques

**Branch**: `spec/001-schema-model-validation` | **Date**: 2026-12-01 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-schema-model-validation/spec.md`

## Summary

NTSchema fournit trois choses, sans aucune dépendance d'exécution : un modèle de schéma immuable construit
par une API Java (builders), un écrivain JSON Schema (draft-07 par défaut, 2020-12) qui produit un texte
JSON déterministe ou un arbre générique, et un validateur de données génériques qui retourne un rapport
complet (chemin JSONPath, catégorie ouverte, gravité réglable, attendu, trouvé, message). Une surcouche
Kotlin (DSL) vit dans un module séparé.

Le travail commence par le build : aujourd'hui tout est Kotlin et chaque module produit un fat JAR. Le
plan remplace le plugin unique `ntschema-build` par deux conventions (`ntschema-java`, `ntschema-kotlin`),
passe `modules/core` en Java pur (`java-library`, sans Shadow), crée `modules/kotlin`, et met
`AGENTS.md` en cohérence avec la constitution.

Les tests s'appuient, en dépendance de test uniquement, sur `com.networknt:json-schema-validator` (ligne
3.x) comme validateur de référence, et sur les méta-schémas officiels et des extraits du
JSON-Schema-Test-Suite copiés dans les ressources de test (voir [research.md](research.md), R2-R3).

## Technical Context

**Language/Version**: Java 21 (core, via toolchain Gradle) ; Kotlin 2.4.x (module `kotlin` uniquement,
version du catalogue).

**Primary Dependencies**: aucune à l'exécution pour `core`. `kotlin` : `core` + `kotlin-stdlib` (déclarée
en `api`, visible dans le POM). Test : JUnit Jupiter (BOM JUnit), `com.networknt:json-schema-validator`
3.x (amène Jackson 3, test seulement).

**Storage**: N/A (bibliothèque ; la sortie est une `String`, un `Appendable` ou un arbre en mémoire).

**Testing**: JUnit Platform. Tests du core en Java (le plugin Kotlin n'est pas appliqué au core),
tests du module Kotlin en Kotlin. Fichiers de référence (golden), méta-schémas officiels, verdicts
comparés à networknt.

**Target Platform**: toute JVM 21+, y compris environnements Minecraft (Paper, Fabric, NeoForge) : pas
de réflexion, pas de `ServiceLoader`, pas de journalisation, pas de dépendance.

**Project Type**: bibliothèque multi-module (Gradle).

**Performance Goals**: validation de 10 000 valeurs < 100 ms (SC-006) ; écriture d'un schéma de quelques
centaines de nœuds en quelques millisecondes (non contractuel).

**Constraints**: zéro dépendance d'exécution (FR-030) ; sortie déterministe octet pour octet (FR-014) ;
aucune exception pour une donnée non conforme (FR-020), y compris donnée cyclique ou très profonde
(parcours itératif) ; bornes exactes au-delà de 64 bits (`BigDecimal`).

**Scale/Scope**: modèles de configuration de quelques dizaines à quelques centaines de clés ; ~12 types
de forme ; 2 dialectes ; ~13 catégories core.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principe / contrainte | Vérification dans ce plan | Statut |
|---|---|---|
| I. Zéro dépendance d'exécution dans le core | `core` applique `ntschema-java` (java-library, sans Kotlin ni Shadow) ; dépendances de test en `testImplementation` ; tâche `verifyNoRuntimeDependencies` dans `check` qui échoue si `runtimeClasspath` contient un module externe, et test du POM généré (US5 sc. 2). | ✅ |
| II. Java pour le core, Kotlin en surcouche | `core` en Java, API Java seulement. DSL dans `modules/kotlin`, qui ne fait que construire des objets du core. Plugin Kotlin appliqué par `ntschema-kotlin` au seul module `kotlin`. | ✅ |
| III. Contrat stable et partagé | Contrat dans [contracts/](contracts/). Modèle immuable (classes `final`, copies défensives). Pas de `record` public pour les entités qui peuvent évoluer (ajouter un composant casserait le constructeur canonique) ; seuls des marqueurs à composant unique et figé (`PathSegment.Key`, `ObjectSchema.Additional.Typed`…) en sont. Catégories ouvertes (ajout sans rupture). Anomalies et rapports constructibles et fusionnables par les intégrateurs. Règles de compatibilité dans [contracts/java-api.md](contracts/java-api.md#compatibilité). | ✅ |
| IV. Sortie conforme et déterministe | Chaque sortie de test validée contre le méta-schéma officiel de son dialecte (SC-001). Ordre des mots-clés fixe, ordre du modèle conservé, nombres normalisés, échappement fixe, `\n` partout. Validation sans exception, rapport complet. Aucune lecture d'annotation ni de classe. | ✅ |
| V. Tests d'abord | Chaque comportement démarre par un test rouge ; verdicts comparés à networknt sur tous les jeux de données (SC-002) ; régression par bug. | ✅ |
| Java 21 toolchain, multi-module, conventions dans `buildSrc` | Deux conventions dans `buildSrc`, toolchain 21. | ✅ |
| Spotless (Cleanthat + formatage Java, ktlint, LF) | `ntschema-java` : `removeUnusedImports`, `cleanthat`, `palantirJavaFormat`, `formatAnnotations`, LF. `ntschema-kotlin` ajoute ktlint. Tests inclus dans le formatage. | ✅ |
| `final` partout, Javadoc/KDoc sur toute API publique | `-Xdoclint:all` sur `javadoc` ; KDoc obligatoire via `explicitApi()` + revue. | ✅ |
| Dépendances dans `gradle/libs.versions.toml` | JUnit BOM, networknt, Jackson (si utilisé directement), Palantir via Spotless : tous au catalogue. Shadow reste au catalogue (convention `ntschema-application`). | ✅ |
| Pas de fat JAR pour les bibliothèques | Shadow reste dans `buildSrc`, appliqué par `ntschema-application` seulement : aucune bibliothèque ne l'applique ; `copyJars` copie le `jar` standard. | ✅ |
| `AGENTS.md` cohérent avec la constitution | Réécrit (stack Java + surcouche Kotlin, modules, conventions, tests). | ✅ (à faire en implémentation) |

Aucun écart : la section Complexity Tracking reste vide.

**Re-check post-design (Phase 1)** : les contrats ([contracts/](contracts/)) n'introduisent ni dépendance,
ni réflexion, ni `record` public ; le seul point sensible est le `sealed interface Schema` (ajouter un type
de forme casserait les `switch` exhaustifs des intégrateurs). Il est traité comme une rupture `!`, ce qui
est conforme au principe III (la liste des formes est fermée par FR-001). ✅

## Project Structure

### Documentation (this feature)

```text
specs/001-schema-model-validation/
├── spec.md
├── plan.md              # ce fichier
├── research.md          # Phase 0 : décisions techniques
├── data-model.md        # Phase 1 : entités, champs, règles de construction
├── quickstart.md        # Phase 1 : scénarios de vérification
├── contracts/
│   ├── java-api.md          # API publique du core (modèle, builders, écrivain, validateur, rapport)
│   ├── report-format.md     # format du rapport : chemin, catégories, gravités, rendus texte
│   ├── json-schema-output.md# correspondance modèle → mots-clés par dialecte, déterminisme
│   └── kotlin-dsl.md        # surface du DSL Kotlin
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, pas créé ici)
```

### Source Code (repository root)

```text
buildSrc/
├── build.gradle.kts                 # garde shadow (ntschema-application), kotlin-gradle-plugin, spotless
└── src/main/kotlin/
    ├── ntschema-java.gradle.kts     # java-library, jacoco, maven-publish, spotless (java), tests, publication
    └── ntschema-kotlin.gradle.kts   # applique ntschema-java + kotlin("jvm"), explicitApi, ktlint
                                     # (ntschema-build.gradle.kts supprimé)

modules/
├── core/                            # Java pur, artefact ntschema-core
│   ├── build.gradle.kts             # id("ntschema-java") + verifyNoRuntimeDependencies
│   └── src/
│       ├── main/java/re/neotamia/schema/
│       │   ├── Schema.java, Schemas.java, SchemaDocument.java, Metadata.java,
│       │   ├── StringSchema.java, IntegerSchema.java, NumberSchema.java, BooleanSchema.java,
│       │   ├── NullSchema.java, EnumSchema.java, ObjectSchema.java, ArraySchema.java,
│       │   ├── TupleSchema.java, MapSchema.java, AnySchema.java, RefSchema.java,
│       │   ├── StringFormat.java, InvalidSchemaException.java, package-info.java
│       │   ├── write/       Dialect, SchemaWriter, package-info
│       │   ├── validate/    Validator, ValidationOptions, ValidationReport, Anomaly, Category,
│       │   │                Severity, Path, PathSegment, package-info
│       │   └── internal/    JsonText (écriture + échappement), JsonValues (copie, égalité, nombres),
│       │                    TreeWriter, DefinitionPlanner, Traversal, Patterns, Formats,
│       │                    LocalPatterns, Suggestions (non API, documenté comme tel)
│       └── test/
│           ├── java/re/neotamia/schema/...      # tests unitaires, golden, méta-schéma, verdicts
│           └── resources/
│               ├── metaschemas/draft-07/schema.json
│               ├── metaschemas/2020-12/schema.json + meta/*.json
│               ├── test-suite/{draft7,draft2020-12}/optional/format/*.json  # extraits officiels
│               ├── test-suite/{draft7,draft2020-12}/optional/ecmascript-regex.json  # R8
│               ├── golden/<cas>.<dialecte>.json
│               └── datasets/<cas>/{valid,invalid}/*.json
└── kotlin/                          # Kotlin, artefact ntschema-kotlin
    ├── build.gradle.kts             # id("ntschema-kotlin") ; api(projects.modules.core) ; api(kotlin("stdlib"))
    └── src/
        ├── main/kotlin/re/neotamia/schema/kotlin/   # SchemaDsl.kt, Builders.kt, Extensions.kt
        └── test/kotlin/re/neotamia/schema/kotlin/   # équivalence DSL ↔ Java

AGENTS.md                            # réécrit
gradle/libs.versions.toml            # + junit-bom, networknt, (jackson), palantir ; shadow gardé
```

**Structure Decision** : deux modules de bibliothèque sous `modules/` (déjà inclus automatiquement par
`settings.gradle.kts`), deux plugins de convention dans `buildSrc`. Le paquet `internal` n'est pas une
API : il est documenté comme tel dans son `package-info` et exclu de la Javadoc publiée. Pas de
`module-info.java` (le manifeste porte `Automatic-Module-Name: re.neotamia.schema` et
`re.neotamia.schema.kotlin`).

## Build : étapes (à faire avant tout code de bibliothèque)

1. **Catalogue** : ajouter `junit = 6.x` (BOM `org.junit:junit-bom`), `junit-jupiter`,
   `junit-platform-launcher`, `networknt-json-schema-validator = 3.x` (dernière stable vérifiée au moment
   de l'implémentation, épinglée), `palantir-java-format` (si Spotless l'exige au catalogue) ; garder
   `shadow` (seule `ntschema-application` l'applique, aucune bibliothèque).
2. **`ntschema-java`** : reprend de `ntschema-build` les dépôts, le groupe, la version, le nom d'archive,
   jacoco, Spotless et la publication. Ajoute `java-library`, `toolchain 21`, `options.release = 21`,
   `-Xlint:all -Werror` pour `compileJava`, `-Xdoclint:all` pour `javadoc`, `withSourcesJar/withJavadocJar`,
   `Automatic-Module-Name`, `useJUnitPlatform()`, dépendances de test JUnit. Pas de Kotlin, pas de Shadow.
   `copyJars` copie `tasks.jar`. Groupe uniforme `re.neotamia.schema` pour tous les modules ; artefacts
   `ntschema-core`, `ntschema-kotlin`.
3. **`ntschema-kotlin`** : applique `ntschema-java`, puis `kotlin("jvm")`, `jvmToolchain(21)`,
   `explicitApi()`, ktlint ; `kotlin-test-junit5` en test. La stdlib est déclarée explicitement
   (`kotlin.stdlib.default.dependency=false` reste dans `gradle.properties`).
4. **`modules/core`** : `id("ntschema-java")`, supprime `Main.kt` et les dossiers `kotlin/`, crée
   `src/main/java` et `src/test/java`. Tâche `verifyNoRuntimeDependencies` (branchée sur `check`) :
   échoue si le graphe résolu de `runtimeClasspath` contient autre chose que le projet lui-même.
5. **`modules/kotlin`** : nouveau module, `id("ntschema-kotlin")`, `api(projects.modules.core)`,
   `api(kotlin("stdlib"))`.
6. **`AGENTS.md`** : stack Java 21 (core) + surcouche Kotlin (module `kotlin`), les deux conventions, la
   règle « Kotlin seulement dans les modules qui en contiennent », tests du core en Java, pas de fat
   JAR, dépendances de test uniquement pour le validateur de référence, renvoi à la constitution.
7. Vérification : `./gradlew spotlessApply build` vert sur un core vide (un test de fumée), et
   `./gradlew :modules:core:dependencies --configuration runtimeClasspath` vide.

## Ordre de réalisation (indicatif, détaillé par /speckit-tasks)

1. Build (ci-dessus).
2. Utilitaires internes testés seuls : `JsonText` (échappement, nombres), `JsonValues` (copie
   défensive, égalité JSON, classification des nombres), `Path` (rendus RFC 9535).
3. Modèle + builders + `SchemaDocument` (règles de construction de [data-model.md](data-model.md)).
4. Écrivain draft-07 (US1), golden + méta-schéma ; puis 2020-12 (US3) et extraction des définitions
   (US4).
5. Validateur + rapport (US2), verdicts comparés à networknt ; formats ; cycles ; options de gravité.
6. Performance (SC-006).
7. Module Kotlin (US5).

## Points ouverts

- **Specs NTConfig à aligner** (hors de ce dépôt, ne pas modifier ici) : les specs `001-editor-schema` et
  `002-config-validation` écrivent les chemins `servers[2].port` (désormais `$.servers[2].port`) ; la
  002 prévoit des catégories propres à NTConfig (perte de précision, nombre attendu/texte trouvé,
  adaptateur, assertion) qui deviennent des catégories d'intégrateur `ntconfig:*` ; le mode strict se
  règle par les options de gravité (`unknown-key`, `decimal-for-integer`). À reporter dans la feuille de
  route ou les specs NTConfig.
- **Date-heure locale sans secondes** : `LocalDateTime.toString()` omet les secondes nulles
  (`2026-01-01T10:00`). Les motifs locaux acceptent donc les secondes optionnelles (R7). À confirmer côté
  NTConfig selon le format réellement écrit par night-config.
- **Version exacte de networknt 3.x et de JUnit 6** : à épingler au moment de l'implémentation
  (vérifier la dernière stable et la compatibilité Java 21).
- **KDoc publiée** : le JAR Javadoc du module Kotlin sera vide sans Dokka ; ajouter Dokka plus tard si
  la publication l'exige (dépendance de build seulement).

## Complexity Tracking

Aucun écart à la constitution.
