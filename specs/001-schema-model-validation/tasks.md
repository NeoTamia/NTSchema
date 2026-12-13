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

- **JDK** : un JDK 17 ou plus suffit pour lancer `./gradlew` (Gradle 9.7.1). Le démon tourne sur le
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
  par le code qu'ils testent. La régénération (`-Dntschema.golden.update=true`, T013) ne sert qu'à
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

- **[P]** : parallélisable (fichiers différents, aucune dépendance sur une tâche non terminée).
- **[USn]** : user story de `spec.md`.

## Écarts relevés entre les documents

Constatés en préparant cette liste. Les tâches appliquent la lecture indiquée ; un écart marqué
**à trancher** DOIT être confirmé par le mainteneur avant la tâche citée.

- **E1 — Build du plan contre synchronisation du template (PR #3).** Le plan remplace
  `ntschema-build` par deux conventions et y place JUnit 6, `-Xlint:all -Werror`, `-Xdoclint:all`,
  `Automatic-Module-Name`, un groupe uniforme, `api(kotlin("stdlib"))`, et retire Shadow du catalogue
  et de `buildSrc`. La synchronisation apporte six conventions partagées mot pour mot avec le template
  (`ntschema-java`, `-kotlin`, `-kotlin-provided`, `-kotlin-tests`, `-application`, `-publish`) :
  BOM JUnit 5.14.5 en dur, groupe `re.neotamia.schema.core` pour `:modules:core`, stdlib en
  `implementation`, Shadow gardé pour `ntschema-application` (qu'aucune bibliothèque n'applique),
  publication opt-in. Lecture appliquée : conventions du template inchangées, réglages NTSchema dans
  les scripts de module (T005, T008), Shadow conservé (aucun fat JAR pour les bibliothèques,
  constitution respectée).
- **E2 — Formatage des tests.** R13 et le plan incluent les tests dans Spotless ; `ntschema-java`
  les exclut (`targetExclude("**/src/test/**")`). Lecture appliquée : les réintégrer depuis les
  scripts de module (T005, T008) ; si c'est impossible sans toucher `ntschema-java`, s'arrêter et le
  signaler (**à trancher**).
- **E3 — Constitution.** « Contraintes techniques » cite le plugin `ntschema-build`, supprimé par la
  synchronisation. Amendement PATCH dans une PR dédiée (T010).
- **E4 — PR #3 seule casse le build.** `modules/core/build.gradle.kts` y applique encore
  `ntschema-build`, supprimé, et `Main.kt` (Kotlin) échouerait à `checkNoKotlinInMain`. Corrigé par
  T004 et T005.
- **E5 — Chemins du JSON-Schema-Test-Suite.** R3 cite `tests/draft7/optional/format/*.json` ; la
  branche `main` du dépôt a été réorganisée (`validation/tests/format-*.json`). L'ancienne
  organisation existe au tag `Test-JSON-Schema-Acceptance-1.041` (commit `5bef592888462794ddcf1cc4fd7921116f1042ea`),
  épinglé par T014. À ce tag, `draft7/optional/format/` n'a pas de `uuid.json`.
- **E6 — `uuid` en draft-07 (à trancher).** `uuid` n'est pas un format de draft-07 : un validateur
  draft-07 peut l'ignorer, alors que NTSchema le vérifie (R7). Si networknt l'ignore en draft-07, un
  UUID invalide donne deux verdicts différents (SC-002). Lecture appliquée par T050 : constater, et
  si l'écart existe, exclure ce cas en draft-07 seulement, avec un commentaire qui renvoie à E6.
  Alternative à trancher : écrire `uuid` en `pattern` en draft-07 (change le contrat
  json-schema-output).
- **E7 — Ordre du rapport.** R11 range les clés inconnues avant les enfants ;
  le [contrat report-format](contracts/report-format.md#ordre-et-non-cascade) et FR-021 les mêlent aux
  enfants dans l'ordre de la donnée. Lecture appliquée : le contrat (T044).
- **E8 — Écriture des grands nombres (à trancher).** La règle (R6, json-schema-output « Texte JSON »)
  écrit toute valeur **entière** en chiffres, sans exposant ; l'exemple `1.5E+300` est pourtant une
  valeur entière. Lecture appliquée : la règle ; T016 ne teste pas `1.5E+300` tant que ce n'est pas
  tranché, et teste la notation scientifique sur une valeur non entière (`1.5E-7`).
- **E9 — Format de `InvalidSchemaException.location()` pour la racine.** data-model ne donne qu'un
  exemple sous une définition (`definitions.Server.properties.port`) ; R9 nomme la racine sans
  préfixe (`servers.items`). Lecture appliquée : l'exemple est testé à l'identique ; pour la racine,
  T028 vérifie seulement que l'emplacement se termine par le chemin dans la forme (`servers.items`).
- **E10 — Chemin d'une clé de `Map` non textuelle.** report-format la classe en `wrong-type` sans
  fixer son chemin (une clé non textuelle ne peut pas être un `PathSegment.Key`). Lecture appliquée :
  le chemin du dictionnaire, documenté dans la Javadoc de `Validator` ; T044 vérifie catégorie et
  `found` seulement.
- **E11 — Obsolescence.** data-model décrit `Metadata.deprecation` (`Optional<String>`) ;
  contrat java-api expose `deprecated()` et `deprecationMessage()`. Lecture appliquée : le contrat
  (normatif) ; `deprecated()` sans message enregistre `Deprecated.` (json-schema-output
  « Métadonnées »).
- **E12 — Mineurs.** L'arborescence du plan omet `SchemaBuilder.java` (exigé par le contrat
  java-api) : T025 le crée. La commande POM de quickstart
  (`generatePomFileForMavenJavaPublication -Ppublish`) n'existe plus après la synchronisation :
  T068 la remplace. Les scénarios de US4 sont numérotés 1, 3, 4, 2 dans spec.md : les tâches les
  citent par leur contenu.

---

## Phase 1: Setup (build)

**Purpose** : la synchronisation du template intégrée, un core Java pur sans dépendance
d'exécution, un module Kotlin vide, `AGENTS.md` et la constitution cohérents. Plan, « Build :
étapes » 1 à 7, et R1, R13.

- [ ] T001 Intégrer la synchronisation du template (PR NeoTamia/NTSchema#3, branche
  `chore/template-sync`) avant toute modification du build. La branche
  `spec/001-schema-model-validation` n'est pas poussée : la rebaser est sans risque.
  1. `git fetch origin`.
  2. Si #3 est fusionnée dans `main` : `git rebase origin/main`. Sinon :
     `git rebase origin/chore/template-sync` ; quand #3 sera fusionnée, rebaser sur `origin/main`
     (`git rebase --onto origin/main origin/chore/template-sync` si la fusion est un squash).
  3. Aucun conflit attendu : la branche n'ajoute que `specs/`, `.specify/`, `.claude/` et `.agents/`.
  4. Relire `git diff main origin/chore/template-sync --stat` : les chemins des tâches suivantes
     supposent cette organisation.

  **Fait quand** : `test -f buildSrc/src/main/kotlin/ntschema-publish.gradle.kts && test ! -e buildSrc/src/main/kotlin/ntschema-build.gradle.kts`,
  et `git diff origin/chore/template-sync HEAD -- buildSrc build.gradle.kts settings.gradle.kts gradle.properties gradle`
  est vide. État attendu, à ne pas corriger ici : `./gradlew help` échoue sur
  `Plugin [id: 'ntschema-build'] was not found` (écart E4, corrigé par T005).
- [ ] T002 Vérifier l'environnement : `./gradlew --version` affiche `Gradle 9.7.1` et une ligne
  `Daemon JVM` qui exige Java 21 (`gradle/gradle-daemon-jvm.properties`). **Fait quand** : les deux valeurs sont constatées.
  Dépend de T001.
- [ ] T003 Compléter `gradle/libs.versions.toml` (plan, étape 1 ; R2, R13), en gardant les noms en
  camelCase des clés existantes et toutes les clés du template (dont `shadow`, écart E1) :
  - `[versions]` : `junit` = dernière 6.x stable, `networknt` = dernière 3.x stable, `jackson` = la
    version de Jackson 3 qu'amène cette version de networknt. Vérifier sur Maven Central au moment de
    la tâche (`curl -s https://repo1.maven.org/maven2/com/networknt/json-schema-validator/maven-metadata.xml`,
    idem pour `org/junit/junit-bom`). Constat du 2026-12-13 : `3.0.9` et `6.1.3`. S'il n'existe plus de
    3.x stable compatible Java 21, s'arrêter et le signaler.
  - `[libraries]` : `junitBom` (`org.junit:junit-bom`), `junitJupiter`
    (`org.junit.jupiter:junit-jupiter`, sans version), `junitPlatformLauncher`
    (`org.junit.platform:junit-platform-launcher`, sans version),
    `networkntJsonSchemaValidator` (`com.networknt:json-schema-validator`), `jacksonDatabind`
    (`tools.jackson.core:jackson-databind`, utilisé directement par les tests, T013).
  - Pas d'entrée Palantir : Spotless n'en exige pas.

  **Fait quand** : `grep -c 'junitBom\|networkntJsonSchemaValidator\|jacksonDatabind' gradle/libs.versions.toml`
  affiche `3`. Dépend de T001.
- [ ] T004 [P] Retirer l'exemple Kotlin du core et créer l'arborescence Java :
  `git rm modules/core/src/main/kotlin/re/neotamia/schema/core/Main.kt modules/core/src/test/kotlin/.gitkeep`.
  Créer `modules/core/src/main/java/re/neotamia/schema/package-info.java` (Javadoc du paquet : le
  modèle de schéma, renvoi aux paquets `write` et `validate`) et un test de fumée
  `modules/core/src/test/java/re/neotamia/schema/BuildSmokeTest.java` qui vérifie
  `Runtime.version().feature() == 21` (supprimé par T029). Garder
  `modules/core/src/main/resources/.gitkeep` et `modules/core/src/test/resources/.gitkeep`.
  **Fait quand** : `find modules/core -name '*.kt' | wc -l` affiche `0`. Dépend de T001.
- [ ] T005 Réécrire `modules/core/build.gradle.kts` (plan, étapes 2 et 4 ; écarts E1, E2) :
  - `plugins { id("ntschema-java"); id("ntschema-publish") }` ; garder `extra["localJarRepo"] = true` ;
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
  - Spotless : réintégrer `src/test/java/**/*.java` dans la cible Java du module (E2) ;
  - transmettre la propriété système `ntschema.golden.update` aux tests si elle est fournie
    (`-Dntschema.golden.update=true`, utilisée par T013).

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
- [ ] T007 Contre-épreuve de T006, sans commit : ajouter
  `implementation("org.jetbrains:annotations:26.0.2")` dans `modules/core/build.gradle.kts` ;
  `./gradlew :modules:core:verifyNoRuntimeDependencies` DOIT échouer en nommant
  `org.jetbrains:annotations` ; annuler avec `git checkout -- modules/core/build.gradle.kts`.
  **Fait quand** : l'échec est constaté et `git status --short modules/core` ne montre plus le
  script. Dépend de T006.
  **Commit (T003 à T007)** : `build(core): turn the core into a plain Java library`.
- [ ] T008 Créer le module Kotlin (plan, étapes 3 et 5 ; écarts E1, E2) :
  - `modules/kotlin/build.gradle.kts` : `plugins { id("ntschema-kotlin"); id("ntschema-publish") }` ;
    `extra["localJarRepo"] = true` ; `dependencies { api(projects.modules.core); api(kotlin("stdlib")); testImplementation(platform(libs.junitBom)) }`
    (`api` pour la stdlib : le POM la déclare en `compile`, contrat kotlin-dsl) ;
    `kotlin { explicitApi() }` ; manifeste `Automatic-Module-Name: re.neotamia.schema.kotlin` ;
    Spotless : réintégrer `src/test/kotlin/**/*.kt` dans la cible Kotlin du module ;
  - `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/SchemaDsl.kt` : seulement
    `@DslMarker public annotation class SchemaDsl` et sa KDoc (le reste du DSL arrive avec T062) ;
  - `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/ModuleSmokeTest.kt` : vérifie
    `SchemaDsl::class.java.isAnnotation` (supprimé par T062).

  **Fait quand** : `./gradlew :modules:kotlin:build` sort avec le code 0 ;
  `./gradlew :modules:kotlin:generatePomFileForMavenPublication` produit un POM (dans
  `modules/kotlin/build/publications/maven/pom-default.xml`) qui déclare `re.neotamia.schema:ntschema-core`
  et `org.jetbrains.kotlin:kotlin-stdlib`, tous deux en scope `compile` ; celui du core
  (`modules/core/build/publications/maven/pom-default.xml`) a le groupe `re.neotamia.schema` et
  l'artefact `ntschema-core`. Dépend de T006.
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
- [ ] T010 [P] Amender la constitution (écart E3), **dans une PR dédiée** partant de `main` après la
  fusion de #3 (règle « Governance »), pas dans cette branche : dans
  `.specify/memory/constitution.md`, « Contraintes techniques » remplace « plugin de convention
  `ntschema-build` » par les conventions réellement utilisées (`ntschema-java` pour le core,
  `ntschema-kotlin` pour le module Kotlin, `ntschema-publish` pour la publication) et décrit les
  étapes Spotless réellement configurées ; version `1.0.1` (PATCH), `Last Amended` à la date du jour.
  **Fait quand** : `grep -c 'ntschema-build' .specify/memory/constitution.md` affiche `0` sur la
  branche de la PR. Commit : `docs(constitution): list the convention plugins actually used`.
  Indépendant des autres tâches.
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

- [ ] T012 [P] Créer `modules/core/src/test/java/re/neotamia/schema/testing/Golden.java` :
  `assertMatches(String actual, String resourceName)` lit `golden/<resourceName>` en UTF-8 depuis
  les ressources de test et compare octet pour octet ; en cas d'écart, le message donne le numéro de
  la première ligne différente et les deux lignes. Avec `-Dntschema.golden.update=true`, il écrit
  `actual` dans `modules/core/src/test/resources/golden/<resourceName>` (chemin résolu depuis
  `user.dir` du module) **et échoue quand même**, pour qu'aucune régénération ne passe en silence.
  **Fait quand** : `./gradlew :modules:core:compileTestJava`. Dépend de T011.
- [ ] T013 [P] Créer `modules/core/src/test/java/re/neotamia/schema/testing/JsonFixtures.java` : lit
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
    (`5bef592888462794ddcf1cc4fd7921116f1042ea`) :
    `modules/core/src/test/resources/test-suite/draft7/optional/format/{date,time,date-time,uri,email}.json`
    (pas de `uuid.json` en draft7) et
    `modules/core/src/test/resources/test-suite/draft2020-12/optional/format/{date,time,date-time,uri,email,uuid}.json` ;
  - `modules/core/src/test/resources/test-suite/README.md` : dépôt, tag, commit, licence MIT
    (copier le fichier `LICENSE` du dépôt en `test-suite/LICENSE`).

  **Fait quand** : `find modules/core/src/test/resources/metaschemas modules/core/src/test/resources/test-suite -name '*.json' | xargs -n1 jq empty`
  sort avec le code 0, et le compte de fichiers JSON vaut `20`. Dépend de T011.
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
  `{"$schema": …, "format": "date"}`, `"2026-13-01"` est invalide dans les deux dialectes ; le test
  passe avec le réseau coupé (aucune URL `http` résolue hors des ressources).
  **Rouge attendu** : `ReferenceValidatorTest` ne compile pas. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ReferenceValidatorTest*'`. Dépend de T013 et T014.

### Utilitaires internes (R5, R6, R10)

- [ ] T016 [P] Écrire `modules/core/src/test/java/re/neotamia/schema/internal/JsonTextTest.java`,
  contrat json-schema-output « Texte JSON » et R5, R6 :
  - échappement : `"` → `\"`, `\` → `\\`, `\b \f \n \r \t` en forme courte, U+0001 et U+001F en
    `\u0001` et `\u001f` (minuscules), surrogate isolé `\uD800` en `\ud800` ; écrits tels quels :
    paire de surrogates (😀), `/`, U+007F, U+2028, U+2029, `é` ;
  - indentation de 2 espaces, `": "`, une entrée par ligne, `{}` et `[]` vides sur une ligne, `\n`
    partout, saut de ligne final ;
  - nombres, selon la valeur : `Long.MAX_VALUE` → `9223372036854775807`, `2^70` (`BigInteger`) en
    chiffres, `25565.0` (`Double`) → `25565`, `new BigDecimal("1E+3")` → `1000`,
    `new BigDecimal("1.50")` → `1.5`, `0.000001` → `0.000001`, `new BigDecimal("1.5E-7")` → `1.5E-7`.
    Pas de cas `1.5E+300` (écart E8).

  **Rouge attendu** : ne compile pas (`JsonText` absent). Dépend de T011.
- [ ] T017 Créer `modules/core/src/main/java/re/neotamia/schema/internal/JsonText.java`
  (`final`, constructeur privé) : écriture d'un arbre générique ordonné vers un `Appendable`, rendu
  d'une chaîne et d'un nombre selon T016 ; et
  `modules/core/src/main/java/re/neotamia/schema/internal/package-info.java` (« not an API »).
  **Fait quand** : `./gradlew :modules:core:test --tests '*JsonTextTest*'`. Dépend de T016.
- [ ] T018 [P] Écrire `modules/core/src/test/java/re/neotamia/schema/internal/JsonValuesTest.java`
  (data-model.md « Valeur JSON générique » ; R6) :
  - classification : `Byte`, `Short`, `Integer`, `Long`, `BigInteger` entiers ; `Float`, `Double`,
    `BigDecimal` décimaux ; `AtomicInteger`, `NaN`, `Double.POSITIVE_INFINITY` hors modèle ;
  - copie profonde pour le modèle : `Map` et `List` non modifiables, ordre d'itération conservé ;
    refus (`IllegalArgumentException`) d'une clé non textuelle, d'une valeur hors modèle, d'un
    `NaN`, d'une structure cyclique ;
  - égalité JSON : `1` == `1.0` == `new BigDecimal("1.00")` ; `"a"` ≠ `"A"` ; objets par clés et
    valeurs, ordre ignoré ; listes par ordre ;
  - égalité itérative : deux listes imbriquées sur 100 000 niveaux se comparent sans
    `StackOverflowError`.

  **Rouge attendu** : ne compile pas. Dépend de T011.
- [ ] T019 Créer `modules/core/src/main/java/re/neotamia/schema/internal/JsonValues.java`
  (classification, copie défensive, égalité JSON itérative, conversion exacte en `BigDecimal` par
  `BigDecimal.valueOf` pour `Float`/`Double`). **Fait quand** :
  `./gradlew :modules:core:test --tests '*JsonValuesTest*'`. Dépend de T018.
- [ ] T020 [P] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/PathTest.java`
  (contrat report-format « Chemin » ; R10 ; data-model.md `Path.segments` et `PathSegment`) :
  - chaque ligne du tableau du contrat, pour `toString()` et `toNormalizedPath()` ;
  - échappement dans `'…'` : `\'`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, U+0001 → `\u0001` ;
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

- [ ] T022 [P] Créer `modules/core/src/main/java/re/neotamia/schema/StringFormat.java`
  (data-model.md `StringFormat` : `DATE`, `TIME`, `DATE_TIME`, `URI`, `EMAIL`, `UUID`,
  `LOCAL_DATE_TIME`, `LOCAL_TIME`), Javadoc de chaque valeur (RFC visée, ou motif local de R7), et
  `modules/core/src/main/java/re/neotamia/schema/internal/LocalPatterns.java` : les deux motifs de
  R7, à l'octet près, partagés par l'écriture (US1) et la validation (US2).
  **Fait quand** : `./gradlew :modules:core:compileJava`. Dépend de T017.
- [ ] T023 [P] Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaBuildersTest.java`
  (contrat java-api « Formes » et « Paquet re.neotamia.schema ») :
  - pour chaque forme, chaque méthode de builder se retrouve dans l'accesseur correspondant ;
  - valeurs par défaut : data-model.md `Schema.nullable` (`false`), `ObjectSchema.additional`
    (`Closed`), `ArraySchema.unique` (`false`) ; `Schemas.set(…)` donne `unique() == true` ;
    `NullSchema.nullable()` vaut toujours `true` (data-model.md `NullSchema`) ;
  - métadonnées (data-model.md `Metadata.title`, `Metadata.description`,
    `Metadata.markdownDescription`, `Metadata.defaultValue`, `Metadata.examples`,
    `Metadata.extensions`, `Metadata.deprecation` ; écart E11) : `defaultValue(null)` donne `hasDefault() == true` et
    `defaultValue() == null` ; sans appel, `hasDefault() == false` ; `deprecated()` donne
    `deprecationMessage() == Optional.of("Deprecated.")` ; extensions dans l'ordre d'ajout ;
  - immuabilité : collections rendues non modifiables ; une `List` ou une `Map` passée en argument
    puis modifiée ne change pas la forme ;
  - `toBuilder().build()` est égal à l'original ; `equals`/`hashCode` structurels ;
    `Schemas.list(Schemas.string())` (builder) == `Schemas.list(Schemas.string().build())` ;
  - un argument `null` non permis lève `NullPointerException`.

  **Rouge attendu** : ne compile pas. Dépend de T022.
- [ ] T024 [P] Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaConstructionRulesTest.java` :
  une règle de construction de data-model.md par cas, chacune lève `InvalidSchemaException` au
  `build()` avec un message explicite (FR-006, edge cases de spec.md) :
  - data-model.md `StringSchema.minLength`, `StringSchema.maxLength` (négatif ; min > max),
    `StringSchema.pattern` (`"[a-"`), `StringSchema.format` (format local + `pattern`) ;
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
  `Metadata.examples`, `Metadata.deprecation`, `Metadata.extensions` ; copie profonde par
  `JsonValues`), `modules/core/src/main/java/re/neotamia/schema/InvalidSchemaException.java`
  (`location()`), `modules/core/src/main/java/re/neotamia/schema/Schemas.java` (fabriques).
  Ne compile qu'avec T026 et T027. Dépend de T019, T023 et T024.
- [ ] T026 [P] Créer les formes scalaires et libres, chacune `final` avec constructeur privé,
  accesseurs, `toBuilder()`, `equals`/`hashCode`/`toString`, et son `Builder` imbriqué :
  `modules/core/src/main/java/re/neotamia/schema/StringSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/IntegerSchema.java` (bornes en `BigInteger`),
  `modules/core/src/main/java/re/neotamia/schema/NumberSchema.java` (bornes en `BigDecimal`),
  `modules/core/src/main/java/re/neotamia/schema/BooleanSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/NullSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/EnumSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/AnySchema.java`. Règles : data-model.md
  `StringSchema.minLength`, `StringSchema.maxLength`, `StringSchema.pattern` (compilé par
  `java.util.regex.Pattern`, R8), `StringSchema.format`, `IntegerSchema.minimum`,
  `IntegerSchema.maximum`, `IntegerSchema.exclusiveMinimum`, `IntegerSchema.exclusiveMaximum`,
  `IntegerSchema.multipleOf`, les mêmes champs de `NumberSchema`, `EnumSchema.values`,
  `NullSchema.nullable`. Dépend de T025.
- [ ] T027 [P] Créer les formes conteneurs et la référence :
  `modules/core/src/main/java/re/neotamia/schema/ObjectSchema.java` (avec `sealed interface Additional`
  et ses records `Closed`, `Open`, `Typed`), `modules/core/src/main/java/re/neotamia/schema/ArraySchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/TupleSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/MapSchema.java`,
  `modules/core/src/main/java/re/neotamia/schema/RefSchema.java`. Règles : data-model.md
  `ObjectSchema.properties`, `ObjectSchema.additional`, `ObjectSchema.extraNames`, `ArraySchema.items`,
  `ArraySchema.unique`, `ArraySchema.minItems`, `ArraySchema.maxItems`, `TupleSchema.items`,
  `MapSchema.values`, `MapSchema.minEntries`, `MapSchema.maxEntries`, `RefSchema.name` (syntaxe
  `[A-Za-z0-9._-]+`, existence vérifiée par le document). **Fait quand** (T025 à T027) :
  `./gradlew :modules:core:test --tests '*SchemaBuildersTest*' --tests '*SchemaConstructionRulesTest*'`.
  Dépend de T025.
- [ ] T028 Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaDocumentTest.java`, qui doit
  être rouge (data-model.md `SchemaDocument`, règles 1 et 2 ; R9) :
  - data-model.md `SchemaDocument.root` : `build()` sans racine lève `InvalidSchemaException` ;
  - data-model.md `SchemaDocument.definitions` : ordre de déclaration conservé ; nom hors
    `[A-Za-z0-9._-]+` ou déclaré deux fois refusé ; une définition jamais référencée est acceptée ;
  - référence vers une définition inexistante : refusée ; sous une définition, `location()` vaut
    exactement `definitions.Server.properties.port` ; à la racine, il se termine par
    `servers.items` (écart E9) ;
  - cycle sans conteneur (`A = ref(B)`, `B = ref(A)` ; `A = ref(A)`) refusé ; `Node = object { children: list(ref(Node)) }`
    accepté ;
  - data-model.md `SchemaDocument.id` ; `SchemaDocument.of(schema)` sans définitions ;
    `resolve(ref)` rend la définition ; `toBuilder().build()` égal.

  **Rouge attendu** : ne compile pas (`SchemaDocument` absent). Dépend de T027.
- [ ] T029 Créer `modules/core/src/main/java/re/neotamia/schema/SchemaDocument.java` (règles 1 et 2
  de data-model.md `SchemaDocument` ; la règle 3 arrive avec T048). Supprimer
  `modules/core/src/test/java/re/neotamia/schema/BuildSmokeTest.java`. **Fait quand** :
  `./gradlew :modules:core:test` sort avec le code 0. Dépend de T028.
  **Commit (T022 à T029)** : `feat(core): add the immutable schema model and its builders`.

**Checkpoint** : le modèle se construit, refuse les incohérences et ne dépend de rien. US1 et US2
peuvent démarrer en parallèle.

---

## Phase 3: User Story 1 - Décrire une forme et l'écrire en JSON Schema (Priority: P1) 🎯 MVP

**Goal** : `SchemaWriter.draft07()` écrit tout modèle en draft-07, en texte déterministe et en
arbre générique (FR-010 à FR-016 pour draft-07, contrat json-schema-output).

**Independent Test** (spec.md) : dans un projet qui ne dépend que du core, construire un modèle
couvrant chaque type et chaque contrainte, l'écrire, comparer à un golden et le valider contre le
méta-schéma draft-07 :
`./gradlew :modules:core:test --tests '*SchemaWriterTest*' --tests '*MetaSchemaConformanceTest*'`.

- [ ] T030 [P] [US1] Créer `modules/core/src/test/java/re/neotamia/schema/fixtures/SampleModels.java` :
  une méthode statique par cas, qui rend un `SchemaDocument` ; le nom du cas sert de nom de golden.
  - `example` : le document de l'exemple du contrat java-api, à l'identique ;
  - `all-shapes` : une propriété par forme et par contrainte (US1 sc. 1, 3, 5 ; FR-001, FR-003,
    FR-004) : texte avec `minLength`/`maxLength`/`pattern`, chaque `StringFormat` standard, entier
    avec bornes inclusives et exclusives et `multipleOf`, décimal, booléen, nul, énumération, objet
    fermé avec `allowExtra("$schema")` (US1 sc. 2), objet ouvert, objet typé, liste, ensemble, tuple,
    dictionnaire avec `minEntries`/`maxEntries`, forme libre ; une variante `nullable` de chaque forme
    typée, de l'énumération et d'une référence ;
  - `metadata` : titre, description seule, description formatée seule, les deux (US1 sc. 4 ;
    FR-013), défaut `null` et défaut objet, exemples, `deprecated()` et `deprecated("Use x.")`,
    deux extensions (FR-008) ;
  - `numbers` : bornes `Long.MAX_VALUE`, `BigInteger` 2^70, défaut `25565.0` sur un entier, bornes
    décimales `0.5` et `0.000001` (edge cases de spec.md) ;
  - `escaping` : descriptions avec guillemets, `\`, retour à la ligne, U+0001, 😀, surrogate isolé ;
  - `local-formats` : `LOCAL_DATE_TIME` et `LOCAL_TIME` (FR-009) ;
  - `ref-neighbors` : référence avec description (règle `allOf` de R9), référence `nullable`,
    racine qui est une référence.

  **Fait quand** : `./gradlew :modules:core:compileTestJava`. Dépend de la Phase 2.
- [ ] T031 [P] [US1] Écrire à la main les golden draft-07, un par cas de T030, dans
  `modules/core/src/test/resources/golden/{example,all-shapes,metadata,numbers,escaping,local-formats,ref-neighbors}.draft-07.json`,
  en appliquant le contrat json-schema-output : correspondance des formes, tableau `nullable`,
  métadonnées, ordre des mots-clés, texte JSON, motifs de R7 pour les formats locaux, règle `allOf` /
  `anyOf` de R9. `example.draft-07.json` est la copie exacte de l'exemple du contrat. **Fait quand** :
  `for f in modules/core/src/test/resources/golden/*.draft-07.json; do jq empty "$f"; done` sort
  avec le code 0. Dépend de T030.
- [ ] T032 [US1] Écrire `modules/core/src/test/java/re/neotamia/schema/write/SchemaWriterTest.java`,
  qui doit être rouge :
  - chaque cas de T030 : `SchemaWriter.draft07().toJson(doc)` == golden (`Golden.assertMatches`) ;
  - US1 sc. 6 et FR-014 : deux écritures, et deux modèles construits deux fois, donnent le même
    texte ;
  - `writeJson(doc, new StringBuilder())` == `toJson(doc)` ;
  - FR-012 : `toTree(doc)` est non modifiable en profondeur, ses clés suivent l'ordre du contrat,
    ses nombres sont `Long`, `BigInteger` ou `BigDecimal`, et `JsonText` appliqué à l'arbre redonne
    `toJson(doc)` ;
  - `SchemaWriter.draft07().dialect() == Dialect.DRAFT_07` ; `Dialect.defaultDialect() == DRAFT_07` ;
    `Dialect.DRAFT_07.metaSchemaUri()` == `http://json-schema.org/draft-07/schema#`.

  **Rouge attendu** : ne compile pas (`SchemaWriter`, `Dialect` absents). Dépend de T031.
- [ ] T033 [P] [US1] Écrire `modules/core/src/test/java/re/neotamia/schema/write/MetaSchemaConformanceTest.java`
  (SC-001) : chaque `golden/*.draft-07.json` et chaque cas de `SampleModels` écrit en draft-07 est
  accepté par `ReferenceValidator.validateSchema`. Test paramétré (`@MethodSource`) qui découvre les
  golden par listage du dossier, pour que les cas ajoutés plus tard (US3, US4) soient couverts sans
  modification. **Rouge attendu** : ne compile pas (`SchemaWriter` absent). Dépend de T031 et T015.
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
  Dépend de T033 et T034.
  **Commit (T030 à T035)** : `feat(core): write schemas as draft-07 JSON Schema`.

**Checkpoint** : US1 est livrable seule : un tiers décrit et écrit un schéma draft-07 conforme.

---

## Phase 4: User Story 2 - Valider des données génériques et obtenir un rapport précis (Priority: P1)

**Goal** : `Validator` rend un rapport complet au format du contrat report-format, sans jamais lever
d'exception pour une donnée (FR-020 à FR-029) ; le contrôle des défauts au `build()` du document
(FR-006).

**Independent Test** (spec.md) : une donnée avec une anomalie de chaque catégorie à des profondeurs
variées, dont dans des éléments de liste, comparée à une liste attendue :
`./gradlew :modules:core:test --tests '*ValidatorTest*' --tests '*ValidationReportTest*'`.
N'a pas besoin de US1, sauf T050 (verdicts comparés à networknt sur le schéma écrit).

- [ ] T036 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/CategoryTest.java`
  (contrat report-format « Catégories » ; data-model.md `Category.code`, `Category.defaultSeverity`) :
  les treize constantes core, leur code et leur gravité par défaut, ligne par ligne du tableau ;
  `Category.of("ntconfig:precision-loss", Severity.WARNING)` accepté ; refusés
  (`IllegalArgumentException`) : `"precision-loss"` (sans espace de noms), `"NT:x"`, `"a:b:c"`, `""` ;
  égalité et `hashCode` par code ; `toString()` = code. **Rouge attendu** : ne compile pas.
  Dépend de la Phase 2.
- [ ] T037 [US2] Créer `modules/core/src/main/java/re/neotamia/schema/validate/Severity.java`
  (data-model.md `Severity`) et `modules/core/src/main/java/re/neotamia/schema/validate/Category.java`.
  **Fait quand** : `./gradlew :modules:core:test --tests '*CategoryTest*'`. Dépend de T036.
- [ ] T038 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/AnomalyTest.java`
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
- [ ] T040 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ValidationOptionsTest.java`
  (data-model.md `ValidationOptions.severityOverrides` ; FR-029) : `defaults()` rend la gravité par
  défaut de chaque catégorie ; un remplacement d'une catégorie core et d'une catégorie d'intégrateur ;
  le builder copie ses entrées. Puis créer
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationOptions.java`.
  **Rouge attendu** : ne compile pas. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ValidationOptionsTest*'`. Dépend de T037.
- [ ] T041 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/internal/FormatsTest.java`
  (FR-004, FR-009 ; R7) :
  - pour chaque fichier de `modules/core/src/test/resources/test-suite/{draft7,draft2020-12}/optional/format/`,
    chaque cas dont `data` est une chaîne : `Formats.matches(format, data) == valid` ; les cas non
    textuels sont ignorés (un format ne s'applique qu'aux textes) ; une liste d'exclusions en tête du
    test, vide au départ, où chaque entrée porte sa raison (R7 : le test suite tranche) ;
  - motifs locaux : `2026-01-01T10:00` accepté ; `2026-02-31T10:00:00` accepté ;
    `2026-13-01T10:00:00` refusé ; `2026-01-01T10:00:00Z` refusé ; `10:00:00.123456789` accepté ;
    10 chiffres de fraction refusés ; `24:00` refusé.

  **Rouge attendu** : ne compile pas. Dépend de la Phase 2.
- [ ] T042 [US2] Créer `modules/core/src/main/java/re/neotamia/schema/internal/Formats.java`
  (vérifications strictes de R7 pour les six formats standard ; formats locaux par
  `LocalPatterns`). **Fait quand** : `./gradlew :modules:core:test --tests '*FormatsTest*'`.
  Dépend de T041.
- [ ] T043 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/internal/SuggestionsTest.java`
  (R12) : `prot` → `port` ; `Hard` → `hard` (casse) ; `xyz` parmi `host, port` → aucune ; distance 3 →
  aucune ; égalités départagées par l'ordre des candidats. Puis créer
  `modules/core/src/main/java/re/neotamia/schema/internal/Suggestions.java`. **Fait quand** :
  `./gradlew :modules:core:test --tests '*SuggestionsTest*'`. Dépend de la Phase 2.
- [ ] T044 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ValidatorTest.java`,
  qui doit être rouge. Chaque assertion porte sur chemin, catégorie, gravité, `expected` et `found`
  (le message n'est vérifié que par sous-chaîne quand il porte une suggestion) :
  - US2 sc. 1 : `$.servers[2].port`, `wrong-type`, `ERROR`, `integer`, `"abc"` ;
  - US2 sc. 2 et SC-003 : une donnée avec une anomalie de chaque catégorie core exprimable en
    donnée générique, à des profondeurs variées dont des éléments de liste → exactement ce nombre
    d'anomalies, dans l'ordre du contrat report-format « Ordre et non-cascade » (écart E7 : clés
    inconnues mêlées aux enfants dans l'ordre de la donnée) ;
  - US2 sc. 3 : donnée conforme → rapport vide, succès ;
  - US2 sc. 4 : `not-in-enum`, `expected` = `one of: "easy", "normal", "hard"`, message contenant
    `did you mean "hard"` ;
  - US2 sc. 5 : `"2026-13-01"` → `invalid-format`, `expected` contenant `date` ;
  - US2 sc. 6 : `25565.0` → `decimal-for-integer`, `WARNING`, rapport en succès ; avec `maximum(100)`,
    `decimal-for-integer` puis `out-of-range` ; `25565.5` → `wrong-type` seul ;
  - US2 sc. 7 : `$['a.b'].port` ;
  - US2 sc. 8 et FR-025 : clé absente → rien ; `null` présent pour une forme non `nullable` →
    `missing-value` ; `nullable` → rien ;
  - non-cascade : après `wrong-type` ou `missing-value`, aucune autre anomalie pour la même valeur ;
  - objets : clé inconnue (`unknown-key`, chemin de la clé, `expected` = `one of: host, port`,
    message `did you mean "port"`), `extraNames` accepté, objet ouvert, objet typé ; dictionnaire ;
    clé de `Map` non textuelle → `wrong-type` (écart E10) ;
  - tuple de mauvaise taille → `invalid-size` ; ensemble : `duplicate` sur le second élément, égalité
    JSON (`1` et `1.0`) ; longueur en points de code (`"😀"` a une longueur de 1) ; motif en recherche
    non ancrée ; `multipleOf(new BigDecimal("0.1"))` accepte `0.3` ; bornes `BigInteger` au-delà de
    64 bits ;
  - types hors modèle : `LocalDate.of(2026, 1, 1)` → `wrong-type`, `found` = `<java.time.LocalDate>` ;
    `AtomicInteger`, `Double.NaN` → `wrong-type` ; `AnySchema` accepte tout, `null` compris ;
  - références : un document construit dans le test, `define("Server", …)` et une liste de
    `ref("Server")`, valide chaque serveur contre la définition (pas de dépendance à `SampleModels`,
    qui appartient à US1) ;
  - options : `unknown-key` remplacé en `WARNING` → succès ; `decimal-for-integer` remplacé en
    `ERROR` → échec (FR-029).

  **Rouge attendu** : ne compile pas (`Validator` absent). Dépend de T039, T040, T042 et T043.
- [ ] T045 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ValidatorEdgeCaseTest.java`,
  qui doit être rouge (FR-020, FR-028 ; edge cases de spec.md ; R11) :
  - liste qui se contient elle-même → une anomalie `cyclic-value`, `found` = `list (cycle to $.a)`,
    sous `assertTimeoutPreemptively` ; même chose pour une `Map` ;
  - liste imbriquée sur 100 000 niveaux, objet imbriqué sur 100 000 niveaux → pas de
    `StackOverflowError`, rapport correct ;
  - 10 000 anomalies indépendantes → toutes rapportées ;
  - `validate(null)` sur une racine non `nullable` → `missing-value` en `$` ;
  - `Validator.of(null)` lève `NullPointerException` ;
  - un même `Validator` utilisé par 8 fils en parallèle donne 8 rapports égaux.

  **Rouge attendu** : ne compile pas (`Validator` absent). Dépend de T039.
- [ ] T046 [US2] Créer `modules/core/src/main/java/re/neotamia/schema/internal/Traversal.java`
  (parcours itératif en profondeur à pile explicite, ordre et non-cascade du contrat report-format,
  ensemble d'identité des conteneurs du chemin courant pour `cyclic-value`, résolution des
  `RefSchema` par le document, gravité par `ValidationOptions`) et
  `modules/core/src/main/java/re/neotamia/schema/validate/Validator.java` (`of(document)`,
  `of(document, options)`, `validate(data)` ; Javadoc : jamais d'exception pour une donnée, chemin
  d'une clé non textuelle selon E10). **Fait quand** :
  `./gradlew :modules:core:test --tests '*ValidatorTest*' --tests '*ValidatorEdgeCaseTest*'`.
  Dépend de T044 et T045.
- [ ] T047 [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/SchemaDocumentDefaultsTest.java`,
  qui doit être rouge (data-model.md `SchemaDocument`, règle 3 ; data-model.md `Metadata.defaultValue` ;
  FR-006) : défaut `"abc"` sur un entier → `InvalidSchemaException` avec emplacement ; défaut `25565.0`
  sur un entier → accepté (avertissement toléré) ; défaut `null` sur une forme non `nullable` →
  refusé ; défaut d'une propriété dont la forme est une référence → vérifié contre la définition ;
  `SchemaDocument.of(schema)` vérifie aussi. **Rouge attendu** : les cas « refusé » ne lèvent rien.
  Dépend de T046.
- [ ] T048 [US2] Brancher la règle 3 dans `SchemaDocument.Builder.build()` de
  `modules/core/src/main/java/re/neotamia/schema/SchemaDocument.java`, par `Traversal` avec les
  gravités par défaut. **Fait quand** : `./gradlew :modules:core:test` sort avec le code 0.
  Dépend de T047.
- [ ] T049 [P] [US2] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/IntegratorReportTest.java`
  (FR-027, contrat report-format « Catégories d'intégrateur ») : une anomalie `test:custom` construite
  par `Anomaly.builder(…)`, fusionnée avec le rapport du validateur sous un préfixe ; `format()` du
  rapport fusionné ; une catégorie d'intégrateur remplacée par `ValidationOptions`. Ce test fixe le
  contrat : il peut être vert dès sa création. **Fait quand** :
  `./gradlew :modules:core:test --tests '*IntegratorReportTest*'`. Dépend de T046.
- [ ] T050 [US2] Comparer les verdicts à networknt (SC-002, R2). **Dépend aussi de US1 (T035).**
  - Ajouter à `modules/core/src/test/java/re/neotamia/schema/fixtures/SampleModels.java` le cas
    `formats` (une propriété par `StringFormat`).
  - Créer les jeux de données `modules/core/src/test/resources/datasets/<cas>/valid/*.json` et
    `modules/core/src/test/resources/datasets/<cas>/invalid/*.json` pour les cas `example`,
    `all-shapes`, `numbers`, `formats` et `local-formats` : au moins trois fichiers valides par cas
    (dont `numbers/valid/decimal-for-integer.json`, valide avec un avertissement), et dans
    `invalid/` un fichier par catégorie que le modèle peut déclencher, nommé par son code
    (`wrong-type.json`, …).
  - Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ReferenceVerdictTest.java` : pour
    chaque fichier, `Validator.of(doc).validate(JsonFixtures.read(…)).isSuccess()` == verdict de
    networknt sur `SchemaWriter.draft07().toJson(doc)` et le texte du fichier ; contrôle de cohérence :
    `valid/` donne un succès et `invalid/` un échec. Les exclusions sont listées en tête avec leur
    raison (écart E6 pour `formats/invalid/` `uuid` en draft-07, s'il se confirme ; le signaler).

  **Fait quand** : `./gradlew :modules:core:test --tests '*ReferenceVerdictTest*'`, et la liste des
  exclusions est rapportée dans le journal de la tâche. Dépend de T048.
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
  `deprecated: true` + `deprecationMessage`, `$ref` avec voisins directs. **Fait quand** :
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
  aussi chaque cas de `SampleModels` en 2020-12 (les golden 2020-12 sont déjà découverts par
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

- [ ] T055 [P] [US4] Ajouter à `modules/core/src/test/java/re/neotamia/schema/fixtures/SampleModels.java`
  les cas suivants, et écrire à la main leurs golden
  `modules/core/src/test/resources/golden/{definitions-named,definitions-extracted,recursive}.{draft-07,2020-12}.json` :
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
  - `recursive` : `Node = object { name: string, children: list(ref(Node)) }`, racine `ref(Node)`.

  **Fait quand** : `./gradlew :modules:core:compileTestJava` et `jq empty` sur les six fichiers.
  Dépend de US3.
- [ ] T056 [US4] Écrire `modules/core/src/test/java/re/neotamia/schema/write/DefinitionsTest.java`,
  qui doit être rouge : les trois cas de T055 == golden dans les deux dialectes ; nombre de `$ref`
  et de définitions compté dans l'arbre (1 définition, 3 références) ; un modèle construit deux fois
  donne les mêmes noms générés (FR-015) ; le cycle de références sans conteneur reste refusé
  (renvoi à `SchemaDocumentTest`, T028). **Rouge attendu** : `definitions-extracted` diffère de son
  golden (instances écrites en ligne). Dépend de T055.
- [ ] T057 [P] [US4] Écrire `modules/core/src/test/java/re/neotamia/schema/validate/RecursiveValidationTest.java`
  (US4, scénario « forme récursive » ; FR-028) : sur `recursive`, une donnée imbriquée sur 50
  niveaux avec une anomalie au fond porte le chemin complet
  (`$.children[0].children[0]…name`, 50 segments `children[0]`) ; une donnée de 100 000 niveaux se
  termine sans `StackOverflowError`. Ce test peut être vert dès sa création (le validateur résout
  les références depuis T046) : il fixe FR-028 sur un modèle récursif. **Fait quand** :
  `./gradlew :modules:core:test --tests '*RecursiveValidationTest*'`. Dépend de T055.
- [ ] T058 [US4] Créer `modules/core/src/main/java/re/neotamia/schema/internal/DefinitionPlanner.java`
  (parcours racine puis définitions dans l'ordre, propriétés dans l'ordre du modèle ; instances
  comptées par identité ; nom = chemin de la première occurrence joint par `.`, caractères hors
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

- [ ] T060 [P] [US5] Écrire `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/DslEquivalenceTest.kt`,
  qui doit être rouge (US5 sc. 1 ; contrat kotlin-dsl « Vérifications ») : pour l'exemple du contrat
  kotlin-dsl et pour les cas golden du core (`example`, `all-shapes`, `metadata`, `numbers` avec
  `bigInteger`, `escaping`, `local-formats`, `ref-neighbors`, `definitions-named`, `recursive`),
  reconstruits en Kotlin (le module n'a pas accès aux classes de test du core), le document est
  construit deux fois : par le DSL, et par les builders Java (`Schemas.…`) appelés depuis Kotlin.
  `doc.toJson()` et `doc.toJson(Dialect.DRAFT_2020_12)` sont identiques entre les deux, et égaux au
  golden `modules/core/src/test/resources/golden/<cas>.<dialecte>.json` (lu par chemin relatif au
  module, `../core/src/test/resources/golden/`). **Rouge attendu** : ne compile pas
  (`schemaDocument` absent). Dépend de US1, US3 et US4 (golden 2020-12 et cas de définitions).
- [ ] T061 [P] [US5] Écrire `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/DslMetadataTest.kt`,
  qui doit être rouge : `default = null` affecté donne `hasDefault()` ; non affecté, pas de défaut ;
  `deprecated = ""` donne le message `Deprecated.` ; `nullable = true` ; `extension(…)` dans l'ordre ;
  `obj { open() }`, `additional(…)`, `allowExtra(…)` ; `doc.validate(data, validationOptions { severity(Category.UNKNOWN_KEY, Severity.WARNING) })`
  == `Validator.of(doc, options).validate(data)` ; `doc.toTree()` == `SchemaWriter.draft07().toTree(doc)`.
  **Rouge attendu** : ne compile pas. Dépend de US2.
- [ ] T062 [US5] Implémenter le DSL du contrat kotlin-dsl, KDoc sur chaque symbole public :
  `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/SchemaDsl.kt` (`SchemaDsl`,
  `schemaDocument`, `schema`, `DocumentScope`), `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Builders.kt`
  (`ShapeFactory`, `MetaScope`, `ObjectScope`), `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Extensions.kt`
  (`toJson`, `toTree`, `validate`, `validationOptions`). Chaque fonction appelle exactement un
  builder du core. Supprimer `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/ModuleSmokeTest.kt`.
  **Fait quand** : `./gradlew :modules:kotlin:build` sort avec le code 0. Dépend de T060 et T061.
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

- [ ] T064 Écrire `modules/core/src/test/java/re/neotamia/schema/validate/ValidationPerformanceTest.java`
  (SC-006) : une donnée de 10 000 valeurs (1 000 objets de 10 propriétés de formes variées), 20
  validations d'échauffement, puis médiane de 5 mesures `System.nanoTime()` < 100 ms. Si le test
  échoue, profiler `Traversal` avant de toucher au seuil. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ValidationPerformanceTest*'`. Dépend de US2.
  **Commit** : `test(core): measure validation time on 10 000 values`.
- [ ] T065 [P] Réécrire `README.md` (fichier exclu de la synchronisation ; aujourd'hui le texte du
  template) pour SC-005 : ce qu'est NTSchema, coordonnées `re.neotamia.schema:ntschema-core` et
  `re.neotamia.schema:ntschema-kotlin`, un exemple Java d'une vingtaine de clés qui décrit, écrit et
  valide, le même en Kotlin, la forme du rapport (`format()`), le choix du dialecte, les liens vers
  `specs/001-schema-model-validation/contracts/`. **Fait quand** :
  `grep -q 'SchemaWriter' README.md && grep -q 'schemaDocument' README.md`. Dépend de US5.
- [ ] T066 [P] Écrire `modules/core/src/test/java/re/neotamia/schema/ReadmeExampleTest.java` : le
  code Java de l'exemple du README, recopié à l'identique, compile, s'écrit en draft-07 valide et
  valide une donnée de démonstration avec le rapport attendu. **Fait quand** :
  `./gradlew :modules:core:test --tests '*ReadmeExampleTest*'`. Dépend de T065.
  **Commit (T065, T066)** : `docs(readme): describe NTSchema with a runnable example`.
- [ ] T067 Vérifier la Javadoc publiée : `./gradlew :modules:core:javadoc :modules:kotlin:javadocJar`.
  **Fait quand** : code de sortie 0 (doclint strict de T005) et
  `test ! -e modules/core/build/docs/javadoc/re/neotamia/schema/internal`. Dépend de US5.
- [ ] T068 [P] Mettre à jour `specs/001-schema-model-validation/quickstart.md` §1 (écart E12) :
  la commande POM devient
  `./gradlew :modules:core:generatePomFileForMavenPublication :modules:kotlin:generatePomFileForMavenPublication`,
  la publication étant activée par `ntschema-publish` ; noter les exclusions de verdict retenues par
  T050 (écart E6). **Commit** : `docs(specs): align the quickstart with the synced build`.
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
| 1 Setup (T001 à T011) | PR #3 (T001) | tout ; T010 est une PR à part |
| 2 Foundational (T012 à T029) | 1 | 3 à 7 |
| 3 US1 (T030 à T035) | 2 | T050, 5, 6, 7 |
| 4 US2 (T036 à T050) | 2 ; T050 attend aussi T035 | T054, T057, T061, 8 |
| 5 US3 (T051 à T054) | 3 ; T054 attend T050 | 6 |
| 6 US4 (T055 à T059) | 5 (golden dans les deux dialectes) et 4 (validation) | T060 |
| 7 US5 (T060 à T063) | 3 à 6 | 8 |
| 8 Polish (T064 à T070) | 4 (T064) ; 7 (T065 à T070) | — |

### Chemin critique

T001 → T003 → T005 → T006 → T008 → T011 → T018 → T019 → T023 → T025 → T027 → T028 → T029 →
T030 → T031 → T032 → T034 → T035 → T050 → T051 → T052 → T053 → T055 → T056 → T058 → T060 → T062
→ T063 → T065 → T069 → T070.

US2 (T036 à T049) court en parallèle de US1 et rejoint le chemin critique à T050.

### Within each story

Test rouge, puis types et implémentation, puis vérification du module, puis commit. Les golden sont
écrits avant l'écrivain qui doit les produire.

### Parallel Opportunities

- Phase 1 : T004 en parallèle de T003 ; T009 ∥ T010 (T010 sur sa propre branche).
- Phase 2 : T012, T013, T014 ensemble ; T016, T018, T020 ensemble (puis T017, T019, T021) ; après
  T022, T023 ∥ T024 ; T026 ∥ T027.
- Après la Phase 2 : US1 et US2 en parallèle (fichiers disjoints, sauf `SampleModels.java` que T050
  complète après T035).
- US2 : T036, T038 (après T037), T040, T041, T043 en parallèle ; T044 ∥ T045.
- US4 : T057 en parallèle de T056 et T058.
- US5 : T060 ∥ T061.
- Polish : T065 ∥ T068 ; T064 dès la fin de US2.

## Parallel Example: Phase 2

```text
Agent A: T016 JsonTextTest → T017 JsonText
Agent B: T018 JsonValuesTest → T019 JsonValues
Agent C: T020 PathTest → T021 Path, PathSegment
then: T022 → T023 ∥ T024 → T025 → T026 ∥ T027 → T028 → T029
```

## Parallel Example: User Story 1 et User Story 2

```text
Agent A (US1): T030 SampleModels → T031 golden → T032 ∥ T033 → T034 → T035
Agent B (US2): T036 → T037 → T038 ∥ T040 ∥ T041 ∥ T043 → T039, T042 → T044 ∥ T045 → T046 → T047 → T048 → T049
join: T050 (après T035 et T048)
```

## Parallel Example: User Story 5

```text
Agent A: T060 DslEquivalenceTest     Agent B: T061 DslMetadataTest
then: T062 DSL → T063 isolation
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
- T064 mesure un temps : sur une CI lente, le seuil de SC-006 peut être dépassé sans régression. Ne
  pas assouplir le seuil sans décision ; le signaler.
- Rien n'est poussé. La PR vers `main` est une décision séparée, après la fusion de #3.
