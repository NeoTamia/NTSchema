---

description: "Task list: modèle de schéma, écriture JSON Schema et validation de données génériques"
---

# Tasks: Modèle de schéma, écriture JSON Schema et validation de données génériques

**Input**: documents de `specs/001-schema-model-validation/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Tests**: obligatoires. La constitution (principe V, non négociable) impose un test qui échoue avant
chaque comportement nouveau, et la comparaison des verdicts avec un validateur tiers de référence.

**Organization**: le build d'abord (Phase 1, « Build : étapes » du plan, adaptées à la synchronisation
du template), puis les fondations communes aux deux stories P1 (utilitaires internes, modèle,
builders, document, outillage de test : Phase 2), puis une phase par user story dans l'ordre des
priorités. Le contrôle des valeurs par défaut au `build()` du document (data-model `SchemaDocument`,
règle 3) a besoin du validateur : il est livré avec US2.

## Conventions (à lire avant toute tâche)

- **JDK** : un JDK 17 ou plus suffit pour lancer `./gradlew` (Gradle 9.9.4). Le démon tourne sur le
  JDK 21 décrit par `gradle/gradle-daemon-jvm.properties`, et les modules compilent avec la toolchain
  21 ; les deux sont provisionnés par Foojay. Ajouter `--console=plain` pour des journaux lisibles.
- **Cache de configuration** : il est activé (`gradle.properties`). Toute tâche Gradle écrite dans un
  script de module DOIT lire ses entrées par des `Provider` ou des propriétés de tâche, jamais
  `project` pendant l'exécution.
- **Fichiers du template** : les conventions de `buildSrc/src/main/kotlin/` et le
  `build.gradle.kts` racine viennent de `NeoTamia/kotlin-template` et sont partagés mot pour mot
  (« leave the convention scripts untouched », `buildSrc/src/main/kotlin/TemplateCoordinates.kt`) ;
  `gradle.properties` et `settings.gradle.kts` sont fusionnés à trois voies
  (`.github/template-sync.yml`). Ne pas les modifier : tout réglage propre à NTSchema va dans
  `modules/<module>/build.gradle.kts` (exclu de la synchronisation) ou dans
  `gradle/libs.versions.toml` (fusionné clé par clé). Voir l'écart E1.
- **Rouge / vert** : « Rouge attendu » donne une commande qui DOIT échouer avec le symptôme indiqué
  avant l'implémentation. « Fait quand » donne la commande qui DOIT réussir à la fin de la tâche. Une
  erreur de compilation due à un symbole absent compte comme rouge.
- **Fichiers de référence (golden)** : écrits **à la main** depuis
  [contracts/json-schema-output.md](contracts/json-schema-output.md) avant l'écrivain, jamais générés
  par le code qu'ils testent. La régénération (`-Dntschema.golden.update=true`, T012) ne sert qu'à
  voir un écart ; tout golden modifié est relu ligne à ligne dans le diff.
- **Style** : Java 21, 4 espaces, Palantir Java Format (Spotless). `final` partout où c'est possible.
  Code, Javadoc, KDoc et messages en anglais. Javadoc sur toute API publique, KDoc sur tout symbole
  public du module Kotlin (`explicitApi()`). La nullabilité est écrite dans la Javadoc (`@Nullable` au
  sens du contrat), sans bibliothèque d'annotations (constitution I). Aucun `record` public hors
  `ObjectSchema.Additional.*` et `PathSegment.*`. Lancer `./gradlew spotlessApply` avant chaque
  commit.
- **Chemins** : chaque tâche nomme ses fichiers par leur chemin complet depuis la racine du dépôt.
  Paquets :
  `re.neotamia.schema` (modèle), `re.neotamia.schema.write`, `re.neotamia.schema.validate`,
  `re.neotamia.schema.internal` (non API), `re.neotamia.schema.kotlin`.
- **Références** : « contrat X » renvoie à `contracts/X.md` ; « data-model.md `Entité.champ` »
  renvoie au champ de l'entité dans [data-model.md](data-model.md), source canonique des contraintes ;
  « R n » renvoie à [research.md](research.md).
- **Commits** : conventionnels, au point « Commit » indiqué, jamais sur un état rouge. Ne jamais
  pousser. Une rupture du contrat (`!`) n'a pas lieu d'être dans cette spec : tout est nouveau.

## Format: `[ID] [P?] [Story] Description`

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non terminée, et
  aucun risque de casser la compilation d'une autre tâche). Chaque module n'a qu'un source set de
  test : une classe de test qui ne compile pas bloque tous les `--tests` du module. Les tâches de
  code d'un même source set ne sont donc jamais `[P]` : elles s'enchaînent dans l'ordre des numéros,
  en paires strictes test → implémentation. `[P]` ne marque que des ressources, des documents ou un
  autre module.
- **[USn]** : user story de `spec.md`.

## Écarts relevés entre les documents

Constatés en préparant cette liste et tranchés à la relecture : aucun n'attend de décision. T010
reporte dans les documents source ceux qui y sont faux ou muets.

- **E1 — Build du plan contre synchronisation du template (PR #3, fusionnée).** Le plan remplace
  `ntschema-build` par deux conventions et y place JUnit 6, `-Xlint:all -Werror`, `-Xdoclint:all`,
  `Automatic-Module-Name`, un groupe uniforme, `api(kotlin("stdlib"))`, et retirait Shadow du catalogue
  et de `buildSrc`. La synchronisation est dans `main` (commit de squash `fd8d8ae`, T001) et apporte
  six conventions partagées mot pour mot avec le template (`ntschema-java`, `-kotlin`,
  `-kotlin-provided`, `-kotlin-tests`, `-application`, `-publish`) : BOM JUnit 5.14.5 en dur, groupe
  `re.neotamia.schema.core` pour `:modules:core`, stdlib en `implementation`, Shadow gardé pour
  `ntschema-application` (qu'aucune bibliothèque n'applique), publication opt-in. Décision :
  conventions du template inchangées, réglages NTSchema dans les scripts de module (T005, T008),
  Shadow conservé (aucun fat JAR pour les bibliothèques, constitution respectée) ; le plan et R1 le
  disent désormais comme ici.
- **E2 — Formatage des tests.** R13 et le plan incluent les tests dans Spotless ; `ntschema-java`
  les exclut (`targetExclude("**/src/test/**")`). Décision : `spotless { java { targetExclude() } }`
  et `spotless { kotlin { targetExclude() } }` dans les scripts de module ; `targetExclude(...)`
  remplace la valeur précédente (Spotless 8.x) (T005, T008).
- **E3 — Constitution.** « Contraintes techniques » citait le plugin `ntschema-build`, supprimé par la
  synchronisation. La constitution n'existe que dans cette branche (commit `184073f`) : l'amendement
  PATCH 1.0.1 y est déjà fait (commit `3e22d64`). Aucune tâche.
- **E4 — PR #3 et `main`.** #3 appliquait `ntschema-build`, supprimé, dans
  `modules/core/build.gradle.kts`, et `Main.kt` (Kotlin) aurait échoué à `checkNoKotlinInMain` sous
  `ntschema-java` : fusionnée seule, elle rendait `main` rouge, alors que les workflows tournent à
  chaque push vers `main`. #3 porte le correctif (commit `76c0d53`, `ntschema-kotlin` appliqué par
  `modules/core`) et elle est fusionnée dans `main` (commit de squash `fd8d8ae`), donc cette
  branche est basée sur ce `main` (T001). T004 et T005 passent `modules/core` en Java
  (`ntschema-java`), en remplacement de `ntschema-kotlin`.
- **E5 — Chemins du JSON-Schema-Test-Suite.** R3 cite `tests/draft7/optional/format/*.json` ; la
  branche `main` du dépôt a été réorganisée (`validation/tests/format-*.json`). L'ancienne
  organisation existe au tag `Test-JSON-Schema-Acceptance-1.041` (objet de tag annoté `5bef592…`,
  commit `245a45abc90190c0bff04d97e6d2b541b4bb9f12`), épinglé par T014. À ce tag,
  `draft7/optional/format/` n'a pas de `uuid.json`.
- **E6 — `uuid` en draft-07.** `uuid` n'est pas un format de draft-07 : un validateur draft-07 peut
  l'ignorer, alors que NTSchema le vérifie (R7). Décision : garder `format: "uuid"` dans les deux
  dialectes ; si networknt diverge en draft-07, exclure ce cas de la comparaison draft-07 seulement,
  avec un commentaire qui renvoie à E6 (T050).
- **E7 — Ordre du rapport.** R11 range les clés inconnues avant les enfants ; le
  [contrat report-format](contracts/report-format.md#ordre-et-non-cascade) et FR-021 les mêlent aux
  enfants dans l'ordre de la donnée. Décision : le contrat (T044) ; T010 corrige R11.
- **E8 — Écriture des grands nombres.** La règle (R6, json-schema-output « Texte JSON ») écrit toute
  valeur **entière** en chiffres, sans exposant ; l'exemple `1.5E+300` est pourtant une valeur
  entière. Décision : la règle ; `1.5E+300` s'écrit en 301 chiffres (T016) ; T010 corrige l'exemple.
- **E9 — Format de `InvalidSchemaException.location()`.** data-model ne donne qu'un exemple sous une
  définition (`definitions.Server.properties.port`). Décision : chemin dans le modèle, préfixé
  `definitions.<nom>.` sous une définition, sans préfixe à la racine : `properties.servers.items`
  pour l'exemple du contrat (T028, à l'identique) ; T010 l'écrit dans data-model.
- **E10 — Chemin d'une clé de `Map` non textuelle.** report-format la classe en `wrong-type` sans
  fixer son chemin (une clé non textuelle ne peut pas être un `PathSegment.Key`). Décision : le
  chemin du dictionnaire, testé par T046 et documenté dans la Javadoc de `Validator` (T047) ; T010 l'écrit dans
  report-format.
- **E11 — Obsolescence.** data-model décrit `Metadata.deprecation` (`Optional<String>`) ; le contrat
  java-api expose `deprecated()` et `deprecationMessage()`. Décision : le contrat (normatif) ;
  `deprecated()` sans message enregistre `Deprecated.` (json-schema-output « Métadonnées ») ; T010
  aligne data-model.
- **E12 — Mineurs.** L'arborescence du plan omet `SchemaBuilder.java` (exigé par le contrat
  java-api) : T025 le crée, T010 l'ajoute au plan. La commande POM de quickstart
  (`generatePomFileForMavenJavaPublication -Ppublish`) n'existe plus après la synchronisation :
  T068 la remplace. Les scénarios de US4 sont numérotés 1, 3, 4, 2 dans spec.md : T010 les
  renumérote ; les tâches les citent par leur contenu.

---

## Phase 1: Setup (build)

**Purpose** : la synchronisation du template intégrée, un core Java pur sans dépendance
d'exécution, un module Kotlin vide, `AGENTS.md` cohérent avec la constitution (déjà amendée, E3),
les documents source réconciliés (T010). Plan, « Build :
étapes » 1 à 7, et R1, R13.

- [X] T001 Baser la branche sur `main`, qui contient la synchronisation du template de la PR
  NeoTamia/NTSchema#3 (fusionnée au commit de squash `fd8d8ae`, écart E4), avant toute
  modification du build.
  1. `git fetch origin` ; la branche est déjà rebasée sur `origin/main` et poussée avec
     `git push --force-with-lease`.
  2. Aucun conflit attendu : la branche n'ajoute que `specs/`, `.specify/`, `.claude/` et `.agents/`.
  3. Relire `git show --stat fd8d8ae` : les chemins des tâches suivantes supposent cette
     organisation (six conventions dans `buildSrc/src/main/kotlin/`).

  **Fait quand** : `git merge-base --is-ancestor fd8d8ae HEAD`, c'est-à-dire que la base porte la
  synchronisation du template, et
  `test -f buildSrc/src/main/kotlin/ntschema-publish.gradle.kts && test ! -e buildSrc/src/main/kotlin/ntschema-build.gradle.kts`.
  État attendu : `./gradlew help` réussit (plus de `Plugin [id: 'ntschema-build'] was not found`,
  écart E4 réglé par `76c0d53`, fusionné dans `fd8d8ae`).
- [ ] T002 Vérifier l'environnement : `./gradlew --version` affiche `Gradle 9.9.4` et une ligne
  `Daemon JVM` qui exige Java 21 (`gradle/gradle-daemon-jvm.properties`). **Fait quand** : les deux valeurs sont constatées.
  Dépend de T001.
- [ ] T003 Compléter `gradle/libs.versions.toml` (plan, étape 1 ; R2, R13), en gardant les noms en
  camelCase des clés existantes et toutes les clés du template (dont `shadow`, écart E1) :
  - `[versions]` : `junit` = dernière 6.x stable, `networknt` = dernière 3.x stable, `jackson` = la
    version de Jackson 3 qu'amène cette version de networknt. Vérifier sur Maven Central au moment de
    la tâche (`curl -s https://repo1.maven.org/maven2/com/networknt/json-schema-validator/maven-metadata.xml`,
    idem pour `org/junit/junit-bom`). Versions vérifiées le 2026-12-13 : networknt `3.0.9`, JUnit
    `6.1.3`. S'il n'existe plus de
    3.x stable compatible Java 21, s'arrêter et le signaler.
  - `[libraries]` : `junitBom` (`org.junit:junit-bom`), `junitJupiter`
    (`org.junit.jupiter:junit-jupiter`, sans version), `junitPlatformLauncher`
    (`org.junit.platform:junit-platform-launcher`, sans version),
    `networkntJsonSchemaValidator` (`com.networknt:json-schema-validator`), `jacksonDatabind`
    (`tools.jackson.core:jackson-databind`, utilisé directement par les tests, T013).
  - Pas d'entrée Palantir : Spotless n'en exige pas.

  **Fait quand** : `grep -c 'junitBom\|networkntJsonSchemaValidator\|jacksonDatabind' gradle/libs.versions.toml`
  affiche `3`. Dépend de T001.
- [ ] T004 [P] Retirer l'exemple Kotlin du core et créer l'arborescence Java, avec un premier type
  public documenté (sans lui, `javadocJar` échoue sur « No public or protected classes found to
  document », puisque `internal/` est exclu de la Javadoc) :
  - `git rm modules/core/src/main/kotlin/re/neotamia/schema/core/Main.kt modules/core/src/test/kotlin/.gitkeep` ;
  - `modules/core/src/main/java/re/neotamia/schema/package-info.java` : Javadoc du paquet (le modèle
    de schéma, renvoi aux paquets `write` et `validate`) ;
  - `modules/core/src/main/java/re/neotamia/schema/StringFormat.java` (data-model.md `StringFormat` :
    `DATE`, `TIME`, `DATE_TIME`, `URI`, `EMAIL`, `UUID`, `LOCAL_DATE_TIME`, `LOCAL_TIME`), Javadoc de
    chaque valeur (RFC visée, ou motif local de R7) ;
  - `modules/core/src/test/java/re/neotamia/schema/BuildSmokeTest.java` : vérifie
    `Runtime.version().feature() == 21` (supprimé par T029).

  Garder `modules/core/src/main/resources/.gitkeep` et `modules/core/src/test/resources/.gitkeep`.
  **Fait quand** : `find modules/core -name '*.kt' | wc -l` affiche `0`. Dépend de T001.
- [ ] T005 Réécrire `modules/core/build.gradle.kts` (plan, étapes 2 et 4 ; écarts E1, E2) :
  - `plugins { id("ntschema-java"); id("ntschema-publish") }`, en remplacement de
    `id("ntschema-kotlin")` que `main` applique déjà (depuis #3) ;
    garder `extra["localJarRepo"] = true` ;
  - `group = "re.neotamia.schema"` (groupe uniforme du plan ; la convention donne `….core`) ;
  - dépendances : `testImplementation(platform(libs.junitBom))` (prend le pas sur le BOM 5.14.5 de la
    convention par résolution de version), `testImplementation(libs.junitJupiter)`,
    `testRuntimeOnly(libs.junitPlatformLauncher)`, `testImplementation(libs.networkntJsonSchemaValidator)`,
    `testImplementation(libs.jacksonDatabind)` ; **aucune** dépendance `api`/`implementation`/`runtimeOnly` ;
  - `tasks.withType<JavaCompile>().configureEach` : `options.release = 21`,
    `options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))` ;
  - `tasks.javadoc` : `-Xdoclint:all`, `-Werror` (une API publique sans Javadoc échoue), exclusion de
    `re/neotamia/schema/internal/**` ;
  - `tasks.jar` : attribut de manifeste `Automatic-Module-Name: re.neotamia.schema` ;
  - Spotless : `spotless { java { targetExclude() } }` ; `targetExclude(...)` remplace la valeur de la
    convention (Spotless 8.x), ce qui réintègre `src/test/java` (E2) ;
  - transmettre la propriété système `ntschema.golden.update` aux tests si elle est fournie
    (`-Dntschema.golden.update=true`, utilisée par T012).

  Note pour la suite : avec `-Xlint:all -Werror`, `InvalidSchemaException` (T022) doit déclarer un
  `serialVersionUID`, et `SchemaBuilder` peut déclencher `this-escape` (appel d'une méthode
  redéfinissable depuis un constructeur) : corriger le code, ne pas retirer l'option.

  **Fait quand** : `./gradlew :modules:core:build` sort avec le code 0 ;
  `./gradlew :modules:core:dependencies --configuration testRuntimeClasspath | grep -m1 'junit-jupiter-api'`
  montre une version 6.x ;
  `unzip -p "$(ls modules/core/build/libs/NTSchema-core-*.jar | grep -v -e -sources -e -javadoc)" META-INF/MANIFEST.MF | grep -q 'Automatic-Module-Name: re.neotamia.schema'` ;
  contre-épreuve Spotless : ajouter deux espaces en fin de ligne dans `BuildSmokeTest.java`,
  `./gradlew :modules:core:spotlessCheck` DOIT échouer, puis annuler. Dépend de T003 et T004.
- [ ] T006 Ajouter à `modules/core/build.gradle.kts` la tâche `verifyNoRuntimeDependencies`,
  branchée sur `check` (constitution I, FR-030, SC-004 ; plan, étape 4) :
  - entrée 1 : le graphe résolu de `runtimeClasspath`
    (`configurations.runtimeClasspath.flatMap { it.incoming.resolutionResult.rootComponent }`), réduit
    à la liste des composants autres que le projet lui-même ;
  - entrée 2 : le POM produit par `generatePomFileForMavenPublication` (publication `maven` de
    `ntschema-publish` ; vérifier le nom avec `./gradlew :modules:core:tasks --all | grep generatePomFile`) ;
  - échec si la liste n'est pas vide ou si le POM contient un élément `<dependencies>` ; le message
    nomme chaque dépendance trouvée et rappelle la constitution I ;
  - compatible avec le cache de configuration (convention ci-dessus).

  **Fait quand** : `./gradlew :modules:core:check` sort avec le code 0, et
  `./gradlew :modules:core:dependencies --configuration runtimeClasspath` affiche `No dependencies`.
  Dépend de T005.
  **Commit (T003 à T006)** : `build(core): turn the core into a plain Java library`.
- [ ] T007 Contre-épreuve de T006, sur l'arbre propre qui suit le commit de T006, sans commit : ajouter
  `implementation("org.jetbrains:annotations:26.0.2")` dans `modules/core/build.gradle.kts` ;
  `./gradlew :modules:core:verifyNoRuntimeDependencies` DOIT échouer en nommant
  `org.jetbrains:annotations` ; annuler avec `git checkout -- modules/core/build.gradle.kts`.
  **Fait quand** : l'échec est constaté et `git status --short modules/core` ne montre plus le
  script, et `git diff HEAD` est vide. Dépend de T006.
- [ ] T008 Créer le module Kotlin (plan, étapes 3 et 5 ; écarts E1, E2) :
  - `modules/kotlin/build.gradle.kts` : `plugins { id("ntschema-kotlin"); id("ntschema-publish") }` ;
    `extra["localJarRepo"] = true` ; `dependencies { api(projects.modules.core); api(kotlin("stdlib")); testImplementation(platform(libs.junitBom)) }`
    (`api` pour la stdlib : le POM la déclare en `compile`, contrat kotlin-dsl) ;
    `kotlin { explicitApi() }` ; manifeste `Automatic-Module-Name: re.neotamia.schema.kotlin` ;
    Spotless : `spotless { kotlin { targetExclude() } }`, qui réintègre `src/test/kotlin` (E2) ;
  - `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/SchemaDsl.kt` : seulement
    `@DslMarker public annotation class SchemaDsl` et sa KDoc (le reste du DSL arrive avec T062) ;
  - `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/ModuleSmokeTest.kt` : vérifie
    `SchemaDsl::class.java.isAnnotation` (supprimé par T062).

  **Fait quand** : `./gradlew :modules:kotlin:build` sort avec le code 0 ;
  `./gradlew :modules:kotlin:generatePomFileForMavenPublication` produit un POM (dans
  `modules/kotlin/build/publications/maven/pom-default.xml`) qui déclare `re.neotamia.schema:ntschema-core`
  et `org.jetbrains.kotlin:kotlin-stdlib`, tous deux en scope `compile` ; celui du core
  (`modules/core/build/publications/maven/pom-default.xml`) a le groupe `re.neotamia.schema` et
  l'artefact `ntschema-core`. Dépend de T007.
  **Commit** : `build(kotlin): add the Kotlin DSL module`.
- [ ] T009 [P] Mettre à jour `AGENTS.md` (plan, étape 6), en gardant la structure synchronisée
  (fichier en fusion à trois voies) : « Technical Context » décrit NTSchema et non le template
  (supprimer les phrases sur `modules/core` en Kotlin et `modules/core-java`) ; `modules/core` en Java
  pur (`ntschema-java` + `ntschema-publish`, `verifyNoRuntimeDependencies`), `modules/kotlin`
  (`ntschema-kotlin` + `ntschema-publish`, stdlib en `api`) ; Kotlin seulement dans les modules qui en
  contiennent ; tests du core en Java, du module Kotlin en Kotlin ; aucun fat JAR ;
  networknt et Jackson en dépendances de test uniquement ; réglages propres à NTSchema dans les
  scripts de module, jamais dans les conventions synchronisées ; renvoi à
  `.specify/memory/constitution.md`. **Fait quand** :
  `grep -q 'verifyNoRuntimeDependencies' AGENTS.md && grep -q 'constitution' AGENTS.md && ! grep -q 'core-java' AGENTS.md`.
  Dépend de T008.
  **Commit** : `docs(agents): describe the Java core and the Kotlin module`.
- [ ] T010 [P] Reporter dans les documents source les décisions des écarts E7 à E12, sans rien
  changer d'autre :
  - `specs/001-schema-model-validation/research.md` R11 : l'ordre devient celui du contrat
    report-format (clés inconnues et enfants mêlés dans l'ordre de la donnée) (E7) ;
  - `specs/001-schema-model-validation/research.md` R6 et
    `specs/001-schema-model-validation/contracts/json-schema-output.md` « Texte JSON » : retirer
    l'exemple `1.5E+300` ; une valeur entière s'écrit toujours en chiffres ; `1.5E-7` devient
    l'exemple de notation scientifique (E8) ;
  - `specs/001-schema-model-validation/data-model.md` `SchemaDocument` : format de
    `InvalidSchemaException.location()`, préfixé `definitions.<nom>.` sous une définition, sans
    préfixe à la racine (`properties.servers.items`) (E9) ;
  - `specs/001-schema-model-validation/contracts/report-format.md` « Catégories », ligne
    `wrong-type` : le chemin d'une clé de `Map` non textuelle est celui du dictionnaire (E10) ;
  - `specs/001-schema-model-validation/data-model.md` `Metadata` : la ligne `deprecation` devient
    `deprecated` (`boolean`) et `deprecationMessage` (`Optional<String>`, `Deprecated.` par défaut),
    comme le contrat java-api (E11) ;
  - `specs/001-schema-model-validation/plan.md` « Source Code » : ajouter `SchemaBuilder.java` au
    paquet `re.neotamia.schema` (E12) ;
  - `specs/001-schema-model-validation/spec.md` US4 : numéroter les scénarios 1 à 4 dans l'ordre
    d'apparition (E12).

  **Fait quand** :
  `grep -c '1.5E+300' specs/001-schema-model-validation/research.md specs/001-schema-model-validation/contracts/json-schema-output.md`
  affiche `0` pour les deux, et `grep -q 'properties.servers.items' specs/001-schema-model-validation/data-model.md`.
  **Commit** : `docs(specs): reconcile research and contracts with the task decisions`. Indépendant
  des autres tâches ; à faire avant T016, T028 et T044.
- [ ] T011 Vérification de la phase (plan, étape 7) : `./gradlew spotlessApply build`.
  **Fait quand** : code de sortie 0 ;
  `./gradlew :modules:core:dependencies --configuration runtimeClasspath` affiche `No dependencies` ;
  `ls modules/*/build/libs/ | grep -c -- '-all.jar'` affiche `0` ;
  `./gradlew :modules:core:checkNoKotlinInMain` sort avec le code 0. Dépend de T007 à T009.

**Checkpoint** : build vert, core Java sans dépendance d'exécution, module Kotlin vide publiable.

---

## Phase 2: Foundational (bloque toutes les user stories)

**Purpose** : outillage de test (golden, lecture JSON, validateur de référence, méta-schémas),
utilitaires internes testés seuls, puis modèle, builders et document (plan, « Ordre de
réalisation » 2 et 3). Les tests sont en Java dans `modules/core/src/test/java/re/neotamia/schema/`.

### Outillage de test

- [ ] T012 Créer `modules/core/src/test/java/re/neotamia/schema/testing/Golden.java` :
  `assertMatches(String actual, String resourceName)` lit `golden/<resourceName>` en UTF-8 depuis
  les ressources de test et compare octet pour octet ; en cas d'écart, le message donne le numéro de
  la première ligne différente et les deux lignes. Avec `-Dntschema.golden.update=true`, il écrit
  `actual` dans `modules/core/src/test/resources/golden/<resourceName>` (chemin résolu depuis
  `user.dir` du module) **et échoue quand même**, pour qu'aucune régénération ne passe en silence.
  **Fait quand** : `./gradlew :modules:core:compileTestJava`. Dépend de T011.
- [ ] T013 Créer `modules/core/src/test/java/re/neotamia/schema/testing/JsonFixtures.java` : lit
  un fichier JSON des ressources de test avec Jackson 3 (`tools.jackson.databind`) et le convertit en
  valeur générique de data-model.md « Valeur JSON générique » : `LinkedHashMap` (ordre du fichier),
  `ArrayList`, `String`, `Integer`/`Long`/`BigInteger` (entiers), `Double` (décimaux, comme
  night-config), `Boolean`, `null`. Expose aussi `readText(String resource)`. Test
  `modules/core/src/test/java/re/neotamia/schema/testing/JsonFixturesTest.java` : `{"a": 1, "b": 25565.0, "c": [true, null], "d": 9223372036854775808}`
  donne `Integer`, `Double`, `Boolean`, `null`, `BigInteger`, ordre conservé.
  **Rouge attendu** : `JsonFixturesTest` ne compile pas. **Fait quand** :
  `./gradlew :modules:core:test --tests '*JsonFixturesTest*'`. Dépend de T011.
- [ ] T014 [P] Copier les ressources de référence (R3, écart E5). Seule tâche qui utilise le réseau.
  - `modules/core/src/test/resources/metaschemas/draft-07/schema.json` (depuis
    `http://json-schema.org/draft-07/schema`) ;
  - `modules/core/src/test/resources/metaschemas/2020-12/schema.json` et
    `modules/core/src/test/resources/metaschemas/2020-12/meta/{core,applicator,unevaluated,validation,meta-data,format-annotation,content}.json`
    (depuis `https://json-schema.org/draft/2020-12/…`) ;
  - `modules/core/src/test/resources/metaschemas/README.md` : URL d'origine de chaque fichier, date
    de copie, licence ;
  - depuis le JSON-Schema-Test-Suite au tag `Test-JSON-Schema-Acceptance-1.041`
    (commit `245a45abc90190c0bff04d97e6d2b541b4bb9f12` ; `5bef592…` est l'objet du tag annoté) :
    `modules/core/src/test/resources/test-suite/draft7/optional/format/{date,time,date-time,uri,email}.json`
    (pas de `uuid.json` en draft7) et
    `modules/core/src/test/resources/test-suite/draft2020-12/optional/format/{date,time,date-time,uri,email,uuid}.json` ;
    enfin `modules/core/src/test/resources/test-suite/{draft7,draft2020-12}/optional/ecmascript-regex.json`,
    corpus de la sémantique des motifs (R8), lu par `PatternsTest` (T022) ;
  - `modules/core/src/test/resources/test-suite/README.md` : dépôt, tag, commit `245a45a…`, licence MIT
    (copier le fichier `LICENSE` du dépôt en `test-suite/LICENSE`).

  **Fait quand** : `find modules/core/src/test/resources/metaschemas modules/core/src/test/resources/test-suite -name '*.json' | xargs -n1 jq empty`
  sort avec le code 0, et le compte de fichiers JSON vaut `22`. Dépend de T011.
- [ ] T015 Écrire `modules/core/src/test/java/re/neotamia/schema/testing/ReferenceValidatorTest.java`,
  qui doit être rouge, puis créer l'adaptateur (R2) :
  - `modules/core/src/test/java/re/neotamia/schema/testing/ReferenceValidator.java` : interface
    `List<String> validate(String schemaJson, String instanceJson)` (vide = valide) et
    `List<String> validateSchema(String schemaJson)` (contre le méta-schéma désigné par `$schema`) ;
  - `modules/core/src/test/java/re/neotamia/schema/testing/NetworkntReferenceValidator.java` :
    networknt 3.x, dialecte lu dans `$schema` du texte, URI des méta-schémas résolues vers
    `metaschemas/` (aucun accès réseau), assertion de `format` activée dans les deux dialectes.
    S'appuyer sur la documentation de la version épinglée par T003.

  Cas du test : `{"$schema": "http://json-schema.org/draft-07/schema#", "type": "string"}` est un
  schéma valide, `{"$schema": …, "type": 12}` ne l'est pas ; même chose en 2020-12 ; avec
  `{"$schema": …, "format": "date"}`, `"2026-13-01"` est invalide dans les deux dialectes ;
  l'adaptateur refuse toute URI absente des ressources : `{"$ref": "http://example.com/x.json"}` lève
  son exception au lieu d'ouvrir une connexion.
  **Rouge attendu** : `ReferenceValidatorTest` ne compile pas. **Fait quand** :
  `./gradlew --offline :modules:core:test --tests '*ReferenceValidatorTest*'`. Dépend de T013 et T014.

### Utilitaires internes (R5, R6, R10)

- [ ] T016 Écrire `modules/core/src/test/java/re/neotamia/schema/internal/JsonTextTest.java`,
  contrat json-schema-output « Texte JSON » et R5, R6 :
  - échappement : `"` → `\"`, `\` → `\\`, `\b \f \n \r \t` en forme courte, U+0001 et U+001F en
    `\u0001` et `\u001f` (minuscules), surrogate isolé `\uD800` en `\ud800` ; écrits tels quels :
    paire de surrogates (😀), `/`, U+007F, U+2028, U+2029, `é` ;
  - indentation de 2 espaces, `": "`, une entrée par ligne, `{}` et `[]` vides sur une ligne, `\n`
    partout, saut de ligne final ;
  - nombres, selon la valeur : `Long.MAX_VALUE` → `9223372036854775807`, `2^70` (`BigInteger`) en
    chiffres, `25565.0` (`Double`) → `25565`, `new BigDecimal("1E+3")` → `1000`,
    `new BigDecimal("1.50")` → `1.5`, `0.000001` → `0.000001`, `new BigDecimal("1.5E-7")` → `1.5E-7`,
    `new BigDecimal("1.5E+300")` → `15` suivi de 299 zéros (écart E8).

  **Rouge attendu** : ne compile pas (`JsonText` absent). Dépend de T010 et T015.
- [ ] T017 Créer `modules/core/src/main/java/re/neotamia/schema/internal/JsonText.java`
  (`final`, constructeur privé) : écriture d'un arbre générique ordonné vers un `Appendable`, rendu
  d'une chaîne et d'un nombre selon T016 ; et
  `modules/core/src/main/java/re/neotamia/schema/internal/package-info.java` (« not an API »).
  **Fait quand** : `./gradlew :modules:core:test --tests '*JsonTextTest*'`. Dépend de T016.
- [ ] T018 Écrire `modules/core/src/test/java/re/neotamia/schema/internal/JsonValuesTest.java`
  (data-model.md « Valeur JSON générique » ; R6) :
  - classification : `Byte`, `Short`, `Integer`, `Long`, `BigInteger` entiers ; `Float`, `Double`,
    `BigDecimal` décimaux ; `AtomicInteger`, `NaN`, `Double.POSITIVE_INFINITY` hors modèle ; un
    `NaN` ou un infini est classé hors modèle avant toute conversion en `BigDecimal` ;
  - conversion en `BigDecimal` : `0.3f` donne `0.3` (et non `0.30000001192092896`), et `0.3f` est un
    multiple de `0.1` ; `0.1` (`Double`) donne `0.1` ; la classification se fait d'abord, et un
    non-fini n'atteint jamais la conversion (`BigDecimal` lèverait `NumberFormatException`) ;
  - copie profonde pour le modèle : `Map` et `List` non modifiables, ordre d'itération conservé ;
    refus (`IllegalArgumentException`) d'une clé non textuelle, d'une valeur hors modèle, d'un
    `NaN`, d'une structure cyclique ;
  - égalité JSON : `1` == `1.0` == `new BigDecimal("1.00")` ; `"a"` ≠ `"A"` ; objets par clés et
    valeurs, ordre ignoré ; listes par ordre ;
  - égalité itérative : deux listes imbriquées sur 100 000 niveaux se comparent sans
    `StackOverflowError`.

  **Rouge attendu** : ne compile pas. Dépend de T011.
- [ ] T019 Créer `modules/core/src/main/java/re/neotamia/schema/internal/JsonValues.java`
  (classification, copie défensive, égalité JSON itérative ; conversion exacte en `BigDecimal` :
  `BigDecimal.valueOf` pour un `Double`, `new BigDecimal(Float.toString(f))` pour un `Float` ; `NaN`
  et les infinis sont classés hors modèle **avant** toute conversion et ne sont jamais convertis).
  **Fait quand** :
  `./gradlew :modules:core:test --tests '*JsonValuesTest*'`. Dépend de T018.
- [ ] T020 Écrire `modules/core/src/test/java/re/neotamia/schema/validate/PathTest.java`
  (contrat report-format « Chemin » ; R10 ; data-model.md `Path.segments` et `PathSegment`) :
  - chaque ligne du tableau du contrat, pour `toString()` et `toNormalizedPath()` ;
  - échappement dans `'…'` : `\'`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, U+0001 → `\u0001` ;
  - clés contenant `[`, `]` ou `"` → forme entre crochets, `"` écrit tel quel : `$['a[0]']`,
    `$['b]']`, `$['say "hi"']` ;
  - clé commençant par un surrogate isolé → forme entre crochets ;
  - `Path.of("servers", 2, "port")` == `Path.root().key("servers").index(2).key("port")` ;
    `Path.of(1.5)` lève `IllegalArgumentException` ; `index(-1)` lève `IllegalArgumentException` ;
  - `resolve`, `parent` (`Optional.empty()` à la racine), `isRoot`, `segments()` non modifiable,
    `equals`/`hashCode` par segments.

  **Rouge attendu** : ne compile pas. Dépend de T011.
- [ ] T021 Créer `modules/core/src/main/java/re/neotamia/schema/validate/PathSegment.java`
  (`sealed interface` avec `record Key(String name)` et `record Index(int index)`, `index ≥ 0`
  vérifié) et `modules/core/src/main/java/re/neotamia/schema/validate/Path.java` (liste chaînée
  persistante, enfant en O(1), rendus de T020), plus
  `modules/core/src/main/java/re/neotamia/schema/validate/package-info.java`.
  **Fait quand** : `./gradlew :modules:core:test --tests '*PathTest*'`. Dépend de T020.
  **Commit (T012 à T021)** : `feat(core): add JSON text, JSON value and JSONPath utilities`.

### Modèle, builders et document (contrat java-api, data-model)

- [ ] T022 Créer l'outillage des motifs (R8), test d'abord :
  1. `modules/core/src/main/java/re/neotamia/schema/InvalidSchemaException.java` (`location()`,
     `serialVersionUID` — note de T005 — et Javadoc, puisque la classe est publique) : créé ici, T025
     n'en dépend plus.
  2. Écrire `modules/core/src/test/java/re/neotamia/schema/internal/PatternsTest.java` (cas
     ci-dessous). **Rouge attendu** : ne compile pas (`Patterns` absent).
  3. Créer `modules/core/src/main/java/re/neotamia/schema/internal/Patterns.java` : `static Pattern
     compile(String pattern, String location)`, qui applique la liste blanche de R8 — il refuse toute
     construction hors de la liste (`InvalidSchemaException` à `location`, message nommant la
     construction) — puis traduit `$` et `.` non échappés et hors classe (`\z` et
     `[^\n\r\u2028\u2029]`), `\s` et `\S` en l'ensemble WhiteSpace + LineTerminator d'ECMA-262 et son
     complément (dans et hors classe), `\b` et `\B` en `(?:(?<=\w)(?!\w)|(?<!\w)(?=\w))` et
     `(?:(?<=\w)(?=\w)|(?<!\w)(?!\w))`, `\u{…}` en `\x{…}`, et délègue à `java.util.regex.Pattern`.
     Un `PatternSyntaxException` levé par `Pattern.compile` sur un motif pourtant accepté par la liste
     blanche — nom de groupe refusé par Java (`(?<n_1>a)`), noms de groupe dupliqués, certains
     lookbehinds — est enveloppé dans `InvalidSchemaException` à `location`.
  4. Créer `modules/core/src/main/java/re/neotamia/schema/internal/LocalPatterns.java` : seulement les
     deux motifs de R7, à l'octet près, en constantes `String` (aucun `Pattern`), partagés par
     l'écriture (US1) et la validation (US2) ; la compilation est faite par `Formats` (T042).

  Cas de `PatternsTest` :
  - une famille refusée par cas, chacune levant `InvalidSchemaException` dont le message contient la
    construction : `a]`, `a}`, `[]a]`, `\-` hors classe, `\1`, `\k<n>`, `\ca`, `\0`, `(?=a)*a`, `^*a`,
    `$*`, `\b+a`, `(?<=a)*b`, `a{2}{3}`, `[\w-a]`, `[\b]`, `\N{DIGIT ONE}`, `\b{g}`, octal `\01`, `++`,
    `a*+`, `(?>a)`, `(?i)a`, `(?i:a)`, `\Qa\E`, `\p{L}`, `\p{Alpha}`, `\P{L}`, `[a-z&&[^e]]`, `[a[b]]`,
    `\h`, `\H`, `\v`, `\V`, `\R`, `\X`, `\e`, `\a`, `\x{41}`, `\A`, `\z`, `\Z`, `\G`, `a{` ; et
    `(?<n_1>a)`, accepté par la liste blanche mais refusé par `Pattern.compile` (nom de groupe Java),
    que `Patterns.compile` enveloppe dans `InvalidSchemaException` à `location` ;
  - liste blanche acceptée : `a/b` reconnaît `"a/b"` ; `\/` reconnaît `"/"` ; `^https?://x` reconnaît
    `"http://x"` ; `(?<n>a)` reconnaît `"a"` ; `(?<=a)b` reconnaît `"ab"` ; `[\d-]` reconnaît `"-"` ;
    `[(.$^]` reconnaît `"."` ; `a{2,3}?` reconnaît `"aaa"` ;
  - traductions : `^abc$` refuse `"abc\n"` et accepte `"abc"` ; `\$` et `[$]` reconnaissent `"$"` ;
    `[.]` ne reconnaît que `"."` ; `^.$` accepte `"\u0085"` ; `\s` reconnaît `"\u00a0"` et `"\ufeff"` ;
    `[^\S]` et `[\S\d]` se comportent comme en ECMA-262 ; `\u{1F600}` reconnaît l'émoji ; `\bcafe\b`
    reconnaît `"cafe\u0301"` et `e\B` ne reconnaît pas `"e\u0301"` (le `\b` de Java compte la marque
    combinante comme un caractère de mot, celui d'ECMA-262 non) ;
  - corpus `optional/ecmascript-regex.json` des deux dialectes (T014, commit `245a45a` : 20 groupes,
    74 tests par dialecte) : pour chaque groupe dont le schéma porte `pattern`,
    `Patterns.compile(motif, "$.pattern").matcher(donnée).find()` doit donner le verdict de la suite ;
    les 5 groupes qui passent par `patternProperties` sur des données objet sont hors périmètre ; les
    groupes dont le motif est refusé par R8 (`\p{Letter}`, `\p{digit}`, `\cC`, `\cc`) doivent faire
    lever `InvalidSchemaException` à `Patterns.compile`, listés en refus attendus avec un commentaire
    (même forme que les exclusions de SC-002).

  **Fait quand** : `./gradlew :modules:core:test --tests '*PatternsTest*'`. Dépend de T014 et T021.
- [ ] T023 Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaBuildersTest.java`
  (contrat java-api « Formes » et « Paquet re.neotamia.schema ») :
  - pour chaque forme, chaque méthode de builder se retrouve dans l'accesseur correspondant ;
  - valeurs par défaut : data-model.md `Schema.nullable` (`false`), `ObjectSchema.additional`
    (`Closed`), `ArraySchema.unique` (`false`) ; `Schemas.set(…)` donne `unique() == true` ;
    `NullSchema.nullable()` vaut toujours `true` (data-model.md `NullSchema`) ;
  - métadonnées (data-model.md `Metadata.title`, `Metadata.description`,
    `Metadata.markdownDescription`, `Metadata.defaultValue`, `Metadata.examples`,
    `Metadata.extensions`, `Metadata.deprecated` et `Metadata.deprecationMessage` ; écart E11) : `defaultValue(null)` donne `hasDefault() == true` et
    `defaultValue() == null` ; sans appel, `hasDefault() == false` ; `deprecated()` donne
    `deprecationMessage() == Optional.of("Deprecated.")` ; extensions dans l'ordre d'ajout ;
  - immuabilité : collections rendues non modifiables ; une `List` ou une `Map` passée en argument
    puis modifiée ne change pas la forme ;
  - `build()` ne rend jamais une instance partagée : deux `build()` du même builder donnent deux
    objets égaux mais distincts (`assertNotSame`), et une forme passée comme `SchemaBuilder` à
    `property`, `list`, `set` ou `map` est construite à chaque appel (l'extraction par identité de
    T058 en dépend) ;
  - `toBuilder().build()` est égal à l'original ; `equals`/`hashCode` structurels ;
    `Schemas.list(Schemas.string())` (builder) == `Schemas.list(Schemas.string().build())` ;
  - un argument `null` non permis lève `NullPointerException`.

  **Rouge attendu** : ne compile pas. Dépend de T022.
- [ ] T024 Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaConstructionRulesTest.java` :
  une règle de construction de data-model.md par cas, chacune lève `InvalidSchemaException` au
  `build()` avec un message explicite (FR-006, edge cases de spec.md) :
  - data-model.md `StringSchema.minLength`, `StringSchema.maxLength` (négatif ; min > max),
    `StringSchema.pattern` (`"[a-"`, plus deux constructions refusées par R8, `\A` et `a*+` : `build()`
    lève `InvalidSchemaException`, `location()` désigne le motif et le message nomme la construction ;
    la liste exhaustive des refus vit dans `PatternsTest`, T022), `StringSchema.format`
    (format local + `pattern`) ;
  - data-model.md `IntegerSchema.minimum`, `IntegerSchema.maximum`, `IntegerSchema.exclusiveMinimum`,
    `IntegerSchema.exclusiveMaximum` (min 5 / exclusiveMax 5 ; min 6 / max 5),
    `IntegerSchema.multipleOf` (0 ; -3) ;
  - data-model.md `NumberSchema.minimum` … `NumberSchema.multipleOf` (mêmes cas, plus
    `minimum(Double.NaN)` et l'infini) ;
  - data-model.md `EnumSchema.values` (vide ; `1` et `1.0` ; `null` ; valeur non scalaire) ;
  - data-model.md `ObjectSchema.properties` (même nom deux fois), `ObjectSchema.extraNames`
    (`allowExtra` sur un objet ouvert ou typé ; recouvrement avec une propriété) ;
  - data-model.md `ArraySchema.minItems`, `ArraySchema.maxItems`, `MapSchema.minEntries`,
    `MapSchema.maxEntries` (min > max ; négatif) ; data-model.md `TupleSchema.items` (vide) ;
  - data-model.md `RefSchema.name` (`"a/b"`, `""`) ;
  - data-model.md `Metadata.extensions` (`"$foo"` ; `"type"` et `"definitions"`, mots-clés réservés
    de json-schema-output) ; valeurs hors modèle générique dans `Metadata.defaultValue`,
    `Metadata.examples` ou une extension (`new Object()`, `Double.NaN`, liste cyclique).

  **Rouge attendu** : ne compile pas. Dépend de T022.
- [ ] T025 Créer le socle du modèle, conforme au contrat java-api :
  `modules/core/src/main/java/re/neotamia/schema/Schema.java` (`sealed interface`, `permits` des douze
  formes), `modules/core/src/main/java/re/neotamia/schema/SchemaBuilder.java` (classe abstraite
  scellée auto-typée, méthodes `final` de métadonnées et `nullable`, écart E12),
  `modules/core/src/main/java/re/neotamia/schema/Metadata.java` (data-model.md `Metadata.title`,
  `Metadata.description`, `Metadata.markdownDescription`, `Metadata.defaultValue`,
  `Metadata.examples`, `Metadata.deprecated`, `Metadata.deprecationMessage`, `Metadata.extensions` ; copie profonde par
  `JsonValues`), `modules/core/src/main/java/re/neotamia/schema/Schemas.java` (fabriques).
  Ne compile qu'avec T026 et T027. Dépend de T019, T023 et T024.
- [ ] T026 Créer les formes scalaires et libres, chacune `final` avec constructeur privé,
  accesseurs, `toBuilder()`, `equals`/`hashCode`/`toString`, et son `Builder` imbriqué :
  `modules/core/src/main/java/re/neotamia/schema/StringSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/IntegerSchema.java` (bornes en `BigInteger`),
  `modules/core/src/main/java/re/neotamia/schema/NumberSchema.java` (bornes en `BigDecimal`),
  `modules/core/src/main/java/re/neotamia/schema/BooleanSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/NullSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/EnumSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/AnySchema.java`. Règles : data-model.md
  `StringSchema.minLength`, `StringSchema.maxLength`, `StringSchema.pattern` (compilé par
  `internal/Patterns`, R8), `StringSchema.format`, `IntegerSchema.minimum`,
  `IntegerSchema.maximum`, `IntegerSchema.exclusiveMinimum`, `IntegerSchema.exclusiveMaximum`,
  `IntegerSchema.multipleOf`, les mêmes champs de `NumberSchema`, `EnumSchema.values`,
  `NullSchema.nullable`. La Javadoc de `StringSchema.Builder.pattern` porte la règle de R8 (liste
  blanche de constructions lues en ECMA-262 avec `u`, traductions de `$`, `.`, `\s`, `\b`, `\B` et
  `\u{…}`) et renvoie à `internal/Patterns` (T022), qui compile le motif. Dépend de T022 et T025.
- [ ] T027 Créer les formes conteneurs et la référence :
  `modules/core/src/main/java/re/neotamia/schema/ObjectSchema.java` (avec `sealed interface Additional`
  et ses records `Closed`, `Open`, `Typed`), `modules/core/src/main/java/re/neotamia/schema/ArraySchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/TupleSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/MapSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/RefSchema.java`. Règles : data-model.md
  `ObjectSchema.properties`, `ObjectSchema.additional`, `ObjectSchema.extraNames`, `ArraySchema.items`,
  `ArraySchema.unique`, `ArraySchema.minItems`, `ArraySchema.maxItems`, `TupleSchema.items`,
  `MapSchema.values`, `MapSchema.minEntries`, `MapSchema.maxEntries`, `RefSchema.name` (syntaxe
  `[A-Za-z0-9._-]+`, existence vérifiée par le document). **Fait quand** (T025 à T027) :
  `./gradlew :modules:core:test --tests '*SchemaBuildersTest*' --tests '*SchemaConstructionRulesTest*' --tests '*PatternsTest*'`.
  Dépend de T025.
- [ ] T028 Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaDocumentTest.java`, qui doit
  être rouge (data-model.md `SchemaDocument`, règles 1 et 2 ; R9) :
  - data-model.md `SchemaDocument.root` : `build()` sans racine lève `InvalidSchemaException` ;
  - data-model.md `SchemaDocument.definitions` : ordre de déclaration conservé ; nom hors
    `[A-Za-z0-9._-]+` ou déclaré deux fois refusé ; une définition jamais référencée est acceptée ;
  - référence vers une définition inexistante : refusée ; sous une définition, `location()` vaut
    exactement `definitions.Server.properties.port` ; à la racine (`servers` = liste de
    `ref("Missing")`), il vaut exactement `properties.servers.items` (écart E9) ;
  - cycle sans conteneur (`A = ref(B)`, `B = ref(A)` ; `A = ref(A)`) refusé ; `Node = object { children: list(ref(Node)) }`
    accepté ;
  - data-model.md `SchemaDocument.id` ; `SchemaDocument.of(schema)` sans définitions ;
    `resolve(ref)` rend la définition ; `toBuilder().build()` égal.

  **Rouge attendu** : ne compile pas (`SchemaDocument` absent). Dépend de T027 et T010.
- [ ] T029 Créer `modules/core/src/main/java/re/neotamia/schema/SchemaDocument.java` (règles 1 et 2
  de data-model.md `SchemaDocument` ; la règle 3 arrive avec T048). Supprimer
  `modules/core/src/test/java/re/neotamia/schema/BuildSmokeTest.java`. **Fait quand** :
  `./gradlew :modules:core:test` sort avec le code 0. Dépend de T028.
  **Commit (T022 à T029)** : `feat(core): add the immutable schema model and its builders`.

**Checkpoint** : le modèle se construit, refuse les incohérences et ne dépend de rien. US1 puis US2
(même source set de test, voir « Parallel Opportunities »).

---

## Phase 3: User Story 1 - Décrire une forme et l'écrire en JSON Schema (Priority: P1) 🎯 MVP

**Goal** : `SchemaWriter.draft07()` écrit tout modèle en draft-07, en texte déterministe et en
arbre générique (FR-010 à FR-016 pour draft-07, contrat json-schema-output).

**Independent Test** (spec.md) : dans un projet qui ne dépend que du core, construire un modèle
couvrant chaque type et chaque contrainte, l'écrire, comparer à un golden et le valider contre le
méta-schéma draft-07 :
`./gradlew :modules:core:test --tests '*SchemaWriterTest*' --tests '*MetaSchemaConformanceTest*'`.

- [ ] T030 [US1] Créer `modules/core/src/test/java/re/neotamia/schema/fixtures/SampleModels.java` :
  une méthode statique par cas, qui rend un `SchemaDocument`, et un registre
  `SampleModels.all()` (`SequencedMap<String, SchemaDocument>`, nom du cas → document, dans l'ordre
  ci-dessous), utilisé par T033, T050 et T053. Le nom du cas sert de nom de golden. Règles :
  - aucune instance de forme partagée, ni entre cas ni dans un cas : chaque méthode construit ses
    formes, sans champ statique de forme (sinon l'extraction par identité de T058 changerait les
    golden ; les réutilisations voulues sont dans les cas de US4) ;
  - chaque valeur par défaut est conforme à sa forme (T048 refuse sinon), et un défaut `null` n'est
    posé que sur une forme `nullable`.

  Cas :
  - `example` : le document de l'exemple du contrat java-api, à l'identique ;
  - `all-shapes` : une propriété par forme et par contrainte (US1 sc. 1, 3, 5 ; FR-001, FR-003,
    FR-004) : texte avec `minLength`/`maxLength`/`pattern`, chaque `StringFormat` standard, entier
    avec bornes inclusives et exclusives et `multipleOf`, décimal, booléen, nul, énumération, objet
    fermé avec `allowExtra("$schema")` (US1 sc. 2), objet ouvert, objet typé, liste, ensemble, tuple,
    dictionnaire avec `minEntries`/`maxEntries`, forme libre ; une variante `nullable` de chaque forme
    typée, de l'énumération et d'une référence ; une définition `nullable` ciblée par une référence
    non `nullable` (règle `allOf` plus `not null` de R9) ;
  - `metadata` : `id("https://example.com/metadata.schema.json")` (data-model.md
    `SchemaDocument.id`, écrit en `$id`), titre, description seule, description formatée seule, les
    deux (US1 sc. 4 ; FR-013), défaut `null` sur une forme `nullable`, défaut objet conforme,
    exemples, `deprecated()` et `deprecated("Use x.")`, deux extensions (FR-008) ;
  - `numbers` : bornes `Long.MAX_VALUE`, `BigInteger` 2^70, défaut `25565.0` sur un entier borné
    `1..65535`, bornes décimales `0.5` et `0.000001` (edge cases de spec.md) ;
  - `escaping` : descriptions avec guillemets, `\`, retour à la ligne, U+0001, 😀, surrogate isolé ;
  - `local-formats` : `LOCAL_DATE_TIME` et `LOCAL_TIME` (FR-009) ;
  - `ref-neighbors` : référence avec description (règle `allOf` de R9), référence `nullable`,
    référence non `nullable` vers une définition `nullable` (`allOf` plus `{"not": {"type": "null"}}`,
    règle R9), la même avec description (le `not null` rejoint l'`allOf` des voisins et les métadonnées
    restent à côté de `allOf`), racine qui est une référence.

  **Fait quand** : `./gradlew :modules:core:compileTestJava`. Dépend de la Phase 2.
- [ ] T031 [P] [US1] Écrire à la main les golden draft-07, un par cas de T030, dans
  `modules/core/src/test/resources/golden/{example,all-shapes,metadata,numbers,escaping,local-formats,ref-neighbors}.draft-07.json`,
  en appliquant le contrat json-schema-output : correspondance des formes, tableau `nullable` (valeur
  nulle acceptée et exclusion de `null`), métadonnées, ordre des mots-clés, texte JSON, motifs de R7
  pour les formats locaux, règles `allOf` / `anyOf` de R9. `example.draft-07.json` est la copie
  exacte de l'exemple du contrat ; `metadata.draft-07.json` porte `$id` juste après `$schema`.
  **Fait quand** :
  `for f in modules/core/src/test/resources/golden/*.draft-07.json; do jq empty "$f"; done` sort
  avec le code 0. Dépend de T030.
- [ ] T032 [US1] Écrire `modules/core/src/test/java/re/neotamia/schema/write/SchemaWriterTest.java`,
  qui doit être rouge :
  - chaque cas de T030 : `SchemaWriter.draft07().toJson(doc)` == golden (`Golden.assertMatches`) ;
    la liste parcourue est celle des cas qui ont un golden, pas `SampleModels.all()` en entier (le
    cas `formats` de T050 n'a pas de golden) ;
  - US1 sc. 6 et FR-014 : deux écritures, et deux modèles construits deux fois, donnent le même
    texte ;
  - `writeJson(doc, new StringBuilder())` == `toJson(doc)` ;
  - FR-012 : `toTree(doc)` est non modifiable en profondeur, ses clés suivent l'ordre du contrat,
    ses nombres sont `Long`, `BigInteger` ou `BigDecimal`, et `JsonText` appliqué à l'arbre redonne
    `toJson(doc)` ;
  - `$id` écrit à la racine du cas `metadata`, juste après `$schema`, et absent ailleurs ;
  - `SchemaWriter.draft07().dialect() == Dialect.DRAFT_07` ; `Dialect.defaultDialect() == DRAFT_07` ;
    `Dialect.DRAFT_07.metaSchemaUri()` == `http://json-schema.org/draft-07/schema#`.

  **Rouge attendu** : ne compile pas (`SchemaWriter`, `Dialect` absents). Dépend de T030 ; ne
  s'exécute utilement qu'avec les golden de T031.
- [ ] T033 [US1] Écrire `modules/core/src/test/java/re/neotamia/schema/write/MetaSchemaConformanceTest.java`
  (SC-001) : chaque `golden/*.draft-07.json` et chaque document de `SampleModels.all()` écrit en draft-07 est
  accepté par `ReferenceValidator.validateSchema`. Test paramétré (`@MethodSource`) qui découvre les
  golden par listage du dossier, pour que les cas ajoutés plus tard (US3, US4) soient couverts sans
  modification. **Rouge attendu** : ne compile pas (`SchemaWriter` absent). Dépend de T032 et T015.
- [ ] T034 [US1] Créer `modules/core/src/main/java/re/neotamia/schema/write/Dialect.java` (data-model.md
  `Dialect` ; `DRAFT_07` et `DRAFT_2020_12`, `defaultDialect()`, `metaSchemaUri()`) et
  `modules/core/src/main/java/re/neotamia/schema/write/package-info.java`. **Fait quand** :
  `./gradlew :modules:core:compileJava`. Dépend de T032.
- [ ] T035 [US1] Créer `modules/core/src/main/java/re/neotamia/schema/internal/TreeWriter.java`
  (modèle → arbre ordonné, draft-07 seulement pour l'instant : `DRAFT_2020_12` lève
  `UnsupportedOperationException` jusqu'à T053 ; définitions nommées dans l'ordre de déclaration sous
  `definitions`, références `#/definitions/<nom>` ; formats locaux écrits par `LocalPatterns` ; pas
  d'extraction automatique avant T058) et
  `modules/core/src/main/java/re/neotamia/schema/write/SchemaWriter.java` (`draft07()`, `of(Dialect)`,
  `dialect()`, `toJson`, `writeJson`, `toTree`, par `TreeWriter` puis `JsonText`, R5).
  **Fait quand** :
  `./gradlew :modules:core:test --tests '*SchemaWriterTest*' --tests '*MetaSchemaConformanceTest*'`.
  Dépend de T031, T033 et T034.
  **Commit (T030 à T035)** : `feat(core): write schemas as draft-07 JSON Schema`.

**Checkpoint** : US1 est livrable seule : un tiers décrit et écrit un schéma draft-07 conforme.

---

## Phase 4: User Story 2 - Valider des données génériques et obtenir un rapport précis (Priority: P1)

**Goal** : `Validator` rend un rapport complet au format du contrat report-format, sans jamais lever
d'exception pour une donnée (FR-020 à FR-029) ; le contrôle des défauts au `build()` du document
(FR-006).

**Independent Test** (spec.md) : une donnée avec une anomalie de chaque catégorie à des profondeurs
variées, dont dans des éléments de liste, comparée à une liste attendue :
`./gradlew :modules:core:test --tests '*Validator*' --tests '*ValidationReportTest*'`.
N'a pas besoin de US1, sauf T050 (verdicts comparés à networknt sur le schéma écrit).

- [ ] T036 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/CategoryTest.java`
  (contrat report-format « Catégories » ; data-model.md `Category.code`, `Category.defaultSeverity`) :
  les treize constantes core, leur code et leur gravité par défaut, ligne par ligne du tableau ;
  `Category.of("ntconfig:precision-loss", Severity.WARNING)` accepté ; refusés
  (`IllegalArgumentException`) : `"precision-loss"` (sans espace de noms), `"NT:x"`, `"a:b:c"`, `""` ;
  égalité et `hashCode` par code ; `toString()` = code. **Rouge attendu** : ne compile pas.
  Dépend de la Phase 2.
- [ ] T037 [US2] Créer `modules/core/src/main/java/re/neotamia/schema/validate/Severity.java`
  (data-model.md `Severity`) et `modules/core/src/main/java/re/neotamia/schema/validate/Category.java`.
  **Fait quand** : `./gradlew :modules:core:test --tests '*CategoryTest*'`. Dépend de T036.
- [ ] T038 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/AnomalyTest.java`
  et `modules/core/src/test/java/re/neotamia/schema/validate/ValidationReportTest.java` (FR-022,
  FR-026, FR-027 ; contrat report-format « Anomalie », « Rendu de la valeur trouvée », « Ligne de
  format() ») :
  - data-model.md `Anomaly.path`, `Anomaly.category`, `Anomaly.severity` (défaut : celle de la
    catégorie), `Anomaly.expected` (non nul, vide permis), `Anomaly.found`, `Anomaly.message` (non
    vide, généré par défaut) ; `withSeverity`, `prefixed` rendent une copie ;
  - `Anomaly.render` : chaque ligne du tableau du contrat, dont la troncature à 64 points de code
    suivie de `…` avant le guillemet fermant, et `1.0E+20` pour `1e20` ;
  - data-model.md `ValidationReport.anomalies` : `empty()` est un succès ; `isSuccess()` vaut
    `false` dès une `ERROR`, `true` avec seulement des `WARNING` ; `errors()`, `warnings()` ;
    `merge` concatène dans l'ordre des arguments ; `prefixed(Path.of("a"))` ; `withSeverity` ;
  - `format()` : une ligne par anomalie terminée par `\n`, de la forme `<SEVERITY> <path> [<code>] ` ;
    vide pour un rapport vide. Les messages ne sont pas contractuels : ne tester que ce préfixe.

  **Rouge attendu** : ne compile pas. Dépend de T037.
- [ ] T039 [US2] Créer `modules/core/src/main/java/re/neotamia/schema/validate/Anomaly.java` et
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationReport.java` (rendu des chaînes
  par `JsonText`). **Fait quand** :
  `./gradlew :modules:core:test --tests '*AnomalyTest*' --tests '*ValidationReportTest*'`.
  Dépend de T038.
- [ ] T040 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ValidationOptionsTest.java`
  (data-model.md `ValidationOptions.severityOverrides` ; FR-029) : `defaults()` rend la gravité par
  défaut de chaque catégorie ; un remplacement d'une catégorie core et d'une catégorie d'intégrateur ;
  le builder copie ses entrées. Puis créer
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationOptions.java`.
  **Rouge attendu** : ne compile pas. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ValidationOptionsTest*'`. Dépend de T037.
- [ ] T041 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/internal/FormatsTest.java`
  (FR-004, FR-009 ; R7) :
  - pour chaque fichier de `modules/core/src/test/resources/test-suite/{draft7,draft2020-12}/optional/format/`,
    chaque cas dont `data` est une chaîne : `Formats.matches(format, data) == valid` ; les cas non
    textuels sont ignorés (un format ne s'applique qu'aux textes) ; une liste d'exclusions en tête du
    test, vide au départ, où chaque entrée porte sa raison (R7 : le test suite tranche) ;
  - motifs locaux : `2026-01-01T10:00` accepté ; `2026-02-31T10:00:00` accepté ;
    `2026-13-01T10:00:00` refusé ; `2026-01-01T10:00:00Z` refusé ; `10:00:00.123456789` accepté ;
    10 chiffres de fraction refusés ; `24:00` refusé ; `2026-01-01T10:00\n` et `10:00\n` refusés (fin
    de texte stricte, traduction de `$` de R8 ; R7) ;
  - `DATE_TIME` sans décalage (`2026-01-01T10:00:00`) refusé : une date-heure standard sans décalage
    est un « format invalide » (edge cases de spec.md).

  **Rouge attendu** : ne compile pas. Dépend de la Phase 2.
- [ ] T042 [US2] Créer `modules/core/src/main/java/re/neotamia/schema/internal/Formats.java`
  (vérifications strictes de R7 pour les six formats standard ; formats locaux par `LocalPatterns`,
  compilés par `Patterns`). **Fait quand** : `./gradlew :modules:core:test --tests '*FormatsTest*'`.
  Dépend de T041.
- [ ] T043 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/internal/SuggestionsTest.java`
  (R12) : `prot` → `port` ; `Hard` → `hard` (casse) ; `xyz` parmi `host, port` → aucune ; distance 3 →
  aucune ; égalités départagées par l'ordre des candidats. Puis créer
  `modules/core/src/main/java/re/neotamia/schema/internal/Suggestions.java`. **Fait quand** :
  `./gradlew :modules:core:test --tests '*SuggestionsTest*'`. Dépend de la Phase 2.
- [ ] T044 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ValidatorTest.java`
  (formes scalaires et objets), qui doit être rouge. Chaque assertion porte sur chemin, catégorie,
  gravité, `expected` et `found` (le message n'est vérifié que par sous-chaîne quand il porte une
  suggestion) :
  - US2 sc. 3 : donnée conforme → rapport vide, succès ;
  - US2 sc. 4 : `not-in-enum`, `expected` = `one of: "easy", "normal", "hard"`, message contenant
    `did you mean "hard"` ; égalité JSON (`1.0` accepté par une énumération qui contient `1`) ;
  - US2 sc. 5 : `"2026-13-01"` → `invalid-format`, `expected` contenant `date` ;
  - US2 sc. 6 : `25565.0` → `decimal-for-integer`, `WARNING`, rapport en succès ; avec `maximum(100)`,
    `decimal-for-integer` puis `out-of-range` ; `25565.5` → `wrong-type` seul ;
  - US2 sc. 7 : `$['a.b'].port` ;
  - US2 sc. 8 et FR-025 : clé absente → rien ; `null` présent pour une forme non `nullable` →
    `missing-value` ; `nullable` → rien ;
  - non-cascade : après `wrong-type` ou `missing-value`, aucune autre anomalie pour la même valeur ;
  - objets : clé inconnue (`unknown-key`, chemin de la clé, `expected` = `one of: host, port`,
    message `did you mean "port"`), `extraNames` accepté, objet ouvert, objet typé ; dans un objet
    imbriqué, clés inconnues et anomalies des enfants dans l'ordre de la donnée (écart E7) ;
  - longueur en points de code (`"😀"` a une longueur de 1) ; motif en recherche non ancrée
    (`find()`) : un seul cas bout en bout (`^abc$` refuse `"abc\n"`), la sémantique ECMA-262 des motifs
    (R8) et le corpus `optional/ecmascript-regex.json` étant couverts par `PatternsTest` (T022) ;
    `multipleOf(new BigDecimal("0.1"))` accepte `0.3` ; bornes `BigInteger` au-delà de 64 bits ;
  - types hors modèle : `LocalDate.of(2026, 1, 1)` → `wrong-type`, `found` = `<java.time.LocalDate>` ;
    `AtomicInteger`, `Double.NaN` → `wrong-type` ; `AnySchema` accepte tout, `null` compris ;
    `NullSchema` n'accepte que `null` ;
  - options : `unknown-key` remplacé en `WARNING` → succès ; `decimal-for-integer` remplacé en
    `ERROR` → échec (FR-029).

  **Rouge attendu** : ne compile pas (`Validator` absent). Dépend de T039, T040, T042 et T043.
- [ ] T045 [US2] Première étape verte : créer
  `modules/core/src/main/java/re/neotamia/schema/internal/Traversal.java` (parcours itératif en
  profondeur à pile explicite, ordre et non-cascade du contrat report-format, gravité par
  `ValidationOptions`) et `modules/core/src/main/java/re/neotamia/schema/validate/Validator.java`
  (`of(document)`, `of(document, options)`, `validate(data)`), pour les formes scalaires,
  `EnumSchema`, `AnySchema`, `NullSchema` et `ObjectSchema`. Les autres formes acceptent leur valeur
  sans contrôle jusqu'à T047 (jamais d'exception). **Fait quand** :
  `./gradlew :modules:core:test --tests '*ValidatorTest*'`. Dépend de T044.
- [ ] T046 [US2] Écrire, rouges, les tests des conteneurs, des références et des cas limites
  (FR-020, FR-028 ; edge cases de spec.md ; R11) :
  - `modules/core/src/test/java/re/neotamia/schema/validate/ValidatorContainersTest.java` :
    US2 sc. 1 (`$.servers[2].port`, `wrong-type`, `ERROR`, `integer`, `"abc"`) ; US2 sc. 2 et SC-003
    (une anomalie de chaque catégorie core exprimable en donnée générique, à des profondeurs
    variées dont des éléments de liste → exactement ce nombre d'anomalies, dans l'ordre du contrat
    report-format « Ordre et non-cascade ») ; tuple de mauvaise taille → `invalid-size` ; taille de
    liste et de dictionnaire ; ensemble : `duplicate` sur le second élément, égalité JSON (`1` et
    `1.0`) ; dictionnaire ; clé de `Map` non textuelle → `wrong-type` au chemin du dictionnaire
    (écart E10) ; références : un document construit dans le test, `define("Server", …)` et une liste
    de `ref("Server")`, valide chaque serveur contre la définition ; une référence non `nullable` vers
    une définition `nullable`, avec la donnée `null` → `missing-value` (règle d'écriture de R9) ; une
    référence non `nullable` vers une définition `AnySchema`, avec la donnée `null` → `missing-value` à
    la référence (contrat json-schema-output, « Référence vers une définition qui accepte `null` ») ;
  - `modules/core/src/test/java/re/neotamia/schema/validate/ValidatorEdgeCaseTest.java` : liste qui
    se contient elle-même → une anomalie `cyclic-value`, `found` = `list (cycle to $.a)`, sous
    `assertTimeoutPreemptively` ; même chose pour une `Map` ; liste et objet imbriqués sur 100 000
    niveaux → pas de `StackOverflowError`, rapport correct ; 10 000 anomalies indépendantes → toutes
    rapportées ; un non-fini dans la donnée (`Double.NaN` → `found` `NaN`,
    `Double.POSITIVE_INFINITY` → `Infinity`, `Float.NEGATIVE_INFINITY` → `-Infinity`) → `wrong-type`,
    sans `NumberFormatException` ; `validate(null)` sur
    une racine non `nullable` → `missing-value` en `$` ;
    `Validator.of(null)` lève `NullPointerException` ; un même `Validator` utilisé par 8 fils en
    parallèle donne 8 rapports égaux.

  **Rouge attendu** : `./gradlew :modules:core:test --tests '*ValidatorContainersTest*' --tests '*ValidatorEdgeCaseTest*'`
  échoue (assertions ; le code compile). Dépend de T045.
- [ ] T047 [US2] Seconde étape verte : compléter
  `modules/core/src/main/java/re/neotamia/schema/internal/Traversal.java` pour `ArraySchema`,
  `TupleSchema`, `MapSchema` et `RefSchema` (résolution par le document), avec l'ensemble d'identité
  des conteneurs du chemin courant pour `cyclic-value` ; Javadoc de
  `modules/core/src/main/java/re/neotamia/schema/validate/Validator.java` : jamais d'exception pour
  une donnée, chemin d'une clé non textuelle (E10). **Fait quand** :
  `./gradlew :modules:core:test --tests '*ValidatorTest*' --tests '*ValidatorContainersTest*' --tests '*ValidatorEdgeCaseTest*'`.
  Dépend de T046.
- [ ] T048 [US2] Contrôle des défauts au `build()` du document (data-model.md `SchemaDocument`,
  règle 3 ; data-model.md `Metadata.defaultValue` ; FR-006), test d'abord :
  1. Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaDocumentDefaultsTest.java` : défaut
     `"abc"` sur un entier → `InvalidSchemaException` avec emplacement ; défaut `25565.0` sur un
     entier → accepté (avertissement toléré) ; défaut `null` sur une forme non `nullable` → refusé ;
     défaut d'une propriété dont la forme est une référence → vérifié contre la définition ;
     `SchemaDocument.of(schema)` vérifie aussi. **Rouge attendu** : les cas « refusé » ne lèvent rien.
  2. Brancher la règle 3 dans `SchemaDocument.Builder.build()` de
     `modules/core/src/main/java/re/neotamia/schema/SchemaDocument.java`, par `Traversal` avec les
     gravités par défaut.

  **Fait quand** : `./gradlew :modules:core:test` sort avec le code 0 (dont les golden de US1 :
  leurs défauts sont conformes, T030). Dépend de T047.
- [ ] T049 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/IntegratorReportTest.java`
  (FR-027, contrat report-format « Catégories d'intégrateur ») : une anomalie `test:custom` construite
  par `Anomaly.builder(…)`, fusionnée avec le rapport du validateur sous un préfixe ; `format()` du
  rapport fusionné ; une catégorie d'intégrateur remplacée par `ValidationOptions`. Ce test fixe le
  contrat : il peut être vert dès sa création. **Fait quand** :
  `./gradlew :modules:core:test --tests '*IntegratorReportTest*'`. Dépend de T048.
- [ ] T050 [US2] Comparer les verdicts à networknt (SC-002, R2). **Dépend aussi de US1 (T035).**
  - Ajouter à `modules/core/src/test/java/re/neotamia/schema/fixtures/SampleModels.java` le cas
    `formats` (une propriété par `StringFormat`).
  - Créer les jeux de données `modules/core/src/test/resources/datasets/<cas>/valid/*.json` et
    `modules/core/src/test/resources/datasets/<cas>/invalid/*.json` pour les cas `example`,
    `all-shapes`, `numbers`, `formats` et `local-formats` : au moins trois fichiers valides par cas
    (dont `numbers/valid/decimal-for-integer.json`, valide avec un avertissement), et dans
    `invalid/` un fichier par catégorie que le modèle peut déclencher, nommé par son code
    (`wrong-type.json`, …), dont `all-shapes/invalid/missing-value.json` : `null` sur la référence
    non `nullable` vers la définition `nullable`, que networknt refuse sur le schéma écrit.
  - Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ReferenceVerdictTest.java` : pour
    chaque cas de `SampleModels.all()` qui a un dossier de données, et chaque fichier, `Validator.of(doc).validate(JsonFixtures.read(…)).isSuccess()` == verdict de
    networknt sur `SchemaWriter.draft07().toJson(doc)` et le texte du fichier ; contrôle de cohérence :
    `valid/` donne un succès et `invalid/` un échec. Les exclusions sont listées en tête avec leur
    raison (écart E6 : `uuid` invalide exclu de la comparaison draft-07 seulement, si networknt y
    diverge).

  **Fait quand** : `./gradlew :modules:core:test --tests '*ReferenceVerdictTest*'`, et la liste des
  exclusions est rapportée dans le journal de la tâche. Dépend de T049.
  **Commit (T036 à T050)** : `feat(core): validate generic data and report anomalies`.

**Checkpoint** : US2 est livrable : le format du rapport, contrat de NTConfig, est figé par les
tests.

---

## Phase 5: User Story 3 - Choisir le dialecte 2020-12 (Priority: P2)

**Goal** : le même modèle écrit en 2020-12, seuls les mots-clés de dialecte changent (FR-010,
FR-011, FR-016 ; contrat json-schema-output « Dialectes »).

**Independent Test** (spec.md) : modèle couvrant références, tuples et contraintes écrit dans les
deux dialectes ; chaque sortie valide contre son méta-schéma ; verdicts tiers identiques :
`./gradlew :modules:core:test --tests '*DialectTest*' --tests '*MetaSchemaConformanceTest*' --tests '*ReferenceVerdictTest*'`.

- [ ] T051 [P] [US3] Écrire à la main
  `modules/core/src/test/resources/golden/{example,all-shapes,metadata,numbers,escaping,local-formats,ref-neighbors}.2020-12.json`
  à partir des golden draft-07, en n'appliquant que le tableau « Dialectes » du contrat
  json-schema-output : `$schema`, `$defs`, `#/$defs/…`, `prefixItems` + `items: false`,
  `deprecated: true` + `deprecationMessage`, `$ref` avec voisins directs (sauf l'exclusion de `null`,
  qui garde `allOf`). **Fait quand** :
  `for f in modules/core/src/test/resources/golden/*.2020-12.json; do jq empty "$f"; done`. Dépend
  de US1.
- [ ] T052 [US3] Écrire `modules/core/src/test/java/re/neotamia/schema/write/DialectTest.java`, qui
  doit être rouge : chaque cas de T031 en 2020-12 == golden ; US3 sc. 1 : `$defs` et
  `$schema` 2020-12 sur `example` ; US3 sc. 2 : `SchemaWriter.of(Dialect.defaultDialect())` écrit
  draft-07 ; FR-011 : pour chaque cas, les deux arbres sont égaux après normalisation des seuls
  mots-clés de dialecte (renommer `$defs`, réécrire les références, ramener la forme tuple et
  l'obsolescence, retirer `$schema`). **Rouge attendu** : `UnsupportedOperationException` (T035).
  Dépend de T051.
- [ ] T053 [US3] Implémenter le dialecte 2020-12 dans
  `modules/core/src/main/java/re/neotamia/schema/internal/TreeWriter.java` (retirer
  l'`UnsupportedOperationException` de T035), et étendre
  `modules/core/src/test/java/re/neotamia/schema/write/MetaSchemaConformanceTest.java` pour écrire
  aussi chaque document de `SampleModels.all()` en 2020-12 (les golden 2020-12 sont déjà découverts par
  listage). **Fait quand** :
  `./gradlew :modules:core:test --tests '*DialectTest*' --tests '*MetaSchemaConformanceTest*'`
  (SC-001 dans les deux dialectes). Dépend de T052.
- [ ] T054 [US3] Étendre `modules/core/src/test/java/re/neotamia/schema/validate/ReferenceVerdictTest.java`
  à 2020-12 (US3 sc. 3) : pour chaque fichier, verdict networknt draft-07 == verdict networknt
  2020-12 == `isSuccess()`. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ReferenceVerdictTest*'`. Dépend de T053 et de T050.
  **Commit (T051 à T054)** : `feat(core): write schemas in the 2020-12 dialect`.

**Checkpoint** : US3 est livrable ; le défaut reste draft-07.

---

## Phase 6: User Story 4 - Définitions partagées et formes récursives (Priority: P2)

**Goal** : définitions nommées toujours écrites et référencées, instances anonymes réutilisées
extraites sous un nom déterministe, formes récursives écrites et validées (FR-005, FR-015, FR-028 ;
R9).

**Independent Test** (spec.md) : un nœud récursif écrit avec une référence et sans duplication ; une
donnée imbriquée sur 50 niveaux validée :
`./gradlew :modules:core:test --tests '*DefinitionsTest*' --tests '*RecursiveValidationTest*'`.

- [ ] T055 [US4] Ajouter à `modules/core/src/test/java/re/neotamia/schema/fixtures/SampleModels.java`
  les cas suivants, et écrire à la main leurs golden
  `modules/core/src/test/resources/golden/{definitions-named,definitions-extracted,extraction-scope,recursive}.{draft-07,2020-12}.json`,
  et les ajouter à `SampleModels.all()` :
  - `definitions-named` : une définition nommée utilisée à trois endroits (US4, scénario « forme
    utilisée à trois endroits »), une nommée utilisée une fois (scénario « définition nommée utilisée
    une seule fois »), une jamais référencée (écrite quand même, contrat json-schema-output
    « Définitions ») ;
  - `definitions-extracted` : une même instance anonyme utilisée sous `servers.items` et
    `backups.items` (extraite sous `servers.items`) ; une définition explicite nommée `servers.items`
    qui force le suffixe `-2` ; une clé `my key` qui donne `_` dans le nom généré ; deux instances
    distinctes mais égales, écrites en ligne (scénario « deux formes anonymes distinctes mais
    identiques ») ; une instance réutilisée à l'intérieur d'une définition nommée
    (`Server.properties.tags`) ; définitions générées après les nommées ;
  - `extraction-scope` (portée de l'extraction : toute forme sauf `RefSchema`, même instance
    anonyme rencontrée au moins deux fois) : une même instance de `StringSchema` et une même
    instance d'`EnumSchema`, chacune utilisée deux fois → extraites ; une même instance de
    `RefSchema` utilisée deux fois → jamais extraite, chaque usage reste un `$ref` vers sa
    définition ;
  - `recursive` : `Node = object { name: string, children: list(ref(Node)) }`, racine `ref(Node)`.

  **Fait quand** : `./gradlew :modules:core:compileTestJava` et `jq empty` sur les huit fichiers.
  Dépend de US3.
- [ ] T056 [US4] Écrire `modules/core/src/test/java/re/neotamia/schema/write/DefinitionsTest.java`,
  qui doit être rouge : les quatre cas de T055 == golden dans les deux dialectes ; nombre de `$ref`
  et de définitions compté dans l'arbre (1 définition, 3 références) ; un modèle construit deux fois
  donne les mêmes noms générés (FR-015) ; le cycle de références sans conteneur reste refusé
  (renvoi à `SchemaDocumentTest`, T028). **Rouge attendu** : `definitions-extracted` diffère de son
  golden (instances écrites en ligne). Dépend de T055.
- [ ] T057 [US4] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/RecursiveValidationTest.java`
  (US4, scénario « forme récursive » ; FR-028) : sur `recursive`, une donnée imbriquée sur 50
  niveaux avec une anomalie au fond porte le chemin complet
  (`$.children[0].children[0]…name`, 50 segments `children[0]`) ; une donnée de 100 000 niveaux se
  termine sans `StackOverflowError`. Ce test peut être vert dès sa création (le validateur résout
  les références depuis T047) : il fixe FR-028 sur un modèle récursif. **Fait quand** :
  `./gradlew :modules:core:test --tests '*RecursiveValidationTest*'`. Dépend de T055.
- [ ] T058 [US4] Créer `modules/core/src/main/java/re/neotamia/schema/internal/DefinitionPlanner.java`
  (parcours racine puis définitions dans l'ordre, propriétés dans l'ordre du modèle ; portée : toute
  forme sauf `RefSchema`, même instance anonyme rencontrée au moins deux fois, comptée par
  identité ; nom = chemin de la première occurrence joint par `.`, caractères hors
  `[A-Za-z0-9._-]` remplacés par `_`, suffixes `-2`, `-3`… ; R9) et le brancher dans
  `modules/core/src/main/java/re/neotamia/schema/internal/TreeWriter.java`. **Fait quand** :
  `./gradlew :modules:core:test --tests '*DefinitionsTest*' --tests '*MetaSchemaConformanceTest*'`.
  Dépend de T056.
- [ ] T059 [US4] Ajouter le jeu de données `modules/core/src/test/resources/datasets/recursive/{valid,invalid}/*.json`
  et `definitions-extracted`, couverts par `ReferenceVerdictTest` dans les deux dialectes.
  **Fait quand** : `./gradlew :modules:core:test` sort avec le code 0. Dépend de T058.
  **Commit (T055 à T059)** : `feat(core): extract shared definitions and support recursive shapes`.

**Checkpoint** : US4 est livrable ; les modèles réels de NTConfig (sections réutilisées, arbres)
s'écrivent sans duplication.

---

## Phase 7: User Story 5 - API idiomatique Kotlin (Priority: P3)

**Goal** : le DSL du contrat kotlin-dsl, qui n'appelle que des builders du core (constitution II ;
FR-031).

**Independent Test** (spec.md) : le même schéma décrit par l'API Java et par le DSL donne la même
sortie ; un projet qui n'utilise que le core n'a pas le runtime Kotlin :
`./gradlew :modules:kotlin:test`, puis les commandes de T063.

- [ ] T060 [US5] Écrire `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/DslEquivalenceTest.kt`,
  qui doit être rouge (US5 sc. 1 ; contrat kotlin-dsl « Vérifications ») : pour l'exemple du contrat
  kotlin-dsl et pour les cas golden du core (`example`, `all-shapes`, `metadata`, `numbers` avec
  `bigInteger`, `escaping`, `local-formats`, `ref-neighbors`, `definitions-named`, `recursive`),
  reconstruits en Kotlin (le module n'a pas accès aux classes de test du core), le document est
  construit deux fois : par le DSL, et par les builders Java (`Schemas.…`) appelés depuis Kotlin.
  `doc.toJson()` et `doc.toJson(Dialect.DRAFT_2020_12)` sont identiques entre les deux, et égaux au
  golden `modules/core/src/test/resources/golden/<cas>.<dialecte>.json` (lu par chemin relatif au
  module, `../core/src/test/resources/golden/`). Le cache de build étant actif, déclarer ce
  dossier comme entrée du test dans `modules/kotlin/build.gradle.kts` :
  `tasks.test { inputs.dir(layout.projectDirectory.dir("../core/src/test/resources/golden")).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("coreGolden") }`
  (sinon un golden modifié ne relance pas le test). **Rouge attendu** : ne compile pas
  (`schemaDocument` absent). Dépend de US1, US3 et US4 (golden 2020-12 et cas de définitions).
- [ ] T061 [US5] Écrire `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/DslMetadataTest.kt`,
  qui doit être rouge : `default = null` affecté donne `hasDefault()` ; non affecté, pas de défaut ;
  `deprecated = ""` donne le message `Deprecated.` ; `nullable = true` ; `extension(…)` dans l'ordre ;
  `obj { open() }`, `additional(…)`, `allowExtra(…)` ; `doc.validate(data, validationOptions { severity(Category.UNKNOWN_KEY, Severity.WARNING) })`
  == `Validator.of(doc, options).validate(data)` ; `doc.toTree()` == `SchemaWriter.draft07().toTree(doc)` ;
  `schema { string(minLength = 1) }` == `Schemas.string().minLength(1).build()` ;
  `schemaDocument { id = "https://example.com/x.json"; root(obj {}) }` écrit `$id` et
  `SchemaDocument.id()` vaut cette URI ; sans `id`, pas de `$id`.
  **Rouge attendu** : ne compile pas. Dépend de T060.
- [ ] T062 [US5] Implémenter le DSL du contrat kotlin-dsl, KDoc sur chaque symbole public :
  `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/SchemaDsl.kt` (`SchemaDsl`,
  `schemaDocument`, `schema`, `DocumentScope`), `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Builders.kt`
  (`ShapeFactory`, `MetaScope`, `ObjectScope`), `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Extensions.kt`
  (`toJson`, `toTree`, `validate`, `validationOptions`). Chaque fonction appelle exactement un
  builder du core. Supprimer `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/ModuleSmokeTest.kt`.
  KDoc : `explicitApi()` impose une visibilité explicite mais ne vérifie pas la présence de KDoc ;
  relire que chaque déclaration `public` des trois fichiers est précédée d'un bloc `/** … */`, et le
  noter dans le journal de la tâche. La vérification par Dokka reste différée (plan, « Points
  ouverts »).
  **Fait quand** : `./gradlew :modules:kotlin:build` sort avec le code 0, et la relecture KDoc est
  faite. Dépend de T060 et T061.
- [ ] T063 [US5] Vérifier l'isolation (US5 sc. 2 ; SC-004) :
  `./gradlew :modules:core:dependencies --configuration runtimeClasspath` affiche `No dependencies` ;
  `./gradlew :modules:core:generatePomFileForMavenPublication :modules:kotlin:generatePomFileForMavenPublication`,
  puis `grep -c '<dependencies>' modules/core/build/publications/maven/pom-default.xml` affiche `0`
  et le POM du module Kotlin déclare `ntschema-core` et `kotlin-stdlib`.
  **Fait quand** : les trois constats. Dépend de T062.
  **Commit (T060 à T063)** : `feat(kotlin): add the Kotlin schema DSL`.

**Checkpoint** : US5 est livrable ; le core reste sans runtime Kotlin.

---

## Phase 8: Polish & Cross-Cutting Concerns

- [ ] T064 Mesurer la validation (SC-006), sans l'agent JaCoCo, qui fausse les temps :
  - `modules/core/src/test/java/re/neotamia/schema/validate/ValidationPerformanceTest.java`, annoté
    `@Tag("performance")` : une donnée de 10 000 valeurs (1 000 objets de 10 propriétés de formes
    variées), 20 validations d'échauffement, puis médiane de 5 mesures `System.nanoTime()` < 100 ms ;
  - `modules/core/build.gradle.kts` : `tasks.test { useJUnitPlatform { excludeTags("performance") } }`,
    et une tâche `performanceTest` (type `Test`, mêmes `testClassesDirs` et `classpath` que `test`,
    `useJUnitPlatform { includeTags("performance") }`, JaCoCo désactivé par
    `extensions.configure<JacocoTaskExtension> { isEnabled = false }`), branchée sur `check`.

  Si le test échoue, profiler `Traversal` avant de toucher au seuil. **Fait quand** :
  `./gradlew :modules:core:performanceTest` sort avec le code 0, et
  `./gradlew :modules:core:test --tests '*ValidationPerformanceTest*'` ne l'exécute pas (Gradle
  échoue alors avec « No tests found for given includes » : c'est le résultat attendu). Dépend de
  T059 (file du core).
  **Commit** : `test(core): measure validation time on 10 000 values`.
- [ ] T065 [P] Réécrire `README.md` (fichier exclu de la synchronisation ; aujourd'hui le texte du
  template) pour SC-005 : ce qu'est NTSchema, coordonnées `re.neotamia.schema:ntschema-core` et
  `re.neotamia.schema:ntschema-kotlin`, un exemple Java d'une vingtaine de clés qui décrit, écrit et
  valide, le même en Kotlin, la forme du rapport (`format()`), le choix du dialecte, les liens vers
  `specs/001-schema-model-validation/contracts/`. **Fait quand** :
  `grep -q 'SchemaWriter' README.md && grep -q 'schemaDocument' README.md`. Dépend de US5.
- [ ] T066 Écrire `modules/core/src/test/java/re/neotamia/schema/ReadmeExampleTest.java` : le
  code Java de l'exemple du README, recopié à l'identique, compile, s'écrit en draft-07 valide et
  valide une donnée de démonstration avec le rapport attendu. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ReadmeExampleTest*'`. Dépend de T065.
  **Commit (T065, T066)** : `docs(readme): describe NTSchema with a runnable example`.
- [ ] T067 Vérifier la Javadoc publiée : `./gradlew :modules:core:javadoc :modules:kotlin:javadocJar`.
  **Fait quand** : code de sortie 0 (doclint strict de T005) et
  `test ! -e modules/core/build/docs/javadoc/re/neotamia/schema/internal`. Le JAR Javadoc du module
  Kotlin reste vide sans Dokka (différé, plan « Points ouverts ») ; la KDoc est relue par T062.
  Dépend de US5.
- [ ] T068 [P] Mettre à jour `specs/001-schema-model-validation/quickstart.md` §1 (écart E12) :
  la commande POM devient
  `./gradlew :modules:core:generatePomFileForMavenPublication :modules:kotlin:generatePomFileForMavenPublication`,
  la publication étant activée par `ntschema-publish` ; vérifier que la ligne SC-006 y est bien
  `./gradlew :modules:core:performanceTest` (T064, déjà en place) et noter les exclusions de verdict
  retenues par T050 (écart E6). **Commit** : `docs(specs): align the quickstart with the synced build`.
  Dépend de T063.
- [ ] T069 Dérouler [quickstart.md](quickstart.md) §1 et §2 (§3, essai manuel dans VS Code,
  facultatif). **Fait quand** : chaque commande donne le résultat attendu ; noter tout écart dans la
  PR. Dépend de T064 à T068.
- [ ] T070 Vérification complète de `modules/core` et `modules/kotlin` : `./gradlew spotlessApply build` puis
  `git log --format=%s main..HEAD | grep -vE '^(feat|fix|docs|test|build|ci|chore|refactor)(\([a-z0-9-]+\))?!?: '`
  ne doit rien afficher. **Fait quand** : code de sortie 0 et aucune ligne. Dépend de T069.

---

## Dependencies & Execution Order

### Phases

| Phase | Dépend de | Bloque |
|---|---|---|
| 1 Setup (T001 à T011) | #3 déjà dans `main` (T001) | tout |
| 2 Foundational (T012 à T029) | 1 ; T010 avant T016 et T028 | 3 à 7 |
| 3 US1 (T030 à T035) | 2 | 4 (même source set), T050, 5, 6, 7 |
| 4 US2 (T036 à T050) | 3 (file du core) ; T050 utilise l'écrivain de T035 | 5, 6, 7, 8 |
| 5 US3 (T051 à T054) | 4 | 6 |
| 6 US4 (T055 à T059) | 5 (golden dans les deux dialectes) | 7, T064 |
| 7 US5 (T060 à T063) | 3 à 6 | 8 |
| 8 Polish (T064 à T070) | 6 (T064) ; 7 (T065 à T070) | — |

US1 et US2 sont indépendantes **fonctionnellement** (US2 n'utilise l'écrivain qu'en T050), mais
partagent le source set de test du core : elles s'exécutent l'une après l'autre.

### Chemin critique

Le core n'a qu'un source set de test : ses tâches de code s'enchaînent dans l'ordre des numéros,
T012 → T013 → T015 → T016 → … → T059 → T064 (T014, T031, T051 sont des ressources, à fournir avant
la tâche qui les lit). Viennent ensuite le module Kotlin (T060 → T061 → T062 → T063), puis
T065 → T066 → T067 → T068 → T069 → T070. Avant : T001 → T003 → T005 → T006 → T007 → T008 → T009
→ T011.

### Within each story

Test rouge, puis types et implémentation, puis vérification du module, puis commit. Les golden sont
écrits avant l'écrivain qui doit les produire.

### Parallel Opportunities

Seuls les ressources, les documents et un autre module sortent de la file du core.

- Phase 1 : T003 ∥ T004 (catalogue et premiers fichiers du core, sans compilation commune) ;
  T009 ∥ T010 (documents).
- Phase 2 : T014 (ressources de référence) pendant T012, T013 ; il doit être fini avant T015.
- US1 : T031 (golden draft-07) dès T030, pendant T032 à T034 ; il doit être fini avant T035.
- US3 : T051 (golden 2020-12) pendant la fin de US2 ; il doit être fini avant T052.
- Polish : T065 ∥ T068 (documents) ; T066 attend T065.

## Parallel Example: Phase 1 et Phase 2

```text
Agent A (build, puis code du core) : T001 → T003 → T005 → T006 → T007 → T008 → T011 → T012 → T013 → T015 → T016 → … → T029
Agent B (fichiers indépendants)    : T004 (après T001, avant T005) ; T009, T010 (documents) ; T014 (ressources, avant T015)
```

## Parallel Example: User Story 1 et User Story 2

```text
Agent A (code du core) : T030 → T032 → T033 → T034 → T035 → T036 → T037 → … → T050
Agent B (golden)       : T031 (après T030, avant T035) ; puis T051 (avant T052)
```

## Parallel Example: User Stories 3 à 5

```text
Agent A (code du core)  : T052 → T053 → T054 → T055 → … → T059 → T064
Agent B (module Kotlin) : T060 → T061 → T062 → T063 (après T059 : golden et cas de US4)
Agent C (documents)     : T065, T068 (après T063)
```

## Implementation Strategy

### MVP First (User Story 1 only)

1. Phases 1 et 2.
2. Phase 3 (US1) : un schéma draft-07 conforme et déterministe. Arrêt sur
   `./gradlew :modules:core:test`.

### Incremental Delivery

1. MVP (US1), puis US2 : les deux P1 ensemble forment la première livraison utile à NTConfig
   (génération pour l'éditeur et format du rapport figé, avec les verdicts de T050).
2. US3 (2020-12), puis US4 (définitions et récursion), puis US5 (DSL Kotlin), puis Polish.
3. Chaque phase se termine par un état vert et commité, relisible seul.

## Notes

- Relecture : à chaque checkpoint, relire le diff de la phase contre le contrat cité, et vérifier
  que les « Rouge attendu » ont bien été constatés (journal de la tâche).
- T064 mesure un temps, hors JaCoCo : sur une CI lente, le seuil de SC-006 peut être dépassé sans
  régression. Ne pas assouplir le seuil sans décision ; le signaler.
- La PR vers `main` est une décision séparée ; #3 y est déjà fusionnée (commit de squash
  `fd8d8ae`, E4) et la branche est basée sur ce `main` (T001).
