# AI Agent Guidelines

All AI agents (Claude, Gemini, Codex, Junie, etc.) working on this project must follow these rules:

## Technical Context
- **Stack**: Kotlin 2.4 and Java 21, Gradle, Multi-module project.
- **Project Structure**: 
  - Modules are located in the `modules/` directory. A new project starts with two example modules,
    `modules/core` (Kotlin) and `modules/core-java` (Java): keep the one you use and delete the
    other, directory included, since `settings.gradle.kts` includes every directory under
    `modules/` that has a `build.gradle.kts`.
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
  - The git hooks are installed by `settings.gradle.kts`, not by hand: every build points
    `core.hooksPath` at the relative `.githooks`, and only when the value differs, so a fresh clone is
    guarded after one Gradle invocation and the editor's syncs do not rewrite `.git/config`. Relative
    on purpose: each worktree runs the hook of its own branch. `.githooks/pre-push` runs
    `./gradlew --quiet check`, the same gate as the build, so a push cannot slip past a red one.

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
1. **Code Style**: 
   - Strictly follow the styles enforced by Spotless (`removeUnusedImports`, `cleanthat`,
     `formatAnnotations` and the Eclipse profile of `config/eclipse-formatter.xml` for Java,
     `ktlint` for Kotlin and `*.gradle.kts`).
   - Always run `./gradlew spotlessApply` after any code modification.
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
