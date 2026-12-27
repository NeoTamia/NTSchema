# NTSchema Constitution

## Core Principles

### I. Zero runtime dependency in the core (NON-NEGOTIABLE)

The `core` module MUST NOT require any library at run time, including the runtime of a language other than
Java. The test dependencies (reference validator, meta-schemas) are allowed and MUST never leak into the
runtime classpath.

**Rationale**: the library is meant to run everywhere, including in Minecraft, without version conflicts.

### II. Java for the core, Kotlin as a layer

- The `core` module MUST be written in Java and expose only a Java API.
- The idiomatic Kotlin API MUST live in a separate module that depends on the core, without ever adding
  behavior that the core does not provide.
- The Kotlin plugin MUST only be applied to the modules that contain production or test Kotlin.

### III. A stable and shared contract

The schema model and the format of the validation report are the contract consumed by NTConfig.

- The built model MUST be immutable.
- Any incompatible change of the contract MUST be marked `!` and described in the changelog; any addition
  MUST preserve the compatibility of the existing integrators.
- Integrators MUST be able to produce their own anomalies and reports in the same format.

### IV. Conforming and deterministic output

- Every written schema MUST be valid according to the official meta-schema of its dialect, checked by the
  tests.
- The same input MUST produce exactly the same text.
- The validation MUST never throw an exception for a non-conforming value: it returns a complete report,
  each anomaly with its path, its category, its severity, the expected and the found value.
- The library reads no annotation and no class: the translation of a business model into a schema is the
  role of the integrators.

### V. Tests first (NON-NEGOTIABLE)

- A new behavior starts with a test that fails (JUnit Platform).
- The validation verdict MUST be compared to the one of a third-party reference validator on the test data
  sets.
- Each bug fixed MUST have a regression test.

## Technical constraints

- Java 21 through the Gradle toolchains; Gradle multi-module project (`modules/`), build logic in `buildSrc`,
  as convention plugins synchronized from `NeoTamia/kotlin-template`: `ntschema-java` (Java module, common
  base), `ntschema-kotlin` (production Kotlin, stdlib shipped), `ntschema-kotlin-provided`,
  `ntschema-kotlin-tests`, `ntschema-application` (fat JAR, applications only) and `ntschema-publish`
  (opt-in publication). The core applies `ntschema-java`, the Kotlin module `ntschema-kotlin`, and both
  `ntschema-publish`. The settings specific to NTSchema go into the module scripts, not into the
  synchronized conventions.
- Spotless is mandatory, with the steps configured by `ntschema-java`: for Java `removeUnusedImports`,
  `forbidWildcardImports`, `cleanthat`, `formatAnnotations`, `shortenFullyQualifiedTypes`,
  `tableTestFormatter` and the Eclipse formatter (`eclipse()`), driven by the profile
  `config/eclipse-formatter.xml` (160 columns, 4-space indent, 8-space continuation, Javadoc formatted);
  `ktlint` for Kotlin and the `*.gradle.kts` scripts; LF line endings. A wildcard import fails the check.
  The build logic of `buildSrc` is formatted with the same rules, and `check` checks it too.
- `check` MUST also fail while the OpenRewrite recipes `UpgradeToJava21`, applied by `ntschema-java`, have
  something to rewrite (`rewriteDryRun`); `rewriteRun` applies them, then `spotlessApply` restores the
  layout.
- `final` variables wherever possible; Javadoc (KDoc for the Kotlin module) on every public API.
- Any dependency MUST be declared in `gradle/libs.versions.toml`.
- The library modules MUST NOT publish a fat JAR.

## Development flow

- One branch per spec, starting from `dev`, and every PR targets `dev`, except a hotfix, which starts from
  `main` and is merged into `main` and `dev`; release-please opens the release PR on `dev`, and its merge brings
  the release into `main`. Conventional commits.
- In 0.x, a break of the contract is allowed if it is marked `!` and announced to the integrators (NTConfig)
  by an update of their spec or of their roadmap.
- The specs live in `specs/`. The roadmap that links NTSchema, NTConfig and night-config is
  `NTConfig/docs/roadmap.md`.

## Governance

This constitution prevails over the other practices of the repository. Every spec, every plan and every
review MUST check their conformity; a deviation MUST be justified in the "Complexity Tracking" section
of the plan.

Documentation: specifications, plans, task lists and the constitution are written in English.

Amendment: modification of this file through a dedicated PR, with an update of the version according to
SemVer (MAJOR: principle removed or redefined in an incompatible way; MINOR: principle or section added, or
rule notably extended; PATCH: clarification). `AGENTS.md` MUST stay consistent with this constitution.

**Version**: 1.3.0 | **Ratified**: 2026-12-01 | **Last Amended**: 2026-12-28
