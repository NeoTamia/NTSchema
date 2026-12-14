# NTSchema Constitution

## Core Principles

### I. Zéro dépendance d'exécution dans le core (NON NÉGOCIABLE)

Le module `core` NE DOIT exiger aucune bibliothèque à l'exécution, y compris le runtime d'un autre
langage que Java. Les dépendances de test (validateur de référence, méta-schémas) sont autorisées et
NE DOIVENT jamais fuir dans le classpath d'exécution.

**Rationale** : la bibliothèque est destinée à tourner partout, y compris dans Minecraft, sans
conflit de versions.

### II. Java pour le core, Kotlin en surcouche

- Le module `core` DOIT être écrit en Java et n'exposer qu'une API Java.
- L'API idiomatique Kotlin DOIT vivre dans un module séparé qui dépend du core, sans jamais ajouter
  de comportement que le core ne fournit pas.
- Le plugin Kotlin NE DOIT être appliqué qu'aux modules qui contiennent du Kotlin de production ou de
  test.

### III. Un contrat stable et partagé

Le modèle de schéma et le format du rapport de validation sont le contrat consommé par NTConfig.

- Le modèle construit DOIT être immuable.
- Toute modification incompatible du contrat DOIT être marquée `!` et décrite dans le changelog ;
  tout ajout DOIT préserver la compatibilité des intégrateurs existants.
- Les intégrateurs DOIVENT pouvoir produire leurs propres anomalies et rapports au même format.

### IV. Sortie conforme et déterministe

- Tout schéma écrit DOIT être valide selon le méta-schéma officiel de son dialecte, vérifié par les
  tests.
- La même entrée DOIT produire exactement le même texte.
- La validation NE DOIT jamais lever d'exception pour une donnée non conforme : elle retourne un
  rapport complet, chaque anomalie avec son chemin, sa catégorie, sa gravité, l'attendu et le trouvé.
- La bibliothèque ne lit aucune annotation ni classe : la traduction d'un modèle métier en schéma est
  le rôle des intégrateurs.

### V. Tests d'abord (NON NÉGOCIABLE)

- Un comportement nouveau commence par un test qui échoue (JUnit Platform).
- Le verdict de validation DOIT être comparé à celui d'un validateur tiers de référence sur les jeux
  de données de test.
- Chaque bug corrigé DOIT avoir un test de régression.

## Contraintes techniques

- Java 21 via les toolchains Gradle ; projet Gradle multi-module (`modules/`), logique de build dans
  `buildSrc`, sous forme de plugins de convention synchronisés depuis `NeoTamia/kotlin-template` :
  `ntschema-java` (module Java, base commune), `ntschema-kotlin` (Kotlin de production, stdlib
  livrée), `ntschema-kotlin-provided`, `ntschema-kotlin-tests`, `ntschema-application` (fat JAR,
  applications seulement) et `ntschema-publish` (publication opt-in). Le core applique
  `ntschema-java`, le module Kotlin `ntschema-kotlin`, et les deux `ntschema-publish`. Les réglages
  propres à NTSchema vont dans les scripts de module, pas dans les conventions synchronisées.
- Spotless est obligatoire, avec les étapes configurées par `ntschema-java` : pour Java
  `removeUnusedImports`, `cleanthat`, `formatAnnotations` et `palantirJavaFormat` ; `ktlint` pour
  Kotlin et les scripts `*.gradle.kts` ; fins de ligne LF.
- Variables `final` partout où c'est possible ; Javadoc (KDoc pour le module Kotlin) sur toute API
  publique.
- Toute dépendance DOIT être déclarée dans `gradle/libs.versions.toml`.
- Les modules de bibliothèque NE DOIVENT PAS publier de fat JAR.

## Flux de développement

- Une branche par spec, partant de `main` ; commits conventionnels.
- En 0.x, une rupture du contrat est permise si elle est marquée `!` et annoncée aux intégrateurs
  (NTConfig) par une mise à jour de leur spec ou de leur feuille de route.
- Les specs vivent dans `specs/`. La feuille de route qui relie NTSchema, NTConfig et night-config
  est `NTConfig/docs/roadmap.md`.

## Governance

Cette constitution prime sur les autres pratiques du dépôt. Toute spec, tout plan et toute revue
DOIVENT vérifier leur conformité ; un écart DOIT être justifié dans la section « Complexity
Tracking » du plan.

Amendement : modification de ce fichier par une PR dédiée, avec mise à jour de la version selon
SemVer (MAJOR : principe retiré ou redéfini de façon incompatible ; MINOR : principe ou section
ajouté, ou règle notablement étendue ; PATCH : clarification). `AGENTS.md` DOIT rester cohérent avec
cette constitution.

**Version**: 1.0.1 | **Ratified**: 2026-12-01 | **Last Amended**: 2026-12-13
