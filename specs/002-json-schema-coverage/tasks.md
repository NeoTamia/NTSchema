---

description: "Task list: full coverage of the JSON Schema vocabulary"
---

# Tasks: full coverage of the JSON Schema vocabulary

**Input**: documents of `specs/002-json-schema-coverage/`

**Prerequisites**: [plan.md](plan.md), [spec.md](spec.md), [research.md](research.md),
[data-model.md](data-model.md), [contracts/](contracts/), [quickstart.md](quickstart.md)

**Tests**: mandatory. The constitution (principle V, non-negotiable) requires a test that fails before each
new behaviour, and the comparison of the verdicts with a third-party reference validator.

**Organization**: the eleven delivery phases of [plan.md](plan.md) ("Delivery phases", R22), in their order:
1, 2, 3a, 3b, 3c, 4, 5, 6a, 6b, 6c, 7. Each phase is one branch and one PR, mergeable on its own: it ends on a
green gate and brings its Java API, its Kotlin forms, its golden files, corpora and data sets, and the
draft-07 refusal of every construct it introduces. The setup and the foundations live in phase 1 (the frame of
R9, `ModelGraph`, the refusal framework), because every later phase builds on them.

## Conventions (to read before any task)

Every convention of [the tasks of spec 001](../001-schema-model-validation/tasks.md#conventions-to-read-before-any-task)
holds (JDK, configuration cache, template files left untouched, red / green, golden files written by hand,
style, paths, references, commits), with these additions:

- **Branches**: phase *X* is branch `feat/002-<X>` (`feat/002-1`, `feat/002-3a`…), created from the branch of
  the phase it depends on in the table of "Dependencies & Execution Order" (phase 1 from
  `spec/002-json-schema-coverage`), stacked with `gh stack`. Never push from a task; the PR of a phase is a
  separate decision.
- **Gate of a phase** (last task of each phase): `./gradlew spotlessApply` then `./gradlew build` exits with
  code 0. `build` runs Spotless, `rewriteDryRun` (OpenRewrite `UpgradeToJava21`), the tests, JaCoCo,
  `verifyNoRuntimeDependencies` and `performanceTest` (wired to `check` by `modules/core/build.gradle.kts`),
  and the Kotlin ABI check (from T002). On top: `git diff --exit-code <base> -- modules/core/src/test/resources/golden/`
  lists only the golden files the phase adds (SC-007: no golden of spec 001 changes), and
  `./gradlew :modules:core:dependencies --configuration runtimeClasspath` shows `No dependencies` (SC-010).
- **Golden files** of this spec are named `golden/<case>.<dialect>.json` and written by hand from
  [contracts/json-schema-output.md](contracts/json-schema-output.md) before the code that produces them. A
  case that draft-07 cannot express has no draft-07 golden: its draft-07 writing is a test of
  `DialectException`.
- **Corpora**: suite excerpts come from the tag `Test-JSON-Schema-Acceptance-1.041` (commit
  `245a45abc90190c0bff04d97e6d2b541b4bb9f12`), copied verbatim to
  `modules/core/src/test/resources/test-suite/{draft7,draft2020-12}/…`, each one added to the table of
  `modules/core/src/test/resources/test-suite/README.md`. RFC corpora live in
  `modules/core/src/test/resources/rfc-corpora/<format>.json` (`{"valid": [{"text", "source"}], "invalid": […]}`,
  `source` naming the RFC and its section). Copying needs the network; nothing else does.
- **Draft-07 refusals**: each task that adds a construct draft-07 cannot express adds its refusal to
  `modules/core/src/main/java/re/neotamia/schema/internal/DialectCheck.java` and its case to
  `modules/core/src/test/java/re/neotamia/schema/write/DialectRefusalTest.java` in the same task (R7).
- **Breaking commits**: the commits that add a permit to `Schema` (`ConstSchema` T028, `UnionSchema` T085,
  `VerdictSchema` T087) are `feat(core)!:` with a `BREAKING CHANGE:` footer naming the new shape, which is
  what release-please turns into the changelog (there is no hand-written `CHANGELOG.md`, gap G1).
- **References**: "contract X" is `contracts/X.md`; "data-model.md `Entity.field`" is the canonical constraint
  of that field; "R n" is [research.md](research.md); "spec 001 T n" is a task of spec 001.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: parallelizable (resources, documents or another module only). As in spec 001, each module has one
  test source set, so its code tasks are never `[P]`: they follow each other in number order, in strict
  test → implementation pairs.
- **[USn]**: user story of `spec.md`. The tasks of the foundations (frame, `ModelGraph`, refusal framework,
  harness) and of phase 7 carry no story label.

## Gaps found between the documents

Found while preparing this list. None awaits a decision.

- **G1, changelog.** The plan spoke of "the changelog"; the repository has none by hand: release-please
  (`release-please-config.json`) builds the release notes from the conventional commits. Decision: the `!`
  commits carry a `BREAKING CHANGE:` footer (conventions above), T124 checks them, and the plan and R1 now say
  "release notes".
- **G2, Kotlin ABI.** `modules/kotlin/build.gradle.kts` says the module is unreleased, "so there is no binary
  compatibility to preserve", while the plan (R20, kotlin-dsl contract) promises an unchanged ABI. Decision:
  the contract wins, T002 records the baseline; the comment of the script is updated by T002.
- **G3, patterns of keys before phase 5.** `patternProperties` (phase 4) compiles its patterns with
  `internal/Patterns`, which keeps the whitelist of spec 001 until phase 5. Decision: phase 4 tests use
  patterns inside that whitelist; the translator of phase 5 (T099) serves `pattern` and `patternProperties` alike through that entry point, whichever of phases 4 and 5 merges first.
- **G4, the `xn--` hostname cases.** Suite 1.041 tests A-labels in `hostname.json`; phase 3b does not decode
  them (plan, phase 3b). Decision: T057 lists those case descriptions as "deferred to 3c" in
  `FormatsTest`, and T072 removes the list.

---

## Phase 1 (PR `feat/002-1`): frames, refusal framework and User Story 1 - Required keys and dependencies (Priority: P1) 🎯 MVP

**Goal**: the traversal evaluates parts in frames (R9), the writer can refuse a dialect (R7), and an object can
require keys, depend on keys and bound its number of properties (FR-001, FR-002).

**Independent test**: [quickstart.md](quickstart.md) rows "SC-007 guard" and "US1".

**Golden files added**: `required-keys`, `dependencies`, `property-counts`, `keyword-order-object`, each in
`draft-07` and `2020-12`. **Corpora added**: suite `required.json` (both dialects),
`dependentRequired.json`, `dependentSchemas.json` (2020-12), `dependencies.json` (draft7),
`minProperties.json`, `maxProperties.json` (both). **Draft-07 refusals added**: none (framework only).

### Setup and foundations

- [ ] T001 Create branch `feat/002-1` from `spec/002-json-schema-coverage` and record the baseline:
  `./gradlew build` exits with code 0 on the untouched tree, and
  `ls modules/core/src/test/resources/golden/ | wc -l` shows `26` (the golden files of spec 001, the guard of
  SC-007). **Done when**: both are observed.
- [ ] T002 Configure the ABI validation of the Kotlin Gradle plugin in `modules/kotlin/build.gradle.kts` (R20,
  kotlin-dsl contract "Checks"; gap G2): enable it, generate the dump of the public API of spec 001 and commit
  it under `modules/kotlin/api/`, check that `./gradlew :modules:kotlin:check` runs the ABI check; replace the
  comment that says there is no binary compatibility to preserve. Fallback if the plugin of the catalog has no
  usable ABI validation: `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/PublicApiTest.kt`, which
  compares the public declarations of the module (its class files read through `java.lang.reflect`) with
  a committed list. **Expected red**: adding a dummy public
  function to `Builders.kt` fails the check; revert. **Done when**: `./gradlew :modules:kotlin:check`.
  **Commit**: `build(kotlin): record the public API of the DSL`.
- [ ] T003 Write `modules/core/src/test/java/re/neotamia/schema/internal/ModelGraphTest.java`: the walk of
  every shape of a document gives the same shapes, in the same order and with the same locations as the
  current walk of `SchemaDocument` (`definitions.<name>.…`, `properties.x`, `items`, `items[0]`, `values`,
  `additionalProperties`), each instance once by identity, on `SampleModels` and on a tuple of a shape and
  itself nested forty times; it also exposes the children of a shape and the in-place edges (references only,
  for now). **Expected red**: does not compile (`ModelGraph` absent).
- [ ] T004 Create `modules/core/src/main/java/re/neotamia/schema/internal/ModelGraph.java` (iterative walk,
  locations, children, in-place edges) and use it in `SchemaDocument.Builder` (rules 1 to 3 of spec 001) and in
  `Traversal.compilePatterns`; `DefinitionPlanner` keeps its own walk of written paths but takes the children
  from `ModelGraph`. **Done when**: `./gradlew :modules:core:test` (the whole spec 001 suite unchanged, and
  `ModelGraphTest`).
- [ ] T005 Write `modules/core/src/test/java/re/neotamia/schema/internal/FrameTest.java` (R9), through the
  package-private API of the frame:
  - verdict with the default severities: an anomaly of a category whose default is `WARNING` never fails a
    frame, even when the options make it `ERROR`; one whose default is `ERROR` fails it even when the options
    make it `WARNING`; the reported severity still comes from the options;
  - merge: anomalies of two parts are stably sorted by emission position (the value before its children,
    the children in data order, at one position the parts in order), and a non-text key keeps the position of
    its entry;
  - identical anomalies (same position, path, category, severity, expected, found, message, cycle target,
    held anomalies) are kept once;
  - outside a `Join`, no position is recorded (the frame exposes it for the test);
  - the verdict is an enum with `PASS` and `FAIL` (room for spec 003's "undecided").

  **Expected red**: does not compile (`Frame` absent).
- [ ] T006 Create `modules/core/src/main/java/re/neotamia/schema/internal/Frame.java` and the `Join` task in
  `modules/core/src/main/java/re/neotamia/schema/internal/Traversal.java` (lazy anomaly list, verdict flag kept
  as anomalies arrive, emission positions only under a `Join`); no shape uses it yet. **Done when**:
  `./gradlew :modules:core:test` (FrameTest and the spec 001 suite).
  **Commit (T003 to T006)**: `refactor(core): walk the model once and evaluate parts in frames`.
- [ ] T007 Write `modules/core/src/test/java/re/neotamia/schema/write/DialectRefusalTest.java` (R7; data-model.md
  `DialectException.dialect`, `DialectException.refusals`, `DialectException.Refusal`): every model of `SampleModels` and every golden case
  of spec 001 writes in both dialects without exception; a refusal registered through a package-private hook of
  `DialectCheck` makes `toJson`, `writeJson` and `toTree` throw `DialectException` with `dialect()`, every
  refusal (location, construct) in writing order and a message listing them, and `writeJson` appends nothing to
  its `Appendable`. **Expected red**: does not compile.
- [ ] T008 Create `modules/core/src/main/java/re/neotamia/schema/write/DialectException.java` (public, final
  `Refusal`, Javadoc, `serialVersionUID`) and `modules/core/src/main/java/re/neotamia/schema/internal/DialectCheck.java`
  (walk of the document, empty list of refused constructs), called by
  `modules/core/src/main/java/re/neotamia/schema/write/SchemaWriter.java` before anything is written.
  **Done when**: `./gradlew :modules:core:test --tests '*DialectRefusal*' --tests '*Writer*'`.
  **Commit**: `feat(write): refuse a dialect before writing anything`.
- [ ] T009 [P] Copy the US1 suite excerpts listed in the header of this phase (paths of the tag under
  `tests/<dialect>/`), with the README rows.
- [ ] T010 Create the curated suite harness: `modules/core/src/test/java/re/neotamia/schema/testing/SuiteCatalog.java`
  (reads a copied suite file, finds a case by its description, returns its schema and its tests),
  `modules/core/src/test/java/re/neotamia/schema/testing/SuiteCase.java` (file, case description, dialect,
  model built in Java) and `modules/core/src/test/java/re/neotamia/schema/SuiteCaseTest.java`, which checks
  each registered case four ways (R21): the suite's expected verdict, networknt on the suite's schema,
  networknt on the schema NTSchema writes, and `Validator.isSuccess()`. Test of the harness:
  `modules/core/src/test/java/re/neotamia/schema/testing/SuiteCatalogTest.java` (a case found by description,
  an unknown description fails with the list of descriptions of the file). **Expected red**: does not compile.
  **Done when**: `./gradlew :modules:core:test --tests '*SuiteCatalog*'` (no case registered yet).

### User Story 1

- [ ] T011 [P] [US1] Write by hand the golden files of this phase
  (`modules/core/src/test/resources/golden/{required-keys,dependencies,property-counts,keyword-order-object}.{draft-07,2020-12}.json`)
  from contract json-schema-output "Dialects", "Shape mapping" and "Keyword order": `required` at its place
  after `additionalProperties`; `dependencies` in draft-07 holding the `dependentRequired` keys then the others,
  and a key with both kinds written once as `{"allOf": [{"required": […]}, {…}]}`; `dependentRequired` and
  `dependentSchemas` in 2020-12; `minProperties`, `maxProperties`. And the data sets
  `modules/core/src/test/resources/datasets/{required-keys,dependencies,property-counts}/{valid,invalid}/*.json`.
- [ ] T012 [US1] Write `modules/core/src/test/java/re/neotamia/schema/RequiredKeysTest.java` (US1 sc. 1, 2;
  edge cases on `required`; data-model.md `ObjectSchema.required`; report-format `missing-key`):
  `{"host": "a"}` gives one `missing-key` at `$`, expected `port`, found `object (1 entry)`; no required key:
  `{}` passes as in spec 001; a present `null` gives `missing-value`, never `missing-key`; missing keys in the
  order of `required`; `requiredProperty` = property + required; a key required twice is refused; a required
  key of a closed object without patterns of keys that is neither a property nor an extra name is refused at
  build, with its location; an extra name or an open object accepts it; writing compared with the golden
  files. **Expected red**: does not compile.
- [ ] T013 [US1] Implement: `ObjectSchema.required`, `required(String...)`, `requiredProperty(...)` in
  `modules/core/src/main/java/re/neotamia/schema/ObjectSchema.java` (data-model.md `ObjectSchema.required`,
  equality and `toBuilder()` included); `Category.MISSING_KEY` in
  `modules/core/src/main/java/re/neotamia/schema/validate/Category.java`; the check in `Traversal` (in the
  own-keyword order of report-format "Order of one validation"); `required` in
  `modules/core/src/main/java/re/neotamia/schema/internal/TreeWriter.java`. **Done when**:
  `./gradlew :modules:core:test --tests '*RequiredKeys*'`.
- [ ] T014 [US1] Write `modules/core/src/test/java/re/neotamia/schema/DependenciesTest.java` (US1 sc. 3, 4, 6;
  data-model.md `ObjectSchema.dependentRequired`, `ObjectSchema.dependentSchemas`): `ssl` without
  `certificate` gives `missing-key` expected `certificate (required by ssl)`; a dependent shape broken by the
  value reports its anomalies at their paths (through a frame and a `Join`, merged in data order); a key with
  both kinds applies both; a key listed twice in one dependency is refused; the translations of contract
  json-schema-output (golden files of T011), both dialects. **Expected red**: does not compile.
- [ ] T015 [US1] Implement `dependentRequired`, `dependentSchema` and their accessors in `ObjectSchema`, the
  dependent shape as an in-place part evaluated in its own frame (`Traversal`), its edge in `ModelGraph`, and the
  two translations in `TreeWriter`. **Done when**: `./gradlew :modules:core:test --tests '*Dependencies*'`.
- [ ] T016 [US1] Write `modules/core/src/test/java/re/neotamia/schema/PropertyCountsTest.java` (US1 sc. 5;
  data-model.md `ObjectSchema.minProperties`, `ObjectSchema.maxProperties`): out of bounds gives `invalid-size`
  (`size >= n`, found `object (N entries)`), `minProperties > maxProperties` is refused. **Expected red**: does
  not compile.
- [ ] T017 [US1] Implement `minProperties`/`maxProperties` on `ObjectSchema`, their check and their writing.
  **Done when**: `./gradlew :modules:core:test --tests '*PropertyCounts*'`.
- [ ] T018 [US1] Write `modules/core/src/test/java/re/neotamia/schema/write/KeywordOrderTest.java` (R6, FR-042):
  the internal keyword order of `TreeWriter` equals the list of contract json-schema-output "Keyword order";
  every written object of the golden files of this spec follows it; `keyword-order-object` golden files; every
  golden of spec 001 is still produced byte for byte. **Expected red**: does not compile (the order list is not
  exposed).
- [ ] T019 [US1] Replace the ad hoc order of `TreeWriter` by one order table (package-private, the full list of
  the contract) used by every shape. **Done when**: `./gradlew :modules:core:test --tests '*KeywordOrder*' --tests '*Writer*' --tests '*Dialect*'`.
  **Commit (T011 to T019)**: `feat(core): require keys and declare dependencies between keys`.
- [ ] T020 [US1] Extend `modules/core/src/test/java/re/neotamia/schema/validate/ReferenceVerdictTest.java` with
  the data sets of T011, both dialects (SC-002), and `modules/core/src/test/java/re/neotamia/schema/write/MetaSchemaConformanceTest.java`
  with the new golden files if it lists them (SC-001); register in `SuiteCaseTest` the cases of the excerpts of
  T009 that the model of this phase expresses. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*'`.
- [ ] T021 [US1] Kotlin (FR-060, SC-009, contract kotlin-dsl "Typed scopes"): add to
  `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/DslEquivalenceTest.kt` the cases of T011, then add
  `required`, `requiredProperty`, `dependentRequired`, `dependentSchema`, `minProperties`, `maxProperties` to
  `ObjectScope` in `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Builders.kt`, with KDoc. **Expected
  red**: the test does not compile. **Done when**: `./gradlew :modules:kotlin:check` (ABI dump updated with the
  additions only).
  **Commit (T020, T021)**: `feat(kotlin): require keys and declare dependencies in the DSL`.
- [ ] T022 Gate of phase 1 (conventions). **Done when**: the gate passes.

**Checkpoint**: required keys and dependencies written and validated in both dialects; spec 001 unchanged.

---

## Phase 2 (PR `feat/002-2`): User Story 2 - Logic and composition (Priority: P1)

**Goal**: every shape carries `allOf`, `anyOf`, `oneOf`, `not`, `if`/`then`/`else`; constants; the report holds
the alternatives and follows a selecting key (FR-003, FR-051 to FR-057, FR-042).

**Independent test**: [quickstart.md](quickstart.md) rows "US2 logic", "US2 FR-042", "SC-008".

**Golden files added**: `composition`, `conditional`, `not`, `const`, `key-selection` (the plugin actions of
contract json-schema-output "Example"), `reference-forms`, each in both dialects. **Corpora added**: suite
`allOf.json`, `anyOf.json`, `oneOf.json`, `not.json`, `if-then-else.json`, `const.json`, `enum.json`,
`ref.json`, `infinite-loop-detection.json` (both dialects). **Draft-07 refusals added**: none (every logic
keyword exists in draft-07).

- [ ] T023 [P] [US2] Write the golden files and data sets of this phase
  (`modules/core/src/test/resources/golden/{composition,conditional,not,const,key-selection,reference-forms}.{draft-07,2020-12}.json`,
  `modules/core/src/test/resources/datasets/{composition,conditional,key-selection,recursive-logic}/{valid,invalid}/*.json`)
  from contract json-schema-output ("Shape mapping", "Compositions in the shape of a reference form",
  "Example").
- [ ] T024 [P] [US2] Copy the US2 suite excerpts listed in the header, with the README rows.
- [ ] T025 [US2] Write `modules/core/src/test/java/re/neotamia/schema/LogicModelTest.java` (R2; data-model.md
  `Schema.logic`, `Logic.allOf`, `Logic.anyOf`, `Logic.oneOf`, `Logic.not`, `Logic.condition`, `Logic.then`, `Logic.otherwise`):
  `allOf`/`anyOf`/`oneOf` append, `not`/`when`/`then`/`otherwise` keep the last value; `then` or `otherwise`
  without `when` are kept; logic on a `RefSchema` is refused at build; builder overloads prefix locations
  (`allOf[1].minLength`); equality and `toBuilder()` keep the logic; `Logic.empty()` on every spec 001 model.
  **Expected red**: does not compile.
- [ ] T026 [US2] Create `modules/core/src/main/java/re/neotamia/schema/Logic.java`, add `logic()` to
  `modules/core/src/main/java/re/neotamia/schema/Schema.java` and the final methods to
  `modules/core/src/main/java/re/neotamia/schema/SchemaBuilder.java`, carried by every shape (equality,
  `toBuilder()`), the logic members as in-place edges in `ModelGraph`, and their writing in `TreeWriter`
  (`allOf`, `anyOf`, `oneOf`, `not`, `if`, `then`, `else`, each written even without the others).
  **Done when**: `./gradlew :modules:core:test --tests '*LogicModel*' --tests '*Writer*'`.
  **Commit (T025, T026)**: `feat(core): give every shape the logic keywords`.
- [ ] T027 [US2] Write `modules/core/src/test/java/re/neotamia/schema/ConstSchemaTest.java` (data-model.md
  `ConstSchema.value`; US4 sc. 6 shares it): `constant("v2")` with `"v3"` gives `not-in-enum` expected `"v2"`;
  `1` equals `1.0`; an object constant compares by JSON equality; `constant(null)` and a `nullable` constant are
  refused; written `const` in both dialects. **Expected red**: does not compile.
- [ ] T028 [US2] Create `modules/core/src/main/java/re/neotamia/schema/ConstSchema.java` (and its builder), add
  it to the permits of `Schema` and `SchemaBuilder`, `Schemas.constant(Object)`, its writing and its check.
  **Done when**: `./gradlew :modules:core:test --tests '*ConstSchema*'`.
  **Commit**: `feat(core)!: add the constant shape` with the footer
  `BREAKING CHANGE: Schema permits ConstSchema; an exhaustive switch over Schema needs a new branch.`
- [ ] T029 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/AnomalyAlternativesTest.java`
  (FR-054; data-model.md `Anomaly.alternatives`, `Anomaly.selection`, `Anomaly.Alternative.index`,
  `Anomaly.Alternative.anomalies`, `Anomaly.Selection.key`, `Anomaly.Selection.alternative`,
  `Anomaly.Selection.anomalies`; report-format "Anomalies held by an anomaly", "Line of format()",
  "Integrators"): builder `alternative(index, anomalies)` with strictly increasing indexes, `selection(...)`;
  `prefixed(Path)` moves held anomalies and selection anomalies; `Anomaly.withSeverity` changes the anomaly only,
  `ValidationReport.withSeverity` at every depth; `isSuccess()`, `errors()`, `warnings()` read the top level
  only; `format()` gives exactly the three examples of the contract, and an unchanged line for every other
  anomaly; an integrator category may hold alternatives. Extend
  `modules/core/src/test/java/re/neotamia/schema/validate/IntegratorReportTest.java` with such a report.
  **Expected red**: does not compile.
- [ ] T030 [US2] Implement `Anomaly.Alternative`, `Anomaly.Selection`, the builder methods and accessors in
  `modules/core/src/main/java/re/neotamia/schema/validate/Anomaly.java`, the recursive `prefixed`, the recursive
  `withSeverity` and the held lines of `format()` in
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationReport.java`, and the constants
  `NO_ALTERNATIVE_MATCHES`, `SEVERAL_ALTERNATIVES_MATCH`, `FORBIDDEN_SHAPE` in `Category`. **Done when**:
  `./gradlew :modules:core:test --tests '*AnomalyAlternatives*' --tests '*IntegratorReport*' --tests '*ValidationReport*'`.
  **Commit (T029, T030)**: `feat(validate): let an anomaly hold the anomalies of each alternative`.
- [ ] T031 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/CompositionTest.java` (US2 sc. 1 to
  6 and 9; FR-051 to FR-053, FR-056; report-format "Order of one validation", "Identical anomalies",
  "Not reported"): `42` against text-or-object gives one `no-alternative-matches` holding each alternative;
  two matches of `oneOf` give `several-alternatives-match` holding both; `allOf` broken twice reports both at
  their paths, merged in data order, a duplicate once; a closed object in `allOf` refuses the keys of the other
  members; `not` matched gives `forbidden-shape`; the condition reports only the applying branch, never the
  condition; `if` alone and `then` without `if` change nothing; `25565.0` matches an integer alternative; with
  `unknown-key → WARNING` in the options, an alternative failing only on an unknown key still fails (default
  severities, FR-052); no cascade after `wrong-type`; the anomalies of the matching alternatives of a successful
  `anyOf` are reported; recursive logic through references over 50 levels terminates with full paths.
  **Expected red**: the logic is written but not validated (assertions fail).
- [ ] T032 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/AlternativeReportTest.java`
  (SC-003): for every `no-alternative-matches` and `several-alternatives-match` produced by the data sets of
  T023 and by the suite cases of this phase, outside FR-057, each held alternative equals
  `Validator.of(document of that alternative).validate(value).prefixed(path of the value)`; the test also fails
  when a data set expected to produce a composition anomaly produces none. **Expected red**: no composition
  anomaly is produced yet.
- [ ] T033 [US2] Implement the evaluation of the logic in `Traversal` with frames and `Join` (R9): own keywords
  first, then the parts in keyword order, verdict with the default severities, what is reported and what is
  held, no cascade, data-order merge and deduplication. **Done when**:
  `./gradlew :modules:core:test --tests '*Composition*' --tests '*AlternativeReport*'` and the spec 001 suite.
- [ ] T034 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/KeySelectionTest.java` (US2 sc. 7,
  8; FR-057; SC-011; R14; report-format "Key selection"): ten actions fixing `type` to their constant; `volum`
  typo holds only the `sound` alternative (`missing-key` `volume`, `unknown-key` `volum`) with
  `selection()` = `type`, index; `"sond"` holds one `not-in-enum` at `$.type` listing every value, with the
  suggestion; no `type` holds one `missing-key`; selection through references and through an `EnumSchema`
  (nullable included); no selection when two alternatives share a value (`1` and `1.0`), when an alternative
  is not an object, or when the value is not an object (full report); verdicts equal to networknt.
  **Expected red**: the full report is produced instead of the selection.
- [ ] T035 [US2] Create `modules/core/src/main/java/re/neotamia/schema/internal/Prepared.java` (facts computed at
  `Validator.of`: has logic, selecting key of each composition, compiled patterns moved from `Traversal`) and
  evaluate only the selected alternative in `Traversal`. **Done when**:
  `./gradlew :modules:core:test --tests '*KeySelection*' --tests '*Composition*'`.
- [ ] T036 [US2] Write `modules/core/src/test/java/re/neotamia/schema/write/ReferenceFormsTest.java` (FR-042, R8,
  contract json-schema-output "Compositions in the shape of a reference form"): the three compositions write
  the text of the spec 001 reference they spell, in both dialects (the third in draft-07 only), with the inner
  reference bare even when its target accepts `null`; their report stays a composition report.
  **Expected red**: the natural writing differs for the target that accepts `null`.
- [ ] T037 [US2] Implement the recognition of the three forms in `TreeWriter`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceForms*'`.
- [ ] T038 [US2] Write `modules/core/src/test/java/re/neotamia/schema/InPlaceCycleTest.java` (R5, FR-056,
  data-model.md `SchemaDocument` rule 2): `A = allOf(ref B)`, `B = anyOf(ref A)` refused with the location and
  the cycle; a cycle through `not`, `if`, `then`, `else` and dependent shapes refused; a recursion through
  `properties` or `items` accepted; spec 001's `A = ref B`, `B = ref A` still refused with its message.
  **Expected red**: the first document builds.
- [ ] T039 [US2] Extend the cycle check of `SchemaDocument.Builder` to every in-place edge of `ModelGraph`.
  **Done when**: `./gradlew :modules:core:test --tests '*InPlaceCycle*' --tests '*SchemaDocument*'`.
  **Commit (T031 to T039)**: `feat(core): validate compositions and report their alternatives`.
- [ ] T040 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/CompositionPerformanceTest.java`
  (tag `performance`, SC-008, R12): 10,000 values each checked by a `oneOf` of three objects, conforming data and
  data where every value fails, median of 5 calls after warm-up below 300 ms each, protocol of
  `ValidationPerformance` of spec 001; the two SC-006 classes of spec 001 unchanged. **Done when**:
  `./gradlew :modules:core:performanceTest` (fix the frame allocation if it fails, never the threshold).
- [ ] T041 [US2] Verdicts and conformance (SC-001, SC-002): data sets of T023 in `ReferenceVerdictTest`, both
  dialects; new golden files in `MetaSchemaConformanceTest`; suite cases of T024 in `SuiteCaseTest`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*'`.
- [ ] T042 [US2] Kotlin: cases of T023 in `DslEquivalenceTest.kt`, then `allOf`, `anyOf`, `oneOf`, `not`,
  `condition(test, then, otherwise)`, `then`, `otherwise` on `MetaScope` and `constant(...)` on `ShapeFactory`
  in `Builders.kt` (contract kotlin-dsl "Common part", "New factories"). **Expected red**: does not compile.
  **Done when**: `./gradlew :modules:kotlin:check`.
  **Commit (T040 to T042)**: `feat(kotlin): compose shapes in the DSL`.
- [ ] T043 Gate of phase 2. **Done when**: the gate passes.

**Checkpoint**: the two P1 stories of logic and required keys delivered; reports hold alternatives.

---

## Phase 3a (PR `feat/002-3a`): User Story 3 - Formats, part 1: parser, `regex` and the GraalJS harness (Priority: P1)

**Goal**: an ECMA-262 2025 parser in Unicode mode (R17), the `regex` format, the annotation mode of formats
(FR-022), and ECMA-262 patterns in the reference validator (R21).

**Independent test**: `./gradlew :modules:core:test --tests '*EcmaParser*' --tests '*Format*' --tests '*ValidationOptions*' --tests '*GraalJs*'`.

**Golden files added**: `formats-regex` (both dialects). **Corpora added**: suite `optional/format/regex.json`
(both dialects); `modules/core/src/test/resources/patterns/syntax.json` (every construct of contract patterns,
valid and invalid). **Draft-07 refusals added**: none.

- [ ] T044 Add to `gradle/libs.versions.toml` the version `graaljs = "25.0.1"` and the libraries `graalSdk`
  (`org.graalvm.sdk:graal-sdk`), `graalJsLanguage` (`org.graalvm.js:js-language`), `graalTruffleRuntime`
  (`org.graalvm.truffle:truffle-runtime`); add them as `testImplementation` to
  `modules/core/build.gradle.kts`, with the system property `polyglot.engine.WarnInterpreterOnly=false` on every
  `Test` task. **Done when**: `./gradlew :modules:core:dependencies --configuration testRuntimeClasspath | grep -c 'org.graalvm'`
  is above 0 and `./gradlew :modules:core:verifyNoRuntimeDependencies` passes (FR-061).
- [ ] T045 Write `modules/core/src/test/java/re/neotamia/schema/testing/GraalJsTest.java`: a context with
  `js.ecmascript-version=2025` compiles `(?i:a)` and `(?<y>a)|(?<y>b)` with the `u` flag, refuses `\a` with
  `u`, matches `/\p{L}/u` on `é`; one shared context, closed at the end of the JVM. **Expected red**: does not
  compile.
- [ ] T046 Create `modules/core/src/test/java/re/neotamia/schema/testing/GraalJs.java` (`isValid(pattern)`,
  `find(pattern, text)`, the shared context). **Done when**: `./gradlew :modules:core:test --tests '*GraalJs*'`.
- [ ] T047 Write `modules/core/src/test/java/re/neotamia/schema/testing/UnicodeRegularExpressionFactoryTest.java`
  (R21): networknt, through `NetworkntReferenceValidator`, validates a **draft-07** schema
  `{"pattern": "^\\p{L}$"}` against `"é"` (valid), `{"pattern": "^\\u{1F600}$"}` and `^.$` against `"😀"`
  (valid), which its own factory gets wrong in draft-07. **Expected red**: those draft-07 cases fail with the
  default JDK engine.
- [ ] T048 Create `modules/core/src/test/java/re/neotamia/schema/testing/UnicodeRegularExpressionFactory.java`
  (a networknt `RegularExpressionFactory` compiling `new RegExp(p, "u")` through `GraalJs`) and give it to the
  registry in `modules/core/src/test/java/re/neotamia/schema/testing/NetworkntReferenceValidator.java`.
  **Done when**: `./gradlew :modules:core:test --tests '*UnicodeRegularExpressionFactory*' --tests '*ReferenceVerdict*' --tests '*ReferenceValidator*'`.
  **Commit (T044 to T048)**: `test(core): compare patterns with an ECMA-262 engine in Unicode mode`.
- [ ] T049 [P] [US3] Copy the suite `optional/format/regex.json` of both dialects and write
  `modules/core/src/test/resources/patterns/syntax.json` (each row of contract patterns: a pattern, valid or
  not, the construct and its code point index when refused).
- [ ] T050 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/EcmaParserTest.java` (R17,
  contract patterns "Three outcomes", "Syntax errors"): every pattern of `syntax.json` is accepted or refused
  as listed, a refusal naming the construct and its index in code points; for every pattern of the file, the
  parser accepts it exactly when `GraalJs.isValid` does; the tree of `(?<year>\d{4})-\k<year>` holds a named
  group and a backreference with their positions. **Expected red**: does not compile.
- [ ] T051 [US3] Create `modules/core/src/main/java/re/neotamia/schema/internal/regex/EcmaNode.java` (sealed
  internal tree with code point positions) and
  `modules/core/src/main/java/re/neotamia/schema/internal/regex/EcmaParser.java` (iterative where a nesting can be
  deep, early errors of ECMA-262 2025), with `package-info.java` ("not an API"). **Done when**:
  `./gradlew :modules:core:test --tests '*EcmaParser*'`.
- [ ] T052 [US3] Write the `regex` and annotation-mode cases (US3 sc. 4, 5; FR-022; data-model.md
  `ValidationOptions.checkFormats`): in `modules/core/src/test/java/re/neotamia/schema/internal/FormatsTest.java`,
  the suite file `regex.json` of both dialects and a text that is valid ECMA-262 but refused by the
  translator still valid; in `modules/core/src/test/java/re/neotamia/schema/validate/ValidationOptionsTest.java`,
  `checkFormats(false)` gives no `invalid-format` for `date`, `uri`, `regex`, and still one for a local
  format; `checksFormats()` defaults to `true`; golden files `formats-regex` (`format: "regex"`).
  **Expected red**: does not compile (`StringFormat.REGEX`, `checkFormats` absent).
- [ ] T053 [US3] Add `REGEX` to `modules/core/src/main/java/re/neotamia/schema/StringFormat.java` (Javadoc: ECMA-262
  2025, syntax only), its check in `modules/core/src/main/java/re/neotamia/schema/internal/Formats.java`
  through `EcmaParser` and its name in `Formats.byJsonName` (every later format task adds its names there too), `checkFormats`/`checksFormats` in
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationOptions.java`, honoured by `Traversal` for
  every format written as `format`. **Done when**:
  `./gradlew :modules:core:test --tests '*Format*' --tests '*ValidationOptions*'`.
- [ ] T054 [US3] Kotlin: `validationOptions { checkFormats(false) }` and `string(format = StringFormat.REGEX)` in
  `DslEquivalenceTest.kt` and `DslMetadataTest.kt` (no new DSL symbol). **Done when**: `./gradlew :modules:kotlin:check`.
  **Commit (T049 to T054)**: `feat(core): check the regex format and allow formats as annotations`.
- [ ] T055 Gate of phase 3a. **Done when**: the gate passes.

---

## Phase 3b (PR `feat/002-3b`): User Story 3 - Formats, part 2: the formats without IDN (Priority: P1)

**Goal**: `duration`, `ipv4`, `ipv6`, `uri-reference`, `iri`, `iri-reference`, `uri-template`, `json-pointer`,
`relative-json-pointer`, and `hostname` without A-label decoding, as strictly as their reference grammar
(FR-020, contract formats).

**Independent test**: `./gradlew :modules:core:test --tests '*Format*' --tests '*ReferenceVerdict*'`.

**Golden files added**: `formats-002` (every new format name, both dialects; `duration` and `uuid` in draft-07
included, US3 sc. 6). **Corpora added**: `rfc-corpora/{duration,ipv4,ipv6,uri-reference,iri,iri-reference,uri-template,json-pointer,relative-json-pointer,hostname}.json`;
suite `optional/format/` files of the same names (both dialects where the tag has them). **Draft-07 refusals
added**: none.

- [ ] T056 [P] [US3] Write the RFC corpora of the header (each example with its RFC and section, contract
  formats "Formats of spec 002", among them `P1Y2D`, `PT1H2S`, `example.`, `01.1.1.1`, the nine `IPv6address`
  forms, `/a#b`, `0+1/x`) and copy the suite files, with the README rows.
- [ ] T057 [US3] Write the first group in `FormatsTest` (US3 sc. 1 to 3; contract formats): `duration` follows the
  chained ABNF (`PT1H30M` valid, `1h30`, `P1Y2D`, `PT1H2S`, `P1Y2W` invalid); `ipv4` (`192.168.0.1` valid,
  `256.1.1.1`, `01.1.1.1`, a Bengali digit invalid); `ipv6` (nine forms, no zone identifier); `hostname`
  (63-octet label limit, 253 in total, no trailing dot, no empty label, `--` in positions 3 and 4 refused
  outside `xn--`); the suite and RFC corpora of those four formats, the `xn--` descriptions of
  `hostname.json` listed as deferred to 3c (gap G4). **Expected red**: does not compile (new `StringFormat`
  values absent).
- [ ] T058 [US3] Add `DURATION`, `IPV4`, `IPV6`, `HOSTNAME` to `StringFormat` (Javadoc with the grammar and its
  reference), and create `modules/core/src/main/java/re/neotamia/schema/internal/format/{Durations,IpAddresses,Hostnames}.java`
  (single-pass scanners, 001-R7), dispatched by `Formats`, written by `TreeWriter`. **Done when**:
  `./gradlew :modules:core:test --tests '*Format*'`.
- [ ] T059 [US3] Write the second group in `FormatsTest`: `uri-reference` and `iri-reference` (the empty text is
  valid), `iri` (`ucschar`, `iprivate` in the query only), `uri-template` (literals, operators, prefix 1 to
  9999, explode), `json-pointer` (`~0`, `~1`, `#` allowed), `relative-json-pointer` (no leading zero, index
  manipulation, `#`); their corpora. **Expected red**: does not compile.
- [ ] T060 [US3] Add `URI_REFERENCE`, `IRI`, `IRI_REFERENCE`, `URI_TEMPLATE`, `JSON_POINTER`,
  `RELATIVE_JSON_POINTER` to `StringFormat`, and create
  `modules/core/src/main/java/re/neotamia/schema/internal/format/{Iris,UriTemplates,JsonPointers}.java`. **Done
  when**: `./gradlew :modules:core:test --tests '*Format*'`.
- [ ] T061 [US3] Write the golden files `formats-002` and the data sets
  `modules/core/src/test/resources/datasets/formats-002/{valid,invalid}/*.json`; add to `ReferenceVerdictTest`
  the table of exceptions of FR-050 of [plan.md](plan.md) ("Exceptions of FR-050"), each entry with its RFC rule
  and the data file it applies to, so that every other verdict is compared (SC-002). **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*Writer*'`.
- [ ] T062 [US3] Kotlin: one `string(format = …)` case per new value in `DslEquivalenceTest.kt`. **Done when**:
  `./gradlew :modules:kotlin:check`.
  **Commit (T056 to T062)**: `feat(core): check the URI, address, duration and pointer formats`.
- [ ] T063 Gate of phase 3b. **Done when**: the gate passes.

---

## Phase 3c (PR `feat/002-3c`): User Story 3 - Formats, part 3: Unicode data, Punycode and IDNA2008 (Priority: P1)

**Goal**: the Unicode tables the JDK lacks, generated from UCD 15.0.0 (R16), Punycode, IDNA2008, the A-labels
of `hostname`, `idn-hostname` and `idn-email` (FR-020).

**Independent test**: `./gradlew :modules:core:test --tests '*UnicodeTables*' --tests '*Punycode*' --tests '*IdnTables*' --tests '*Format*'`.

**Golden files added**: `formats-idn` (both dialects). **Corpora added**:
`ucd/15.0.0/{CaseFolding,DerivedCoreProperties,HangulSyllableType,DerivedJoiningType,DerivedCombiningClass}.txt`
with the Unicode licence; `iana/idna-tables-15.0.0.csv`; `rfc-corpora/{idn-hostname,idn-email,punycode}.json`
(RFC 3492 §7.1 samples, RFC 5892 appendix A cases); suite `optional/format/{idn-hostname,idn-email}.json`
(both dialects) and the `xn--` cases of `hostname.json`. **Draft-07 refusals added**: none.

- [ ] T064 [P] [US3] Copy the UCD 15.0.0 files and the IANA table of the header, with
  `modules/core/src/test/resources/ucd/README.md` and `modules/core/src/test/resources/iana/README.md` (source URL,
  date, licence). If IANA publishes no table for 15.0.0, apply the fallback of the plan ("To verify when the
  phase starts") and say it in the README.
- [ ] T065 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/unicode/UnicodeTablesTest.java`
  (R16, R24): the tables generated from the UCD files equal the committed ones; spot checks of
  Default_Ignorable_Code_Point (RFC 5892 §2.3), case folding C, S and F (U+0130, U+00DF, Cherokee), Hangul
  syllable types L, V, T (§2.9), joining types D, L, R, T, virama; the JDK reports Unicode 15.0 (a code point
  assigned in 15.0 and not before is assigned, one of 15.1 is not). **Expected red**: does not compile.
- [ ] T066 [US3] Create the test-scope generator
  `modules/core/src/test/java/re/neotamia/schema/internal/unicode/UnicodeTablesGenerator.java` (writes the
  generated source or resource), the generated
  `modules/core/src/main/java/re/neotamia/schema/internal/unicode/UnicodeTables.java` (compact ranges; a resource
  read at class initialisation if its size slows Spotless, plan "Constitution Check") and
  `modules/core/src/main/java/re/neotamia/schema/internal/unicode/CaseFolding.java`, with `package-info.java`.
  **Done when**: `./gradlew :modules:core:test --tests '*UnicodeTables*'`.
- [ ] T067 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/format/PunycodeTest.java` (RFC 3492
  §7.1 samples both ways, an overflow, an invalid digit, a label that does not re-encode to itself).
  **Expected red**: does not compile.
- [ ] T068 [US3] Create `modules/core/src/main/java/re/neotamia/schema/internal/format/Punycode.java`. **Done
  when**: `./gradlew :modules:core:test --tests '*Punycode*'`.
- [ ] T069 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/format/IdnTablesTest.java` (R16,
  R21): the RFC 5892 derived property of every code point assigned by the JDK equals the IANA table; the
  CONTEXTJ and CONTEXTO rules of RFC 5892 appendix A on the cases of the corpus (MIDDLE DOT, KERAIA, GERESH,
  KATAKANA MIDDLE DOT, Arabic-Indic digits, ZWJ and ZWNJ); the Bidi rule of RFC 5893. **Expected red**: does
  not compile.
- [ ] T070 [US3] Create `modules/core/src/main/java/re/neotamia/schema/internal/format/Idna.java` (derived
  property, contextual rules, Bidi rule, U-label and A-label validation of RFC 5891 §5.3, §5.4). **Done when**:
  `./gradlew :modules:core:test --tests '*IdnTables*'`.
- [ ] T071 [P] [US3] Copy the suite files `idn-hostname.json`, `idn-email.json` (both dialects) and write the
  RFC corpora `idn-hostname`, `idn-email`, `punycode`.
- [ ] T072 [US3] In `FormatsTest`: `idn-hostname` and `idn-email` corpora; the `xn--` cases of `hostname.json`
  restored (gap G4: remove the deferred list), `XN--` matched without case; `java.net.IDN` never used (a test
  that a label IDNA2003 accepts and IDNA2008 refuses, such as a symbol, is refused). **Expected red**: does not
  compile (`IDN_HOSTNAME`, `IDN_EMAIL` absent).
- [ ] T073 [US3] Add `IDN_HOSTNAME` and `IDN_EMAIL` to `StringFormat`, with the Javadoc of the documented gap of
  R16 (Unicode versions, no UTS #46 mapping), and the A-label decoding of `Hostnames` through `Punycode` and
  `Idna`. **Done when**: `./gradlew :modules:core:test --tests '*Format*'`.
- [ ] T074 [US3] Golden files `formats-idn`, data sets `datasets/formats-idn/`, their verdicts in
  `ReferenceVerdictTest` (the IDN entries of the FR-050 exception table if networknt differs, with their RFC
  rule) and one Kotlin case in `DslEquivalenceTest.kt`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' :modules:kotlin:check`.
  **Commit (T064 to T074)**: `feat(core): check internationalised host names and e-mail addresses`.
- [ ] T075 Gate of phase 3c. **Done when**: the gate passes.

**Checkpoint**: every format of FR-020 checked (SC-004).

---

## Phase 4 (PR `feat/002-4`): User Story 4 - Keys, items and values (Priority: P2)

**Goal**: patterns of keys, key names, `contains`, tuples with a rest, unions and shapes without type, the
`true`/`false` schemas, enumerations of any value, the annotations (FR-004 to FR-006, FR-008).

**Independent test**: [quickstart.md](quickstart.md) row "US4".

**Golden files added**: `pattern-properties`, `property-names`, `contains-basic`, `tuple-rest`, `union`,
`untyped`, `verdict`, `enum-containers`, `annotations` (both dialects), `contains-bounds` (2020-12 only).
**Corpora added**: suite `patternProperties.json`, `propertyNames.json`, `contains.json`, `items.json`,
`boolean_schema.json` (both), `minContains.json`, `maxContains.json`, `prefixItems.json`,
`content.json` (2020-12), `additionalItems.json` (draft7). **Draft-07 refusals added**: `minContains` other
than 1, any `maxContains`, a `minContains` or `maxContains` without `contains`.

- [ ] T076 [P] [US4] Write the golden files and data sets of this phase
  (`modules/core/src/test/resources/golden/…`, `modules/core/src/test/resources/datasets/{pattern-properties,property-names,contains,tuple-rest,union,untyped,verdict,enum-containers}/…`),
  with patterns inside the whitelist of spec 001 (gap G3).
- [ ] T077 [P] [US4] Copy the US4 suite excerpts of the header, with the README rows.
- [ ] T078 [US4] Write `modules/core/src/test/java/re/neotamia/schema/KeyShapesTest.java` (US4 sc. 1, 2; FR-004;
  data-model.md `ObjectSchema.patternProperties`, `ObjectSchema.propertyNames`, `MapSchema.propertyNames`;
  report-format `invalid-key-name`): `{"perm.fly": "yes"}` gives `wrong-type` at `$['perm.fly']`; a key matched
  by a property and a pattern gets both shapes; a closed object refuses a key matched by neither; key `World-1`
  gives `invalid-key-name` at `$`, found `"World-1"`, expected the `expected` of the key's first error; a key
  shape requiring a number refuses every key; a pattern given twice is refused. **Expected red**: does not
  compile.
- [ ] T079 [US4] Implement `patternProperty`, `propertyNames` on `ObjectSchema` and `MapSchema`,
  `Category.INVALID_KEY_NAME`, their check (key names in a silent frame, FR-052) and their writing. **Done
  when**: `./gradlew :modules:core:test --tests '*KeyShapes*'`.
- [ ] T080 [US4] Write `modules/core/src/test/java/re/neotamia/schema/ContainsTest.java` (US4 sc. 3; FR-005;
  data-model.md `ArraySchema.contains`, `ArraySchema.minContains`, `ArraySchema.maxContains`; report-format
  `contains`): no admin gives `contains`, expected `matching items >= 1`, found `0 matching items`; `maxContains`
  0; `minContains` 0 never fails on its minimum; `minContains`/`maxContains` without `contains` kept, written in
  2020-12, no effect; `minContains > maxContains` refused; counted items' anomalies reported, the others never;
  draft-07: `contains` alone written, `minContains(1)` written as plain `contains`, and in
  `DialectRefusalTest` the three refusals of the header. **Expected red**: does not compile.
- [ ] T081 [US4] Implement the `contains` keywords on `ArraySchema`, `Category.CONTAINS`, their check, their
  writing and the three refusals in `DialectCheck`. **Done when**:
  `./gradlew :modules:core:test --tests '*Contains*' --tests '*DialectRefusal*'`.
- [ ] T082 [US4] Write `modules/core/src/test/java/re/neotamia/schema/TupleRestTest.java` (US4 sc. 7; FR-005;
  data-model.md `TupleSchema.rest`, `TupleSchema.minItems`, `TupleSchema.maxItems`, `TupleSchema.unique`,
  `TupleSchema.contains`, `TupleSchema.minContains`, `TupleSchema.maxContains`):
  `["a", 1, true, "x"]` against text, integer then booleans gives `wrong-type` at `$[3]`; closed, open and typed
  rests; no prefix item with an open or typed rest; `minItems` below the prefix; a closed tuple with
  `maxItems` or `minItems` above its prefix refused; `contains` on a tuple; a spec 001 tuple written and
  reported as before. **Expected red**: does not compile.
- [ ] T083 [US4] Implement `TupleSchema.Rest` and the new tuple fields, their check and their writing in both
  dialects. **Done when**: `./gradlew :modules:core:test --tests '*TupleRest*' --tests '*Writer*'`.
- [ ] T084 [US4] Write `modules/core/src/test/java/re/neotamia/schema/UnionSchemaTest.java` (US4 sc. 4, 5; FR-006;
  data-model.md `UnionSchema.members`, `UnionSchema.typed`; R3): a text of at most 16 characters or an integer
  of at least 0, with `-1` and a 20-character text, gives each its own type's anomaly; another type gives
  `wrong-type` expected `text or integer`; `untyped(number().minimum(5))` lets `"abc"` pass and gives
  `out-of-range` for `3`; the rules of R3 (one member per type, member without metadata, untyped without
  `IntegerSchema`, `nullable` written last); a default must conform to one type; merged writing in the keyword
  order. **Expected red**: does not compile.
- [ ] T085 [US4] Create `modules/core/src/main/java/re/neotamia/schema/UnionSchema.java` (and its builder), add it
  to the permits, `Schemas.union`, `Schemas.untyped`, its writing and its check; its members as in-place edges.
  **Done when**: `./gradlew :modules:core:test --tests '*UnionSchema*'`.
  **Commit (T078 to T085)**: `feat(core)!: shape keys, contained items, tuple rests and unions of types` with
  the footer `BREAKING CHANGE: Schema permits UnionSchema.`
- [ ] T086 [US4] Write `modules/core/src/test/java/re/neotamia/schema/VerdictSchemaTest.java` (FR-006, FR-053;
  data-model.md `VerdictSchema.accepts`; report-format "Forbidden value"): `accept()` and `reject()` at every
  place a shape is, written `true`/`false`; `reject()` gives `forbidden-value`, `null` included, except
  `unknown-key` for additional properties and dictionary values, and `invalid-size` for a tuple rest;
  `accept()` still reports a value outside the model; nothing can be set on them. **Expected red**: does not
  compile.
- [ ] T087 [US4] Create `modules/core/src/main/java/re/neotamia/schema/VerdictSchema.java`, add it to the permits,
  `Schemas.accept`, `Schemas.reject`, `Category.FORBIDDEN_VALUE`, its writing and its check. **Done when**:
  `./gradlew :modules:core:test --tests '*VerdictSchema*'`.
  **Commit (T086, T087)**: `feat(core)!: add the true and false schemas` with the footer
  `BREAKING CHANGE: Schema permits VerdictSchema.`
- [ ] T088 [US4] Write `modules/core/src/test/java/re/neotamia/schema/AnnotationsTest.java` (FR-008;
  data-model.md `Metadata.readOnly`, `Metadata.writeOnly`, `Metadata.comment`, `Metadata.contentEncoding`,
  `Metadata.contentMediaType`, `Metadata.contentSchema`) and the enumeration cases in
  `modules/core/src/test/java/re/neotamia/schema/SchemaConstructionRulesTest.java` (data-model.md
  `EnumSchema` row): the annotations are written in both dialects (`contentSchema` too) and never checked;
  the references of `contentSchema` must resolve and it takes part in the extraction; an enumeration of
  objects compares by JSON equality; a spec 001 scalar enumeration still gives `wrong-type` for a container.
  Rewrite the two cases of `SchemaConstructionRulesTest` that expect the refusal of a container value
  (`enumOf(Map.of("a", 1))`, `enumOf((Object) List.of(1))`) into acceptance cases, and re-read the case of
  `modules/core/src/test/java/re/neotamia/schema/SchemaDocumentDefaultsTest.java` that builds an enumeration of
  a map holding one text twice: it stays refused, since such a map is no JSON value, and only its message may
  change (a refusal, never a written output or a report: SC-007 is untouched). **Expected red**: does not
  compile.
- [ ] T089 [US4] Add the annotations to `Metadata` and `SchemaBuilder`, their writing, and lift the scalar-only
  rule of `EnumSchema`. **Done when**: `./gradlew :modules:core:test --tests '*Annotations*' --tests '*SchemaConstructionRules*'`.
- [ ] T090 [US4] Verdicts, conformance and suite cases of this phase (SC-001, SC-002). **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*'`.
- [ ] T091 [US4] Kotlin: cases of T076 in `DslEquivalenceTest.kt`, then `ArrayScope`, `TupleScope`, `MapScope`
  (new file `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Scopes.kt`), `patternProperty`,
  `propertyNames` on `ObjectScope`, the annotations on `MetaScope`, `union`, `untyped`, `accept`, `reject` on
  `ShapeFactory` (contract kotlin-dsl). **Expected red**: does not compile. **Done when**:
  `./gradlew :modules:kotlin:check` (the ABI check shows additions only).
  **Commit (T088 to T091)**: `feat(core): carry annotations and enumerations of any value`.
- [ ] T092 Gate of phase 4. **Done when**: the gate passes.

---

## Phase 5 (PR `feat/002-5`): User Story 5 - The full syntax of patterns (Priority: P2)

**Goal**: every ECMA-262 pattern the platform can express translated with the ECMA-262 meaning, the rest refused
by name and position, the whitelist of spec 001 replaced without changing any pattern it accepted (FR-030,
FR-031).

**Independent test**: [quickstart.md](quickstart.md) row "US5".

**Golden files added**: `patterns-ecma` (both dialects; the patterns written as declared). **Corpora added**:
`ucd/15.0.0/{PropList,DerivedBinaryProperties,DerivedNormalizationProps,emoji-data,Scripts,ScriptExtensions,DerivedGeneralCategory}.txt`;
`patterns/corpus.json` (patterns × texts, the differences of 001-R8 included); suite `pattern.json` (both
dialects); `patternProperties.json` (phase 4) and `optional/ecmascript-regex.json` (spec 001) are already present. **Draft-07
refusals added**: none.

- [ ] T093 [P] [US5] Copy the UCD files and the suite `pattern.json` of the header; write `modules/core/src/test/resources/patterns/corpus.json`
  (every translated row of contract patterns with texts on both sides of each difference: `\s` and U+00A0,
  U+FEFF; `.` and U+0085; `[^]`; `\b` before a combining mark; `$` before a trailing `\n`; backreferences to
  groups that did not participate; `(?i:…)` with U+0130, U+0131, U+017F, U+212A).
- [ ] T094 [P] [US5] Copy `modules/core/src/main/java/re/neotamia/schema/internal/Patterns.java`, as it is before
  this phase, to `modules/core/src/test/java/re/neotamia/schema/testing/LegacyPatterns.java` (renamed, R19).
- [ ] T095 [US5] Extend `UnicodeTablesTest` (R18, R21): the Script_Extensions and binary property tables equal
  what the generator builds from the UCD files; the JDK's General_Category and Script agree with
  `DerivedGeneralCategory.txt` and `Scripts.txt` on every code point; `Hex_Digit` excludes U+0660.
  **Expected red**: the tables are absent.
- [ ] T096 [US5] Extend `UnicodeTablesGenerator` and `UnicodeTables` with those tables. **Done when**:
  `./gradlew :modules:core:test --tests '*UnicodeTables*'`.
- [ ] T097 [US5] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/EcmaPatternsTest.java` (US5
  sc. 1 to 4; contract patterns "Inventory"): each "kept" and "translated" row with its example
  (`(?<year>\d{4})-\k<year>`, `\p{Script=Greek}+` on Greek and Latin, `\s`, `.`, `[^]`, `[]`, `\cX`, `\v`,
  `(?i:…)` closure before negation, `\W` losing U+017F and U+212A, a backreference inside its own lookaround,
  one written outside a negative lookaround as the empty text); each "refused" row refused with its construct and
  index (`(?<=a+)`, `/^(?:(?=(a))b|a)\1$/`, a backreference under `i`, into a repeated group, inside a
  lookbehind, `{2147483648}`). **Expected red**: the new constructs are refused by the whitelist.
- [ ] T098 [US5] Rewrite the cases of `modules/core/src/test/java/re/neotamia/schema/internal/PatternsTest.java`
  that expected the refusal of a construct now translated (`\1`, `\k<…>`, `\p{L}`, `[]`, `[^]`, `\cX`,
  `(?i:…)`, `\0`) into acceptance cases (R19; refusals, never written outputs or reports, so SC-007 is
  untouched). **Expected red**: the rewritten cases fail against the whitelist.
- [ ] T099 [US5] Create `modules/core/src/main/java/re/neotamia/schema/internal/regex/JavaTranslator.java` and make
  `Patterns.compile(pattern, location)` parse with `EcmaParser` and translate (R19: same entry point).
  **Done when**: `./gradlew :modules:core:test --tests '*EcmaPatterns*' --tests '*PatternsTest*'` and the whole suite.
- [ ] T100 [US5] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/LegacyPatternsDifferentialTest.java`
  (SC-005, US5 sc. 5): every pattern of the spec 001 tests and a generated corpus of whitelisted patterns
  compile with both translators and give the same `find()` on the texts of `corpus.json`. **Done when**:
  `./gradlew :modules:core:test --tests '*LegacyPatternsDifferential*'`.
- [ ] T101 [US5] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/EcmaDifferentialTest.java`
  (SC-005, R21): every accepted pattern of `corpus.json`, of `optional/ecmascript-regex.json` and of
  `pattern.json` matches like `GraalJs.find` on every text whose code points have the same properties in UCD
  15.0.0 and in GraalJS; every refused one names a construct of the refused table. **Done when**:
  `./gradlew :modules:core:test --tests '*EcmaDifferential*'`.
- [ ] T102 [US5] Golden files `patterns-ecma`, data sets `datasets/patterns-ecma/` (with `\s`, `.` and the
  property escapes, now comparable with networknt in both dialects thanks to T048), their verdicts, and one
  Kotlin case. **Done when**: `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' :modules:kotlin:check`.
  **Commit (T093 to T102)**: `feat(core): translate the full ECMA-262 pattern syntax`.
- [ ] T103 Gate of phase 5. **Done when**: the gate passes.

---

## Phase 6a (PR `feat/002-6a`): User Story 6 - Identity: embedded documents and anchors (Priority: P3)

**Goal**: resources as embedded documents, anchors, references by definition, anchor or document `$id` (FR-007,
FR-009, R4).

**Independent test**: `./gradlew :modules:core:test --tests '*EmbeddedDocument*' --tests '*Anchors*'`.

**Golden files added**: `embedded-document`, `anchors`, `references-by-id` (both dialects). **Corpora added**:
suite `anchor.json`, `defs.json` (2020-12), `ref.json` already present, `id.json` (both, where the tag has
them). **Draft-07 refusals added**: a shape that carries both a document `$id` and an anchor.

- [ ] T104 [P] [US6] Golden files, data sets `datasets/{embedded-document,anchors}/` and suite excerpts of the
  header.
- [ ] T105 [US6] Write `modules/core/src/test/java/re/neotamia/schema/EmbeddedDocumentTest.java` (data-model.md
  `SchemaDocument.embedded` and rules 1, 4; contract json-schema-output "Embedded documents and references"):
  `embed` requires an `$id`; written as one definition object (`$id` first, own definitions last, no `$schema`);
  a reference resolves in the document it is written in; a reference to an embedded document is written as its
  `$id`; a reference leaving an embedded document needs an absolute root `$id` (refused with its location
  otherwise) and is written absolute; two documents with the same resolved `$id` refused; extraction plans each
  document on its own; `resolve(RefSchema)` per document. **Expected red**: does not compile.
- [ ] T106 [US6] Implement `SchemaDocument.Builder.embed`, `SchemaDocument.embedded()`, the resources in
  `ModelGraph`, `DefinitionPlanner` per document, and the written forms in `TreeWriter`. **Done when**:
  `./gradlew :modules:core:test --tests '*EmbeddedDocument*' --tests '*Definitions*'`.
- [ ] T107 [US6] Write `modules/core/src/test/java/re/neotamia/schema/AnchorsTest.java` (US6 sc. 2; R4; data-model.md
  `Schema.anchor`, `RefSchema.target`, `Reference` table rows `DEFINITION`, `ANCHOR`, `DOCUMENT`): an anchor only on a root or a
  definition shape, its syntax, a static name once per document; `refAnchor` resolves to the anchored shape;
  `Reference.definition(id, name)` and `Reference.document(id)`; draft-07 writes `$id: "#name"` and wraps a
  reference that carries an anchor in `allOf`; `DialectRefusalTest` gains the `$id`-and-anchor refusal; written
  forms of the reference table. **Expected red**: does not compile.
- [ ] T108 [US6] Create `modules/core/src/main/java/re/neotamia/schema/Reference.java`, add `RefSchema.target()`,
  `Schemas.ref(Reference)`, `Schemas.refAnchor`, `anchor(...)` on `SchemaBuilder` and `Schema.anchor()`, their
  resolution, their writing and the refusal in `DialectCheck`. **Done when**:
  `./gradlew :modules:core:test --tests '*Anchors*' --tests '*DialectRefusal*'`.
- [ ] T109 [US6] Verdicts, conformance, suite cases; Kotlin: `embed` on `DocumentScope`, `anchor` on `MetaScope`,
  `refAnchor`, `ref(document, name)`, `refDocument` (test first in `DslEquivalenceTest.kt`). **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*' :modules:kotlin:check`.
  **Commit (T104 to T109)**: `feat(core): embed documents and resolve anchors`.
- [ ] T110 Gate of phase 6a. **Done when**: the gate passes.

---

## Phase 6b (PR `feat/002-6b`): User Story 6 - Unevaluated properties and items (Priority: P3)

**Goal**: annotation collection and `unevaluatedProperties`/`unevaluatedItems` (FR-007, R10).

**Independent test**: `./gradlew :modules:core:test --tests '*Unevaluated*'`.

**Golden files added**: `unevaluated` (2020-12 only). **Corpora added**: suite `unevaluatedProperties.json`,
`unevaluatedItems.json` (2020-12). **Draft-07 refusals added**: `unevaluatedProperties`, `unevaluatedItems`.

- [ ] T111 [P] [US6] Golden file, data sets `datasets/unevaluated/` and suite excerpts of the header.
- [ ] T112 [US6] Write `modules/core/src/test/java/re/neotamia/schema/validate/UnevaluatedTest.java` (US6 sc. 1;
  R10, R12; data-model.md `ObjectSchema.unevaluatedProperties`, `ArraySchema.unevaluatedItems`,
  `TupleSchema.unevaluatedItems`): `allOf` of two shapes closed by `unevaluatedProperties: false` gives
  `unknown-key` for a key no succeeding part evaluates, and none for keys of properties, patterns of keys,
  additional properties, a passing alternative or a passing `if`; `expected` lists the declared names;
  `unevaluatedItems: false` gives `forbidden-value` per item; prefix, rest and `contains` evaluate items; a
  mistyped key inside a failing `allOf` member is not also reported unknown (the simplification of R10); a
  container cached clean without annotations is not reused where annotations are needed; draft-07 refusals in
  `DialectRefusalTest`. **Expected red**: does not compile.
- [ ] T113 [US6] Implement annotation collection in `Frame` (on demand, flag carried by the check), the cache key
  with the annotation flag in `Traversal`, the two keywords on `ObjectSchema`, `ArraySchema` and `TupleSchema`,
  their writing and refusals. **Done when**: `./gradlew :modules:core:test --tests '*Unevaluated*' --tests '*DialectRefusal*'`
  and `./gradlew :modules:core:performanceTest`.
- [ ] T114 [US6] Verdicts, conformance, suite cases; Kotlin `unevaluatedProperties`, `unevaluatedItems` (test
  first). **Done when**: `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*' :modules:kotlin:check`.
  **Commit (T111 to T114)**: `feat(core): close objects and lists over what no part evaluated`.
- [ ] T115 Gate of phase 6b. **Done when**: the gate passes.

---

## Phase 6c (PR `feat/002-6c`): User Story 6 - Dynamic references (Priority: P3)

**Goal**: dynamic anchors and references, to the current or another document, along the dynamic scope (FR-007,
FR-009, R11).

**Independent test**: `./gradlew :modules:core:test --tests '*DynamicScope*' --tests '*DialectRefusal*'`.

**Golden files added**: `dynamic-references` (2020-12 only). **Corpora added**: suite `dynamicRef.json`
(2020-12). **Draft-07 refusals added**: a dynamic anchor, a dynamic reference.

- [ ] T116 [P] [US6] Golden file, data sets `datasets/dynamic-references/` and the suite excerpt of the header.
- [ ] T117 [US6] Write `modules/core/src/test/java/re/neotamia/schema/validate/DynamicScopeTest.java` (R11;
  data-model.md `Schema.dynamicAnchor`, `Reference` row `DYNAMIC`; FR-009): the extensible tree resolves through
  the scope; a dynamic reference to another document (`"extended#meta"`, `"inner_scope#thingy"` cases of the
  suite); a target without a dynamic anchor acts as a static reference and is not refused; a dynamic reference
  resolving to nothing is refused; the in-place cycle check counts dynamic edges; a shape below a dynamic
  reference is not cached; draft-07 refusals in `DialectRefusalTest`. **Expected red**: does not compile.
- [ ] T118 [US6] Implement `Reference.dynamic` (both forms), `Schemas.dynamicRef` (both forms),
  `dynamicAnchor(...)`, the scope in `Traversal`, the resolutions in `Prepared`, the writing and the refusals.
  **Done when**: `./gradlew :modules:core:test --tests '*DynamicScope*' --tests '*DialectRefusal*'`.
- [ ] T119 [US6] Complete `DialectRefusalTest` for SC-006 (US6 sc. 3): one model holding every construct
  draft-07 cannot express gives one `DialectException` listing all of them, in writing order, and nothing is
  written; the same model writes in 2020-12. **Done when**: `./gradlew :modules:core:test --tests '*DialectRefusal*'`.
- [ ] T120 [US6] Verdicts, conformance, suite cases; Kotlin `dynamicRef(anchor, document)`, `dynamicAnchor`
  (test first). **Done when**: `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*' :modules:kotlin:check`.
  **Commit (T116 to T120)**: `feat(core): resolve dynamic references along the dynamic scope`.
- [ ] T121 Gate of phase 6c. **Done when**: the gate passes.

**Checkpoint**: every construct of the two dialects expressible, written and validated.

---

## Phase 7 (PR `feat/002-7`): Polish & cross-cutting concerns

- [ ] T122 [P] Update `README.md`: the new constructs with one Java and one Kotlin example (the plugin actions of
  contract json-schema-output "Example"), the format list and the IDN note of R16, the annotation mode, the
  `!` of the sealed hierarchy; extend `modules/core/src/test/java/re/neotamia/schema/ReadmeExampleTest.java` and
  `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/ReadmeExampleTest.kt` so the new blocks are the code
  they run, with golden files `readme-actions.{draft-07,2020-12}.json`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReadmeExampleTest*' :modules:kotlin:test --tests '*ReadmeExampleTest*'`.
- [ ] T123 [P] Update `AGENTS.md`: GraalJS as a test dependency of the core, the `regex`, `format` and `unicode`
  sub-packages of `internal`, the UCD generator and how to regenerate the tables, the Kotlin ABI check.
  **Done when**: `grep -q 'GraalJS' AGENTS.md && grep -q 'UnicodeTablesGenerator' AGENTS.md`.
- [ ] T124 Check the breaking commits (gap G1): `git log --format='%s%n%b' spec/002-json-schema-coverage..HEAD`
  shows `feat(core)!:` with a `BREAKING CHANGE:` footer for `ConstSchema`, `UnionSchema`, `VerdictSchema`, the
  release notes release-please builds from them. **Done when**: the three footers are found.
- [ ] T125 Run [quickstart.md](quickstart.md) end to end and tick the FR and SC coverage table below against the
  test names that exist. **Done when**: every command exits with code 0 and every row of the table names an
  existing test.
- [ ] T126 Final gate, and the open points of [plan.md](plan.md) for the parent thread (NTConfig roadmap note,
  outside this repository). **Done when**: the gate passes.
  **Commit (T122 to T126)**: `docs: describe the full JSON Schema coverage`.

---

## Requirement coverage

| Requirement | Tasks |
|---|---|
| FR-001 | T012, T013 |
| FR-002 | T014 to T017 |
| FR-003 | T025, T026, T031, T033, T038, T039 |
| FR-004 | T078, T079 |
| FR-005 | T080 to T083 |
| FR-006 | T027, T028, T084 to T087 |
| FR-007 | T105 to T108, T112, T113, T117, T118 |
| FR-008 | T088, T089 |
| FR-009 | T012 (forbidden required key), T016 (property counts), T038 (cycles), T080 (contains bounds), T097 (patterns), T105, T107 (references, anchors), T117 (dynamic references) |
| FR-020 | T052, T053, T057 to T060, T069 to T073 |
| FR-021 | T061 |
| FR-022 | T052, T053 |
| FR-030 | T097, T099, T101 |
| FR-031 | T097 to T100 |
| FR-040 | T014 (dependencies), T082 (tuple and rest), T105 (definitions), T107 (anchors), T036 (reference with neighbours) |
| FR-041 | T007, T008, T080, T107, T112, T117, T119 |
| FR-042 | T018, T019, T036, T037, every MetaSchema task |
| FR-050 | T020, T041, T048, T061, T074, T090, T102, T109, T114, T120 |
| FR-051 | T031, T033 |
| FR-052 | T005, T031, T079 |
| FR-053 | T031, T078, T080, T086 |
| FR-054 | T029, T030 |
| FR-055 | T013, T030, T079, T081, T087 |
| FR-056 | T005, T031, T038, T040 |
| FR-057 | T034, T035 |
| FR-060 | T021, T042, T054, T062, T074, T091, T102, T109, T114, T120 |
| FR-061 | T044, every gate |
| SC-001 | T020, T041, T061, T074, T090, T102, T109, T114, T120 |
| SC-002 | T020, T041, T048, T061, T074, T090, T102, T109, T114, T120 |
| SC-003 | T032 |
| SC-004 | T056 to T060, T064 to T073 |
| SC-005 | T100, T101 |
| SC-006 | T119 |
| SC-007 | T001, T004, T018, every gate |
| SC-008 | T040 |
| SC-009 | T021, T042, T054, T062, T091, T102, T109, T114, T120 |
| SC-010 | T044, every gate |
| SC-011 | T034 |

---

## Dependencies & Execution Order

### Phases

| Phase (PR) | Tasks | Depends on | Branch created from |
|---|---|---|---|
| 1 | T001 to T022 | spec branch | `spec/002-json-schema-coverage` |
| 2 | T023 to T043 | 1 | `feat/002-1` |
| 3a | T044 to T055 | 1 | `feat/002-1` (or `feat/002-2` to keep one stack) |
| 3b | T056 to T063 | 3a | `feat/002-3a` |
| 3c | T064 to T075 | 3b | `feat/002-3b` |
| 4 | T076 to T092 | 2 | `feat/002-2` |
| 5 | T093 to T103 | 3a, 3c | `feat/002-3c` |
| 6a | T104 to T110 | 2 | `feat/002-2` |
| 6b | T111 to T115 | 2, 4 | `feat/002-4` |
| 6c | T116 to T121 | 6a | `feat/002-6a` |
| 7 | T122 to T126 | all | the last merged phase |

A phase that depends on two phases is created from one of them and rebased once the other is merged. With a
single stack, the order of the table is the order of merging.

### Within each phase

Resources and golden files (`[P]`) first, then strict test → implementation pairs in number order (one test
source set per module), then verdicts and suite cases, then Kotlin, then the gate. A commit never lands on a
red state.

### Parallel opportunities

- Within a phase: the `[P]` resource tasks (T009, T011, T023, T024, T049, T056, T064, T071, T076, T077, T093,
  T094, T104, T111, T116, T122, T123) run while the code tasks before them proceed, and must be finished before
  the first test that reads them.
- Across phases: 3a to 3c and 5 touch `Patterns`, `Formats`, the Unicode tables and the test harness only, so
  their branches progress in parallel with 2, 4 and 6a to 6c; they meet at the shared files `StringFormat.java`,
  `Formats.java` and `NetworkntReferenceValidator.java`, which only phases 3a to 3c and 5 edit.

## Parallel Example: Phases 2 and 3a to 3c

```text
Agent A (logic, then keys and items) : T023 → T025 → … → T043 → T076 → … → T092
Agent B (formats)                    : T044 → T045 → … → T055 → T056 → … → T063 → T064 → … → T075
Agent C (resources)                  : T023, T024 ; T049 ; T056 ; T064, T071 (each before the test that reads it)
```

## Parallel Example: Phases 5 and 6a to 6c

```text
Agent A (identity) : T104 → … → T110 → T111 → … → T115 → T116 → … → T121
Agent B (patterns) : T093, T094 → T095 → … → T103
```

## Implementation Strategy

### MVP first (phase 1, User Story 1 only)

1. Phase 1: frames, refusal framework, required keys and dependencies. Stop on the gate: the most common
   assertion of real schemas, with spec 001 unchanged.

### Incremental delivery

1. Phases 1 and 2 give the two P1 stories of the model (required keys, logic): the first delivery useful to the
   Minecraft plugins (forms chosen by a `type` key).
2. Phases 3a to 3c complete the third P1 story (formats), in parallel with 2 if two agents work.
3. Phases 4 and 5 (P2), then 6a to 6c (P3), then 7.
4. Each phase ends on a green, committed state, mergeable as its own PR.

## Notes

- Review: at each gate, re-read the diff of the phase against the cited contracts, and check that every
  "Expected red" was observed.
- `CompositionPerformanceTest` (T040) measures the behaviour delivered by T033 and T035 rather than adding one,
  so it follows them; it fails the phase if the threshold is missed.
- `CompositionPerformanceTest` and the spec 001 performance tests measure a time outside JaCoCo: on a slow CI a
  threshold may be exceeded without a regression. Do not relax a threshold without a decision; report it.
- A divergence with networknt that is not in the FR-050 exception table of the plan is a bug, never a new
  exception, unless the reference grammar of the format says NTSchema is right: then the table of the plan and
  of `ReferenceVerdictTest` gain the entry with its RFC rule, in the same commit.
