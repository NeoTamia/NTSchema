# AI Agent Guidelines

All AI agents (Claude, Gemini, Codex, Junie, etc.) working on this project must follow these rules.
The constitution (`.specify/memory/constitution.md`) prevails over this file; the specs of the features
live in `specs/`.

## Technical Context
- **Stack**: Java 21 (the core), Kotlin 2.4 (`modules/kotlin` only), Gradle, Multi-module project.
- **Project Structure**: 
  - Modules are located in the `modules/` directory; `settings.gradle.kts` includes every directory
    under `modules/` that has a `build.gradle.kts`. NTSchema has two of them:
    - `modules/core` (artifact `ntschema-core`) - the schema model, the JSON Schema writer and the
      validator of generic data. Plain Java through `ntschema-java` plus `ntschema-publish`, no Kotlin
      and no fat JAR, and a `verifyNoRuntimeDependencies` task wired to `check` that fails when the
      resolved runtime graph or the generated POM carries a dependency (constitution I, FR-030). Its
      tests are in Java, in `src/test/java`.
    - `modules/kotlin` (artifact `ntschema-kotlin`) - the Kotlin DSL, a layer over the core:
      `ntschema-kotlin` plus `ntschema-publish`, with the core and the Kotlin stdlib declared as `api`
      so the POM publishes both in `compile` scope. Its tests are in Kotlin, in `src/test/kotlin`.
  - Kotlin only lives in the modules that contain it: `modules/core` applies `ntschema-java` (no Kotlin
    plugin at all), `modules/kotlin` applies `ntschema-kotlin`.
  - Settings specific to NTSchema go into the module scripts (`modules/<module>/build.gradle.kts`) or
    into `gradle/libs.versions.toml`; the conventions of `buildSrc` are synchronized word for word from
    the template and stay untouched.
  - Nothing is published as a fat JAR: the two modules are plain libraries, and no convention applied
    here shades anything. `com.networknt:json-schema-validator` and Jackson are **test** dependencies of
    the core only (reference validator and JSON reader); they never reach the runtime classpath.
  - Build logic lives in `buildSrc` as one convention plugin per concern, chosen by each module in
    its `plugins {}` block:
    - `ntschema-java` - plain Java module (the shared base: coordinates, repositories, test setup,
      `spotless`, `copyJars`);
    - `ntschema-kotlin` - module with production Kotlin that ships its runtime. Applies
      `kotlin("jvm")` *before* `ntschema-java` and declares the Kotlin stdlib as `implementation`,
      so it reaches the POM as a runtime dependency;
    - `ntschema-kotlin-provided` - module with production Kotlin whose consumers provide the
      stdlib. Same order as `ntschema-kotlin`, but the stdlib is `compileOnly` +
      `testImplementation`, and a `checkNoKotlinRuntime` task fails `check` and every `publish*`
      task of the module when `kotlin-stdlib` would still be published, and through the
      `checkNoKotlinRuntime` aggregator of the root build script every `publish*` task of the
      build;
    - `ntschema-kotlin-tests` - module whose tests are Kotlin. Everything else stays Java, which a
      `checkNoKotlinInMain` task enforces;
    - `ntschema-application` - runnable module, next to `ntschema-java` or `ntschema-kotlin`:
      `application` plugin plus a Shadow `-all` fat JAR copied by `copyJars`. Fails the build without
      a language convention or with `ntschema-kotlin-provided`;
    - `ntschema-publish` - opt-in Maven publication.
  - Kotlin is never autodetected: the language support comes from the plugin a module applies.
    `ntschema-java` and `ntschema-kotlin-tests` fail `check` when `src/main` contains a `.kt` file,
    because such a file would either be ignored by `compileJava` or need a stdlib the convention
    does not provide.
- **Tooling**:
  - Uses Gradle toolchains for JDK 21.
  - Modules are published as plain libraries: `tasks.jar` plus the `sources` and `javadoc` JARs
    produced by `withSourcesJar()` / `withJavadocJar()`, and `copyJars` copies the plain JAR to
    `build/repo` for the CI. A library never shades: embedding or relocating dependencies is the
    responsibility of the final consumer (application, mod, plugin). Only `ntschema-application`
    builds a fat JAR, and it is never published.
  - Nothing is published by default. A module publishes only when it applies `ntschema-publish`;
    with no opt-in, `publish` fails with `Task 'publish' not found`.
  - Spotless, on Unix line endings, with the steps that are actually configured: Java gets
<<<<<<< dest
    `removeUnusedImports`, `forbidWildcardImports`, `cleanthat`, `formatAnnotations`,
    `shortenFullyQualifiedTypes`, `tableTestFormatter` and the Eclipse formatter. `eclipse()` reads
    `config/eclipse-formatter.xml`, an Eclipse formatter profile that carries the values of
    `.editorconfig` Eclipse does not read by itself (160 columns for the code and the comments,
    4-space indent, 8-space continuation) and that formats the Javadoc as well, the description of a
    tag staying on the line of its tag; the plain block and line comments are left as written. The
    same profile imports in an Eclipse IDE, and the editor does not fight it: `.editorconfig` turns
    its own Javadoc formatting off.
    `palantirJavaFormat` was dropped because its style is fixed at 120 columns and kept disagreeing
    with the editor. A wildcard import fails the check instead of being expanded:
    `expandWildcardImports()` resolves through a javaparser symbol solver that only sees the
    compilation classpath, so it lints on the types of the module itself. `.editorconfig` keeps them
    out of the editor: the "count to use import on demand" thresholds are 999 and no package is
    forced to a wildcard. Kotlin and the Gradle scripts (`*.gradle.kts`) get `ktlint`, which does
    read `.editorconfig`. The convention excludes the tests (`targetExclude`), but `modules/core`
    clears that exclusion on purpose: the core tests are formatted too. `buildSrc` formats itself with
    the same rules: the root `check` runs the `check` of `buildSrc` (its `spotlessCheck` and its
    `validatePlugins`), and
    the root `spotlessApply` formats it.
  - OpenRewrite, applied by `ntschema-java`: `check` runs `rewriteDryRun` with the `UpgradeToJava21`
    recipes (constitution, "Technical constraints").
=======
    `removeUnusedImports`, then `cleanthat`, `formatAnnotations` and the Eclipse formatter;
    Kotlin and the Gradle scripts (`*.gradle.kts`) get `ktlint`.
    `eclipse()` reads `config/eclipse-formatter.xml`, a formatter profile carrying the values of
    `.editorconfig` Eclipse does not read by itself (160 columns for the code and the comments, a
    4-space indent, an 8-space continuation) and the wrapping of what the sources write on one
    line. The same file imports in an Eclipse IDE, and the editor does not fight it: `.editorconfig`
    turns its own Javadoc formatting off and sets its import thresholds to 999, so it never turns a
    list of imports into a wildcard that the check would then have to expand.
  - `check` is the gate, and it carries the modernisation too: it runs the format check of Spotless,
    `rewriteDryRun` and the tests. A red `rewriteDryRun` is a patch `UpgradeToJava21` would apply,
    written to `build/reports/rewrite/rewrite.patch` -- a cast replaced by a pattern variable,
    `get(0)` by `getFirst()`, an `instanceof` chain by a `switch`. Fix it with `./gradlew rewriteRun`,
    which writes the code, then `./gradlew spotlessApply`, which writes the layout `rewriteRun` leaves
    behind. Only `modules/core-java` carries the OpenRewrite plugin: a Kotlin module has no Java source
    to migrate.
  - The git hooks are a setting of the clone, not of the repository, so no build writes that setting:
    a fresh clone runs `./gradlew installGitHooks` once. Nothing else ever wires it. The task refuses
    a work tree whose root is not this build (a vendored copy, an `includeBuild`) and fails rather
    than replace another `core.hooksPath`, unless `-Pforce` is given. The value is relative on
    purpose, so each worktree runs the hook of its own branch instead of the one of the clone it
    borrows. `.githooks/pre-push` runs `./gradlew --quiet check`, the same gate as the build, so a
    push cannot slip past a red one.
>>>>>>> template

## Module Conventions

The convention a module applies decides what it compiles and what it publishes. There is no
autodetection and no build-wide switch.

| Module | Plugin |
| --- | --- |
| Plain Java | `ntschema-java` |
| Java with tests in Kotlin | `ntschema-kotlin-tests` |
| Kotlin application, or a JVM library that ships its runtime | `ntschema-kotlin` |
| Kotlin extensions, or a Kotlin library for an environment that provides the stdlib | `ntschema-kotlin-provided` |
| Runnable module, on top of a language convention | `ntschema-application` |
| Any module that must be published | `ntschema-publish` |

`ntschema-kotlin` publishes the Kotlin stdlib as a runtime dependency. `ntschema-kotlin-provided`
declares it `compileOnly` + `testImplementation` for a module whose environment already provides it
(Fabric, NeoForge, the extensions of a Java library): a `checkNoKotlinRuntime` task fails `check`
and every `publish*` task as soon as an `org.jetbrains.kotlin` artifact would reach the exposed
declarations, the generated POM or module metadata, or the resolved `runtimeClasspath` (a project on
`ntschema-kotlin`, a library built against Kotlin), so a later `implementation(kotlin("stdlib"))`
cannot republish the runtime silently. There are two gates: the module's own, which holds whatever
the rest of the build does, and the aggregator of the root build script, which makes one publication
wait for the check of every module. A generated repository that replaces the root build script loses
that aggregator: what remains is the module's own gate, so keep the aggregator in the replacement.
Never apply the convention to an application or a standalone library: consumers then fail with
`NoClassDefFoundError: kotlin/jvm/internal/Intrinsics`.

## Development Rules
<<<<<<< dest
1. **Code Style**:
   - Follow the steps configured in Spotless (`removeUnusedImports`, `forbidWildcardImports`,
     `cleanthat`, `formatAnnotations`, `shortenFullyQualifiedTypes`, `tableTestFormatter`,
     `eclipse()` for Java; `ktlint` for Kotlin and `*.gradle.kts`).
   - For Java, `eclipse()` is the formatter: run `./gradlew spotlessApply` and let it decide the
     layout (4-space indent, 8-space continuation, 160 columns, the Javadoc reflowed, the plain
     comments untouched). Its rules live in `config/eclipse-formatter.xml`; change the profile there,
     not in the convention.
   - Never write a wildcard import: the check refuses it, and `.editorconfig` asks the editor for
     one import per type.
=======
1. **Code Style**: 
   - Strictly follow the styles enforced by Spotless (`removeUnusedImports`, `cleanthat`,
     `formatAnnotations` and the Eclipse profile of `config/eclipse-formatter.xml` for Java,
     `ktlint` for Kotlin and `*.gradle.kts`).
>>>>>>> template
   - Always run `./gradlew spotlessApply` after any code modification.
   - `check` also runs `rewriteDryRun`, which fails while the `UpgradeToJava21` recipes have something
     to rewrite (a `get(0)` that should be `getFirst()`, a cast that a pattern variable replaces, an
     `instanceof` chain that a `switch` replaces). `./gradlew rewriteRun` applies them, then `spotlessApply`
     restores the layout.
   - A `pre-push` hook in `.githooks` runs `check` on each pushed commit (in a temporary worktree
     when it is not a clean HEAD). Nothing installs it behind your back: run
     `./gradlew installGitHooks` once per clone, which sets `core.hooksPath=.githooks`. The task
     refuses when the root of the git work tree is not the root of this build (a vendored copy, an
     `includeBuild`), and keeps another `core.hooksPath` (local or global) unless `-Pforce` is given.
     The path is relative, so git resolves it in each linked worktree against that worktree's own
     checkout: one install covers every worktree of the clone.
   - Use Unix (LF) line endings.
2. **Language Best Practices**:
   - Java: `final` variables whenever possible, Javadoc on every public API.
   - Kotlin: `val` instead of `var` whenever possible, KDoc on every public API.
   - Use Type-safe project accessors when referencing modules.
3. **Testing**:
   - Use JUnit Platform for all tests.
   - Place tests in the appropriate `src/test/java` or `src/test/kotlin` directory.
   - Verify changes by running `./gradlew build` or `./gradlew test` before finalizing tasks.
4. **Project Integrity**:
   - Do not bypass Spotless checks unless explicitly instructed.
   - Ensure all new dependencies are added to `gradle/libs.versions.toml`.
