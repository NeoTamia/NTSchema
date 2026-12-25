# Implementation Plan: Schema model, JSON Schema writing and generic data validation

**Branch**: `spec/001-schema-model-validation` | **Date**: 2026-12-01 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/001-schema-model-validation/spec.md`

## Summary

NTSchema provides three things, without any runtime dependency: an immutable schema model built by a Java
API (builders), a JSON Schema writer (draft-07 by default, 2020-12) that produces a deterministic JSON
text or a generic tree, and a validator of generic data that returns a complete report (JSONPath path,
open category, adjustable severity, expected, found, message). A Kotlin layer (DSL) lives in a separate
module.

The work starts with the build: today everything is Kotlin and each module produces a fat JAR. The plan
replaces the single `ntschema-build` plugin with two conventions (`ntschema-java`, `ntschema-kotlin`),
turns `modules/core` into plain Java (`java-library`, without Shadow), creates `modules/kotlin`, and
brings `AGENTS.md` in line with the constitution.

The tests rely, as a test dependency only, on `com.networknt:json-schema-validator` (3.x line) as the
reference validator, and on the official meta-schemas and excerpts of the JSON-Schema-Test-Suite copied
into the test resources (see [research.md](research.md), R2-R3).

## Technical Context

**Language/Version**: Java 21 (core, through the Gradle toolchain); Kotlin 2.4.x (`kotlin` module only,
version from the catalog).

**Primary Dependencies**: none at runtime for `core`. `kotlin`: `core` + `kotlin-stdlib` (declared as
`api`, visible in the POM). Test: JUnit Jupiter (JUnit BOM), `com.networknt:json-schema-validator` 3.x
(brings Jackson 3, test only).

**Storage**: N/A (library; the output is a `String`, an `Appendable` or an in-memory tree).

**Testing**: JUnit Platform. Core tests in Java (the Kotlin plugin is not applied to the core), Kotlin
module tests in Kotlin. Reference files (golden), official meta-schemas, verdicts compared to networknt.

**Target Platform**: any JVM 21+, including Minecraft environments (Paper, Fabric, NeoForge): no
reflection, no `ServiceLoader`, no logging, no dependency.

**Project Type**: multi-module library (Gradle).

**Performance Goals**: validation of 10,000 values < 100 ms after warm-up (SC-006); writing of a schema of a few
hundred nodes in a few milliseconds (non-contractual).

**Constraints**: zero runtime dependency (FR-030); deterministic output byte for byte (FR-014); no
exception for a non-conforming value (FR-020), including cyclic or very deep data (iterative traversal);
exact bounds beyond 64 bits (`BigDecimal`).

**Scale/Scope**: configuration models of a few dozen to a few hundred keys; ~12 shape types; 2 dialects;
~13 core categories.

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / constraint | Check in this plan | Status |
|---|---|---|
| I. Zero runtime dependency in the core | `core` applies `ntschema-java` (java-library, without Kotlin or Shadow); test dependencies in `testImplementation`; `verifyNoRuntimeDependencies` task in `check` that fails if `runtimeClasspath` contains an external module, and test of the generated POM (US5 sc. 2). | ✅ |
| II. Java for the core, Kotlin as a layer | `core` in Java, Java API only. DSL in `modules/kotlin`, which only builds objects of the core. Kotlin plugin applied by `ntschema-kotlin` to the `kotlin` module only. | ✅ |
| III. Stable and shared contract | Contract in [contracts/](contracts/). Immutable model (`final` classes, defensive copies). No public `record` for the entities that may evolve (adding a component would break the canonical constructor); only single-component, frozen markers (`PathSegment.Key`, `ObjectSchema.Additional.Typed`…) are. Open categories (addition without break). Anomalies and reports buildable and mergeable by integrators. Compatibility rules in [contracts/java-api.md](contracts/java-api.md#compatibility). | ✅ |
| IV. Conforming and deterministic output | Every test output validated against the official meta-schema of its dialect (SC-001). Fixed keyword order, model order preserved, normalized numbers, fixed escaping, `\n` everywhere. Validation without exception, complete report. No annotation or class reading. | ✅ |
| V. Tests first | Every behavior starts with a red test; verdicts compared to networknt on all data sets (SC-002); regression per bug. | ✅ |
| Java 21 toolchain, multi-module, conventions in `buildSrc` | Two conventions in `buildSrc`, toolchain 21. | ✅ |
| Spotless (Eclipse + Cleanthat + ktlint, LF) | `ntschema-java`: `removeUnusedImports`, `cleanthat`, `formatAnnotations`, `shortenFullyQualifiedTypes`, `tableTestFormatter`, then `eclipse()` configured with the values of `.editorconfig` (160 columns, 4-space indent, 8-space continuation, comments left as written), LF. `palantirJavaFormat` was refused (fixed 120 columns, structural line breaks, disagreeing with the editor). `ntschema-kotlin` adds ktlint, which does read `.editorconfig`. The convention excludes the tests, but `modules/core` clears that exclusion: the core tests are formatted too. | ✅ |
| `final` everywhere, Javadoc/KDoc on every public API | `-Xdoclint:all` on `javadoc`; mandatory KDoc through `explicitApi()` + review. | ✅ |
| Dependencies in `gradle/libs.versions.toml` | JUnit BOM, networknt, Jackson (if used directly): all in the catalog. Shadow stays in the catalog (`ntschema-application` convention). | ✅ |
| No fat JAR for libraries | Shadow stays in `buildSrc`, applied by `ntschema-application` only: no library applies it; `copyJars` copies the standard `jar`. | ✅ |
| `AGENTS.md` consistent with the constitution | Rewritten (Java stack + Kotlin layer, modules, conventions, tests). | ✅ (to do during implementation) |

No gap: the Complexity Tracking section stays empty.

**Post-design re-check (Phase 1)**: the contracts ([contracts/](contracts/)) introduce neither a
dependency, nor reflection, nor a public `record`; the only sensitive point is the
`sealed interface Schema` (adding a shape type would break the exhaustive `switch` of integrators). It is
treated as a `!` break, which conforms to principle III (the list of shapes is closed by FR-001). ✅

## Project Structure

### Documentation (this feature)

```text
specs/001-schema-model-validation/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0: technical decisions
├── data-model.md        # Phase 1: entities, fields, construction rules
├── quickstart.md        # Phase 1: verification scenarios
├── contracts/
│   ├── java-api.md          # public API of the core (model, builders, writer, validator, report)
│   ├── report-format.md     # report format: path, categories, severities, text renderings
│   ├── json-schema-output.md# model → keywords mapping per dialect, determinism
│   └── kotlin-dsl.md        # surface of the Kotlin DSL
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
buildSrc/
├── build.gradle.kts                 # keeps shadow (ntschema-application), kotlin-gradle-plugin, spotless
└── src/main/kotlin/
    ├── ntschema-java.gradle.kts     # java-library, jacoco, maven-publish, spotless (java), tests, publication
    └── ntschema-kotlin.gradle.kts   # applies ntschema-java + kotlin("jvm"), explicitApi, ktlint
                                     # (ntschema-build.gradle.kts removed)

modules/
├── core/                            # plain Java, artifact ntschema-core
│   ├── build.gradle.kts             # id("ntschema-java") + verifyNoRuntimeDependencies
│   └── src/
│       ├── main/java/re/neotamia/schema/
│       │   ├── Schema.java, SchemaBuilder.java, Schemas.java, SchemaDocument.java, Metadata.java,
│       │   ├── StringSchema.java, IntegerSchema.java, NumberSchema.java, BooleanSchema.java,
│       │   ├── NullSchema.java, EnumSchema.java, ObjectSchema.java, ArraySchema.java,
│       │   ├── TupleSchema.java, MapSchema.java, AnySchema.java, RefSchema.java,
│       │   ├── StringFormat.java, InvalidSchemaException.java, package-info.java
│       │   ├── write/       Dialect, SchemaWriter, package-info
│       │   ├── validate/    Validator, ValidationOptions, ValidationReport, Anomaly, Category,
│       │   │                Severity, Path, PathSegment, package-info
│       │   └── internal/    JsonText (writing + escaping), JsonValues (copy, equality, numbers),
│       │                    TreeWriter, DefinitionPlanner, Traversal, Patterns, Formats,
│       │                    LocalPatterns, Suggestions (not API, documented as such)
│       └── test/
│           ├── java/re/neotamia/schema/...      # unit tests, golden, meta-schema, verdicts
│           └── resources/
│               ├── metaschemas/draft-07/schema.json
│               ├── metaschemas/2020-12/schema.json + meta/*.json
│               ├── test-suite/{draft7,draft2020-12}/optional/format/*.json  # official excerpts
│               ├── test-suite/{draft7,draft2020-12}/optional/ecmascript-regex.json  # R8
│               ├── golden/<case>.<dialect>.json
│               └── datasets/<case>/{valid,invalid}/*.json
└── kotlin/                          # Kotlin, artifact ntschema-kotlin
    ├── build.gradle.kts             # id("ntschema-kotlin"); api(projects.modules.core); api(kotlin("stdlib"))
    └── src/
        ├── main/kotlin/re/neotamia/schema/kotlin/   # SchemaDsl.kt, Builders.kt, Extensions.kt
        └── test/kotlin/re/neotamia/schema/kotlin/   # DSL ↔ Java equivalence

AGENTS.md                            # rewritten
gradle/libs.versions.toml            # + junit-bom, networknt, (jackson); shadow kept
```

**Structure Decision**: two library modules under `modules/` (already included automatically by
`settings.gradle.kts`), two convention plugins in `buildSrc`. The `internal` package is not an API: it is
documented as such in its `package-info` and excluded from the published Javadoc. No `module-info.java`
(the manifest carries `Automatic-Module-Name: re.neotamia.schema` and `re.neotamia.schema.kotlin`).

## Build: steps (to do before any library code)

1. **Catalog**: add `junit = 6.x` (BOM `org.junit:junit-bom`), `junit-jupiter`, `junit-platform-launcher`,
   `networknt-json-schema-validator = 3.x` (latest stable verified at the time of implementation, pinned),
   keep `shadow` (only `ntschema-application` applies it, no library).
2. **`ntschema-java`**: takes from `ntschema-build` the repositories, the group, the version, the archive
   name, jacoco, Spotless and the publication. Adds `java-library`, `toolchain 21`, `options.release = 21`,
   `-Xlint:all -Werror` for `compileJava`, `-Xdoclint:all` for `javadoc`, `withSourcesJar/withJavadocJar`,
   `Automatic-Module-Name`, `useJUnitPlatform()`, JUnit test dependencies. No Kotlin, no Shadow. `copyJars`
   copies `tasks.jar`. Uniform group `re.neotamia.schema` for all modules; artifacts `ntschema-core`,
   `ntschema-kotlin`.
3. **`ntschema-kotlin`**: applies `ntschema-java`, then `kotlin("jvm")`, `jvmToolchain(21)`,
   `explicitApi()`, ktlint; `kotlin-test-junit5` in test. The stdlib is declared explicitly
   (`kotlin.stdlib.default.dependency=false` stays in `gradle.properties`).
4. **`modules/core`**: `id("ntschema-java")`, removes `Main.kt` and the `kotlin/` directories, creates
   `src/main/java` and `src/test/java`. `verifyNoRuntimeDependencies` task (wired to `check`): fails if the
   resolved graph of `runtimeClasspath` contains anything other than the project itself.
5. **`modules/kotlin`**: new module, `id("ntschema-kotlin")`, `api(projects.modules.core)`,
   `api(kotlin("stdlib"))`.
6. **`AGENTS.md`**: Java 21 stack (core) + Kotlin layer (`kotlin` module), the two conventions, the rule
   "Kotlin only in the modules that contain it", core tests in Java, no fat JAR, test dependencies only for
   the reference validator, pointer to the constitution.
7. Verification: `./gradlew spotlessApply build` green on an empty core (one smoke test), and
   `./gradlew :modules:core:dependencies --configuration runtimeClasspath` empty.

## Implementation order (indicative, detailed by /speckit-tasks)

1. Build (above).
2. Internal utilities tested on their own: `JsonText` (escaping, numbers), `JsonValues` (defensive copy,
   JSON equality, number classification), `Path` (RFC 9535 renderings).
3. Model + builders + `SchemaDocument` (construction rules of [data-model.md](data-model.md)).
4. draft-07 writer (US1), golden + meta-schema; then 2020-12 (US3) and definition extraction (US4).
5. Validator + report (US2), verdicts compared to networknt; formats; cycles; severity options.
6. Performance (SC-006).
7. Kotlin module (US5).

## Open points

- **NTConfig specs to align** (outside this repository, do not modify here): the specs `001-editor-schema`
  and `002-config-validation` write the paths `servers[2].port` (now `$.servers[2].port`); 002 plans
  categories specific to NTConfig (precision loss, number expected/text found, adapter, assertion) that
  become integrator categories `ntconfig:*`; the strict mode is set by the severity options
  (`unknown-key`, `decimal-for-integer`). To carry over into the roadmap or the NTConfig specs.
- **Local date-time without seconds**: `LocalDateTime.toString()` omits zero seconds
  (`2026-01-01T10:00`). The local patterns therefore accept optional seconds (R7). To confirm on the
  NTConfig side according to the format actually written by night-config.
- **Exact version of networknt 3.x and of JUnit 6**: to pin at the time of implementation (check the
  latest stable and the Java 21 compatibility).
- **Published KDoc**: the Javadoc JAR of the Kotlin module will be empty without Dokka; add Dokka later if
  the publication requires it (build dependency only).
- **Host JSON libraries** (Spring, Ktor, Minecraft integrations): the application usually already carries
  Jackson 2 (`com.fasterxml.jackson`, Spring Boot 3), Jackson 3 (`tools.jackson`) or kotlinx.serialization
  (Ktor), and `core` can borrow none of them without imposing a version — the two Jackson lines do not even
  share a namespace. The integration point stays `toTree()`: the host serialises the tree with its own
  mapper, which is why FR-012 exists. If a first-class bridge is wanted later, it belongs in a separate
  optional module (`ntschema-jackson`, or a serialiser SPI injected into `SchemaWriter`), the dependency
  living there and not in `core`, and the contract having to restate what byte-for-byte determinism
  (FR-014) means on that path. Nothing to decide for 001: `toJson` remains the canonical output.

## Complexity Tracking

No gap to the constitution.
