# Implementation Plan: Full coverage of the JSON Schema vocabulary

**Branch**: `plan/002-json-schema-coverage` (on `spec/002-json-schema-coverage`) | **Date**: 2026-12-25 | **Spec**: [spec.md](spec.md)

**Input**: Feature specification from `specs/002-json-schema-coverage/spec.md`

## Summary

Spec 002 brings the model, the writer, the validator, the report and the Kotlin DSL to the whole assertion
and applicator vocabulary of draft-07 and 2020-12, without changing a single output or report of a model
built with the API of spec 001 (SC-007), and without any runtime dependency (FR-061).

The approach, decided in [research.md](research.md):

- **Model** (R1 to R5): the typed shapes of spec 001 stay, and gain the keywords of their JSON type
  (`required`, dependencies, patterns of keys, key names, `contains`, tuple rest modes…). Every shape gains a
  common part: the logic (`allOf`, `anyOf`, `oneOf`, `not`, `if`/`then`/`else`), the anchors and the new
  annotations. Three shapes join the sealed hierarchy: `UnionSchema` (several types or none, with typed
  members), `ConstSchema` and `VerdictSchema` (`true`/`false`). That is a `!` for exhaustive switches, marked
  and announced. Resources are documents: a `SchemaDocument` can be embedded as a definition, with its own
  `$id` and definitions, which is what `$dynamicRef` needs and what spec 003 will reuse for its embedding.
- **Writing** (R6 to R8): one keyword order that keeps every keyword of spec 001 in its relative place; the
  dialect translations (`dependencies`, `items`/`additionalItems`, anchors); a `DialectException` listing
  every construct draft-07 cannot express; three compositions written as the spec 001 reference form they
  spell (FR-042).
- **Validation** (R9 to R12, R14): the iterative traversal of spec 001 gains *frames* (the evaluation of a
  part, with its verdict decided with the default severities, its anomalies and its annotations) and a
  `Join` task that combines them; models of spec 001 never create a frame. Annotations are collected only
  where an unevaluated keyword needs them; dynamic references follow a scope of documents; key selection
  (FR-057) evaluates one alternative instead of all; in-place reference cycles are refused at construction,
  so every validation terminates.
- **Report** (R13): seven new core categories, anomalies that hold the anomalies of each alternative (full
  paths) and the selection of FR-057, data order across merged parts, identical anomalies once, indented held
  lines in `format()`.
- **Formats and patterns** (R15 to R19): every format of FR-020 as a scanner, IDNA2008 with the Unicode data
  the JDK gives plus generated UCD 15.0.0 tables for what it lacks (never `java.net.IDN`, which is IDNA2003);
  one ECMA-262 parser in Unicode mode serving the `regex` format and a translator to `java.util.regex` with
  the ECMA-262 meaning, which replaces the whitelist of spec 001 without changing any pattern it accepted.
- **Tests** (R21): networknt 3.0.9 stays the reference validator, now with its GraalJS regular expression
  engine; GraalJS (test only) is also the ECMA-262 oracle of the patterns and of the `regex` format; format
  corpora from the RFCs and the official suite; curated suite cases checked four ways; no test-only reader
  (spec 003 runs the full suite).

## Technical Context

**Language/Version**: Java 21 (core, Gradle toolchain); Kotlin 2.5.0 for `modules/kotlin` (catalog).

**Primary Dependencies**: none at runtime for `core` (unchanged). `kotlin`: `core` + `kotlin-stdlib` as
`api` (unchanged). Test, core only: JUnit 6.1.3 (BOM), networknt `json-schema-validator` 3.0.9, Jackson 3.1.8
(both present), and new: GraalJS 25.0.1 (`org.graalvm.js:js-language`, `org.graalvm.truffle:truffle-runtime`,
the optional dependencies networknt 3.0.9 builds its `GraalJSRegularExpressionFactory` against).

**Storage**: N/A (library). Test resources gain RFC corpora, more suite excerpts (same pinned tag), UCD
15.0.0 data files and the IANA IDNA derived property table for Unicode 15.0.0.

**Testing**: JUnit Platform; Java tests in the core, Kotlin tests in the DSL module; goldens, meta-schema
conformance, verdict parity with networknt in both dialects, differential pattern tests against GraalJS,
`performanceTest` for SC-006 and SC-008.

**Target Platform**: any JVM 21+, Minecraft environments included: no reflection, no `ServiceLoader`, no
logging, no dependency (unchanged). The Unicode-dependent checks are exact on JDK 21 (Unicode 15.0) and
documented for later JDKs (R16, R24).

**Project Type**: multi-module library (Gradle), unchanged layout.

**Performance Goals**: SC-008: 10,000 values each checked by a `oneOf` of three in < 300 ms (median of 5
after warm-up); SC-006 of spec 001 (10,000 values < 100 ms) still holds for its models.

**Constraints**: SC-007 byte-identical outputs and reports for spec 001 models; deterministic output;
iterative validation, never an exception because of the data, termination on cyclic data and recursive
models (FR-056); exact ECMA-262 meaning of patterns (FR-030); every written schema valid against its
meta-schema (SC-001).

**Scale/Scope**: 6 user stories, about 45 keywords across two dialects, 3 new shapes, 7 new
categories, 13 new formats, the full ECMA-262 pattern grammar; delivered in six phases (R22).

No `NEEDS CLARIFICATION` remains: every open technical point is decided in [research.md](research.md).

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| Principle / constraint | Check in this plan | Status |
|---|---|---|
| I. Zero runtime dependency in the core | Formats, Punycode, IDNA and the pattern translator are written in `internal`; the Unicode data the JDK lacks is a generated Java table, not a library; GraalJS, networknt and Jackson stay `testImplementation`, checked by `verifyNoRuntimeDependencies` and the POM test (SC-010). | ✅ |
| II. Java for the core, Kotlin as a layer | Everything is in the Java core; each DSL function calls one core builder method; no Kotlin in `modules/core`. | ✅ |
| III. Stable and shared contract | The model stays immutable; the report grows by addition only (FR-054); integrators build held alternatives and selections with the public builder. The new permits of `Schema`/`SchemaBuilder` are an incompatible change for exhaustive switches: marked `!`, written in the changelog and announced to NTConfig (R1, "Open points"). Everything else is additive (contracts/java-api.md, Compatibility). | ✅ (with the `!` of R1) |
| IV. Conforming and deterministic output | Every new golden and generated schema is checked against its meta-schema; the keyword order is fixed (R6); draft-07 refuses instead of approximating (R7); the validation returns a complete report and never throws (R9, R12); the library still reads no annotation and no class. | ✅ |
| V. Tests first | Every phase starts with failing tests (goldens, data sets, suite cases); verdicts compared with networknt in both dialects (SC-002); pattern matches compared with an ECMA-262 engine (SC-005). | ✅ |
| Java 21 toolchain, conventions in `buildSrc` untouched | Only `gradle/libs.versions.toml` and the module scripts change (GraalJS test dependencies in `modules/core`, ABI validation and nothing else in `modules/kotlin`). | ✅ |
| Spotless, OpenRewrite `UpgradeToJava21` | Unchanged gates; the generated Unicode table is formatted like any source (or kept as a resource read at class initialisation if its size makes the formatter slow, decided at implementation, both zero-dependency). | ✅ |
| `final` everywhere, Javadoc/KDoc on every public API | Unchanged rules; `-Xdoclint:all` and `explicitApi()` enforce them. | ✅ |
| Dependencies in `gradle/libs.versions.toml` | `graaljs = "25.0.1"` and its two libraries added to the catalog. | ✅ |
| No fat JAR for libraries | Unchanged. | ✅ |

No gap: the Complexity Tracking section stays empty.

**Post-design re-check (Phase 1)**: the contracts add no dependency, no reflection and no public record other
than the frozen single-component markers of `TupleSchema.Rest` (same rule as `ObjectSchema.Additional`).
`Reference`, `Logic`, `Anomaly.Alternative`, `Anomaly.Selection` and `DialectException.Refusal` are final
classes so they can grow. The only incompatible change is the one Principle III allows with a `!` (R1), and
the Kotlin module keeps its ABI (R20). ✅

## Project Structure

### Documentation (this feature)

```text
specs/002-json-schema-coverage/
├── spec.md
├── plan.md              # this file
├── research.md          # Phase 0: decisions R1 to R24
├── data-model.md        # Phase 1: entities added to spec 001's
├── quickstart.md        # Phase 1: verification scenarios
├── contracts/
│   ├── java-api.md          # additions to the public API of the core
│   ├── json-schema-output.md# keyword mapping, order, dialects, refusals, FR-042 forms
│   ├── report-format.md     # new categories, held alternatives, order, duplicates, format()
│   ├── kotlin-dsl.md        # additions to the DSL
│   ├── patterns.md          # ECMA-262 inventory: translated, refused, syntax errors
│   └── formats.md           # every format with its RFC rule
├── checklists/requirements.md
└── tasks.md             # Phase 2 (/speckit-tasks, not created here)
```

### Source Code (repository root)

```text
gradle/libs.versions.toml                     # + graaljs 25.0.1 (js-language, truffle-runtime)

modules/core/
├── build.gradle.kts                          # + GraalJS testImplementation; test JVM property for GraalJS warnings
└── src/
    ├── main/java/re/neotamia/schema/
    │   ├── Schema.java, SchemaBuilder.java   # permits, logic, anchors, annotations
    │   ├── Logic.java, Reference.java        # new
    │   ├── UnionSchema.java, ConstSchema.java, VerdictSchema.java   # new shapes
    │   ├── ObjectSchema.java, ArraySchema.java, TupleSchema.java, MapSchema.java,
    │   │   EnumSchema.java, RefSchema.java, Metadata.java, Schemas.java, StringFormat.java  # extended
    │   ├── SchemaDocument.java               # embedded documents, new build rules
    │   ├── write/      SchemaWriter.java, DialectException.java (new)
    │   ├── validate/   Anomaly.java (+ Alternative, Selection), Category.java, ValidationOptions.java,
    │   │               ValidationReport.java
    │   └── internal/
    │       ├── TreeWriter.java               # order, new keywords, documents, FR-042 forms
    │       ├── DialectCheck.java             # new: draft-07 refusals, run before writing
    │       ├── DefinitionPlanner.java        # planned per document
    │       ├── ModelGraph.java               # new: walk of every shape, resources, resolutions, in-place cycles
    │       ├── Traversal.java                # frames and joins
    │       ├── Frame.java, Prepared.java     # new: per-part evaluation; facts computed at Validator.of
    │       ├── Patterns.java                 # same entry point, now parser + translator
    │       ├── regex/      EcmaParser.java, EcmaNode.java, JavaTranslator.java       # new
    │       ├── Formats.java                  # dispatch, spec 001 checks kept
    │       ├── format/     Durations, Hostnames, Idna, Punycode, IpAddresses, Iris,
    │       │               UriTemplates, JsonPointers (new)
    │       └── unicode/    UnicodeTables.java (generated), CaseFolding.java (new)
    └── test/
        ├── java/re/neotamia/schema/
        │   ├── testing/    NetworkntReferenceValidator (GraalJS regex), GraalJs (ECMA-262 oracle),
        │   │               LegacyPatterns (spec 001 translator, oracle of SC-005), SuiteCase, SuiteCatalog
        │   ├── internal/regex/    EcmaParserTest, EcmaPatternsTest, EcmaDifferentialTest,
        │   │                      LegacyPatternsDifferentialTest
        │   ├── internal/unicode/  UnicodeTablesGenerator, UnicodeTablesTest, IdnTablesTest
        │   └── …                  RequiredKeysTest, DependenciesTest, CompositionTest, KeySelectionTest,
        │                          AlternativeReportTest, ReferenceFormsTest, KeysItemsValuesTest,
        │                          UnionSchemaTest, VerdictSchemaTest, UnevaluatedTest, DynamicScopeTest,
        │                          EmbeddedDocumentTest, DialectRefusalTest, SuiteCaseTest,
        │                          CompositionPerformanceTest (tag performance)
        └── resources/
            ├── test-suite/{draft7,draft2020-12}/…   # more files, same pinned tag, README table extended
            ├── rfc-corpora/<format>.json             # examples of each RFC section, with the section
            ├── ucd/15.0.0/…                           # CaseFolding, DerivedCoreProperties (DICP),
            │                                          # DerivedJoiningType, DerivedCombiningClass, with licence
            ├── iana/idna-tables-15.0.0.csv            # derived property oracle, with its source
            ├── golden/<case>.<dialect>.json           # new cases only; spec 001 goldens untouched
            └── datasets/<case>/{valid,invalid}/*.json

modules/kotlin/
├── build.gradle.kts                          # + ABI validation of the Kotlin Gradle plugin
└── src/
    ├── main/kotlin/re/neotamia/schema/kotlin/   # Builders.kt (MetaScope additions, new factories),
    │                                            # Scopes.kt (ArrayScope, TupleScope, MapScope)
    └── test/kotlin/re/neotamia/schema/kotlin/   # DSL ↔ Java equivalence on every new golden

README.md                                     # new constructs, IDN note, `!` of the sealed hierarchy
```

**Structure Decision**: the two modules of spec 001, unchanged layout. New internal code is grouped in
sub-packages of `internal` (`regex`, `format`, `unicode`), all documented as "not an API" and excluded from
the published Javadoc like `internal` itself.

## Delivery phases (input of `/speckit-tasks`)

Each phase is one PR, or two where noted, green on its own (`build`, `performanceTest`, the spec 001 goldens
and reports), and brings its Java API, its Kotlin forms, its goldens, data sets and suite cases. Order and
dependencies: [research.md](research.md) R22.

| Phase | Stories | Content | Depends on |
|---|---|---|---|
| 1a | - | Frames and `Join` introduced in `Traversal` under the unchanged spec 001 suite (no new behaviour); `ModelGraph` replacing the ad hoc walks of `SchemaDocument` and `Traversal`; ABI baseline of the Kotlin module | - |
| 1b | US1 (P1) | `required`, `requiredProperty`, dependencies, property counts, `missing-key`; keyword order of R6; dependency translations; the refusal of a required key a closed object forbids | 1a |
| 2 | US2 (P1) | `Logic` on every shape, `ConstSchema`, the composition categories, held alternatives and selection (R13, R14), data-order merge and deduplication, no cascade, in-place cycle refusal, FR-042 forms, `CompositionPerformanceTest` (SC-008) | 1b |
| 3 | US3 (P1) | ECMA-262 parser (R17) for `regex`; every format of R15; Punycode, IDNA, generated Unicode tables and their generator; `checkFormats`; GraalJS in the test harness and in networknt | 1a |
| 4 | US4 (P2) | `patternProperties`, `propertyNames`, `contains` and bounds, tuple rest modes and bounds, `UnionSchema`, `VerdictSchema`, enumerations of containers, the annotations of R2 | 2 |
| 5 | US5 (P2) | translator of R18 on the parser of phase 3, `LegacyPatterns`, SC-005 and the GraalJS differential corpus | 3 |
| 6 | US6 (P3) | embedded documents, anchors, `Reference` kinds, dynamic references and scope, annotations and `unevaluated*`, the draft-07 refusals of R7 with `DialectException` | 2, 4 |
| 7 | - | README, changelog (`feat(core)!` of R1 recorded), quickstart run end to end | all |

Phases 3 and 5 can run in parallel with 2 and 4 (they touch `Patterns`, `Formats` and the test harness only).
The `!` commits are the ones of phases 2 (`ConstSchema`), 4 (`UnionSchema`, `VerdictSchema`).

## Open points

- **NTConfig to inform** (outside this repository): the new permits of `Schema` (`!`), the new categories
  (its reports may now hold `missing-key` and composition anomalies), `checkFormats`, and that an object can
  now require keys. To carry into `NTConfig/docs/roadmap.md` (constitution, "Development flow").
- **Spec 003, list of deliberate refusals** (not edited here): its FR-007 lists two refusals of documents
  that JSON Schema accepts; the construction refusals of spec 001 and of R5 (inverted bounds of every kind, a
  required key a closed object forbids, an in-place reference cycle) are in the same situation and belong in
  that list (R23).
- **Choices to confirm at review**, decided here because the spec leaves them technical:
  `relative-json-pointer` follows the 2020-12 grammar in both dialects (R15); `hostname` accepts one trailing
  dot unless the pinned suite says otherwise, in which case the suite decides and this plan's rule follows
  it (R15); anchors and `$id` live only on documents and definitions (R4).
- **To verify when the phase starts**: GraalJS 25.0.1 on the JDK 21 toolchain in interpreter mode (fallback:
  the newest version networknt accepts that runs on JDK 21); the availability of the IANA derived property
  table for Unicode 15.0.0 (fallback: the table computed from the UCD files by the RFC 5892 algorithm, checked
  against the IDN cases of the suite only); the name and stability of the ABI validation of the Kotlin Gradle
  plugin 2.5 (fallback: a test that compares the public declarations of the module with a committed list).
- **SC-002 exclusions**: the list starts empty; each entry is a format case where networknt and the corpus
  disagree, or the index manipulation of `relative-json-pointer`, with its reason.

## Complexity Tracking

No gap to the constitution.
