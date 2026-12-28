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

- **Branches**: the delivery is one linear stack (`gh stack`), in phase order 1, 2, 3a, 3b, 3c, 4, 5, 6a, 6b,
  6c, 7. Phase *X* is branch `feat/002-<X>` (`feat/002-1`, `feat/002-3a`…), created from the branch of the
  previous phase (phase 1 from `spec/002-json-schema-coverage`), so each phase holds everything before it.
  Never push from a task; the PR of a phase is a separate decision.
- **Gate of a phase** (last task of each phase): `./gradlew spotlessApply` then `./gradlew build` exits with
  code 0. `build` runs Spotless, `rewriteDryRun` (OpenRewrite `UpgradeToJava21`), the tests, JaCoCo,
  `verifyNoRuntimeDependencies` and `performanceTest` (wired to `check` by `modules/core/build.gradle.kts`).
  On top: `git diff --exit-code <base> -- modules/core/src/test/resources/golden/`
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
- **Breaking commits**: the commits that add a permit to `Schema` (`ConstSchema` T027, `UnionSchema` T084,
  `VerdictSchema` T086) are `feat(core)!:` with a `BREAKING CHANGE:` footer naming the new shape, which is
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
  commits carry a `BREAKING CHANGE:` footer (conventions above), T123 checks them, and the plan and R1 now say
  "release notes".
- **G2, Kotlin ABI.** The Kotlin module is unreleased (`modules/kotlin/build.gradle.kts`: "no binary
  compatibility to preserve"), and before 1.0 the APIs may break freely, a rule of the user. Decision: no ABI
  check; the DSL keeps its source forms where it costs nothing, and the plan no longer promises an unchanged
  ABI.
- **G3, patterns of keys before phase 5.** `patternProperties` (phase 4) compiles its patterns with
  `internal/Patterns`, which keeps the whitelist of spec 001 until phase 5. Decision: phase 4 tests use
  patterns inside that whitelist; the translator of phase 5 (T098), stacked on phase 4, widens `pattern` and `patternProperties` at once
  through that entry point.
- **G5, the Unicode version of the `regex` syntax (user decision, 2026-12-28).** R16 and R21 pinned every
  table to UCD 15.0.0, the version of the JDK 21 toolchain, while the oracle of the syntax, GraalJS 25.0.1,
  implements Unicode 16.0: a verdict on a property name or on a group name would then have depended on the
  runtime. Decision of the user: the **syntax** level follows Unicode 16.0, the version of the reference
  engine. `EcmaProperties` and the new `EcmaIdentifier` are generated from the 16.0.0
  `PropertyAliases.txt`, `PropertyValueAliases.txt` and `DerivedCoreProperties.txt`, committed under the test
  resources with the licence header they are published with, so the verdict of `regex` no longer depends on
  the JDK; the seven scripts of 16.0 are accepted and the four of 17.0 stay refused. The **membership** tables
  of the translator (R18, phase 5) stay at UCD 15.0.0, and a property the translator has no table for is
  refused by the translator, which the patterns contract allows. Recorded in R24.
- **G4, the `xn--` hostname cases.** Suite 1.041 tests A-labels in `hostname.json`; phase 3b does not decode
  them (plan, phase 3b). Decision: T056 lists those case descriptions as "deferred to 3c" in
  `FormatsTest`, and T071 removes the list.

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

- [x] T001 Create branch `feat/002-1` from `spec/002-json-schema-coverage` and record the baseline:
  `./gradlew build` exits with code 0 on the untouched tree, and
  `ls modules/core/src/test/resources/golden/ | wc -l` shows `26` (the golden files of spec 001, the guard of
  SC-007). **Done when**: both are observed.
- [x] T002 Write `modules/core/src/test/java/re/neotamia/schema/internal/ModelGraphTest.java`: the walk of
  every shape of a document gives the same shapes, in the same order and with the same locations as the
  current walk of `SchemaDocument` (`definitions.<name>.…`, `properties.x`, `items`, `items[0]`, `values`,
  `additionalProperties`), each instance once by identity, on `SampleModels` and on a tuple of a shape and
  itself nested forty times; it also exposes the children of a shape and the in-place edges (references only,
  for now). **Expected red**: does not compile (`ModelGraph` absent).
- [x] T003 Create `modules/core/src/main/java/re/neotamia/schema/internal/ModelGraph.java` (iterative walk,
  locations, children, in-place edges) and use it in `SchemaDocument.Builder` (rules 1 to 3 of spec 001) and in
  `Traversal.compilePatterns`; `DefinitionPlanner` keeps its own walk of written paths but takes the children
  from `ModelGraph`. **Done when**: `./gradlew :modules:core:test` (the whole spec 001 suite unchanged, and
  `ModelGraphTest`).
- [x] T004 Write `modules/core/src/test/java/re/neotamia/schema/internal/FrameTest.java` (R9), through the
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
- [x] T005 Create `modules/core/src/main/java/re/neotamia/schema/internal/Frame.java` and the `Join` task in
  `modules/core/src/main/java/re/neotamia/schema/internal/Traversal.java` (lazy anomaly list, verdict flag kept
  as anomalies arrive, emission positions only under a `Join`); no shape uses it yet. **Done when**:
  `./gradlew :modules:core:test` (FrameTest and the spec 001 suite).
  **Commit (T002 to T005)**: `refactor(core): walk the model once and evaluate parts in frames`.
- [x] T006 Write `modules/core/src/test/java/re/neotamia/schema/write/DialectRefusalTest.java` (R7; data-model.md
  `DialectException.dialect`, `DialectException.refusals`, `DialectException.Refusal`): every model of `SampleModels` and every golden case
  of spec 001 writes in both dialects without exception; a refusal registered through a package-private hook of
  `DialectCheck` makes `toJson`, `writeJson` and `toTree` throw `DialectException` with `dialect()`, every
  refusal (location, construct) in writing order and a message listing them, and `writeJson` appends nothing to
  its `Appendable`. **Expected red**: does not compile.
- [x] T007 Create `modules/core/src/main/java/re/neotamia/schema/write/DialectException.java` (public, final
  `Refusal`, Javadoc, `serialVersionUID`) and `modules/core/src/main/java/re/neotamia/schema/internal/DialectCheck.java`
  (walk of the document, empty list of refused constructs), called by
  `modules/core/src/main/java/re/neotamia/schema/write/SchemaWriter.java` before anything is written.
  **Done when**: `./gradlew :modules:core:test --tests '*DialectRefusal*' --tests '*Writer*'`.
  **Commit**: `feat(write): refuse a dialect before writing anything`.
- [x] T008 [P] Copy the US1 suite excerpts listed in the header of this phase (paths of the tag under
  `tests/<dialect>/`), with the README rows.
- [x] T009 Create the curated suite harness: `modules/core/src/test/java/re/neotamia/schema/testing/SuiteCatalog.java`
  (reads a copied suite file, finds a case by its description, returns its schema and its tests),
  `modules/core/src/test/java/re/neotamia/schema/testing/SuiteCase.java` (file, case description, dialect,
  model built in Java) and `modules/core/src/test/java/re/neotamia/schema/SuiteCaseTest.java`, which checks
  each registered case four ways (R21): the suite's expected verdict, networknt on the suite's schema,
  networknt on the schema NTSchema writes, and `Validator.isSuccess()`. Test of the harness:
  `modules/core/src/test/java/re/neotamia/schema/testing/SuiteCatalogTest.java` (a case found by description,
  an unknown description fails with the list of descriptions of the file). **Expected red**: does not compile.
  **Done when**: `./gradlew :modules:core:test --tests '*SuiteCatalog*'` (no case registered yet).

### User Story 1

- [x] T010 [P] [US1] Write by hand the golden files of this phase
  (`modules/core/src/test/resources/golden/{required-keys,dependencies,property-counts,keyword-order-object}.{draft-07,2020-12}.json`)
  from contract json-schema-output "Dialects", "Shape mapping" and "Keyword order": `required` at its place
  after `additionalProperties`; `dependencies` in draft-07 holding the `dependentRequired` keys then the others,
  and a key with both kinds written once as `{"allOf": [{"required": […]}, {…}]}`; `dependentRequired` and
  `dependentSchemas` in 2020-12; `minProperties`, `maxProperties`. And the data sets
  `modules/core/src/test/resources/datasets/{required-keys,dependencies,property-counts}/{valid,invalid}/*.json`.
  **Done, with a move from T019**: the new goldens and data sets would fail the lists of `MetaSchemaConformanceTest`
  (one golden per case), `SchemaWriterTest.hasACaseForEveryGoldenFile` and `ReferenceVerdictTest` (the cases with
  a data set) at once, so their extension to the cases of this phase (`fixtures/CoverageModels`) lands with T010 to
  T018, in the same commit; T019 keeps the suite cases.
- [x] T011 [US1] Write `modules/core/src/test/java/re/neotamia/schema/RequiredKeysTest.java` (US1 sc. 1, 2;
  edge cases on `required`; data-model.md `ObjectSchema.required`; report-format `missing-key`):
  `{"host": "a"}` gives one `missing-key` at `$`, expected `port`, found `object (1 entry)`; no required key:
  `{}` passes as in spec 001; a present `null` gives `missing-value`, never `missing-key`; missing keys in the
  order of `required`; `requiredProperty` = property + required; a key required twice is refused; a required
  key of a closed object without patterns of keys that is neither a property nor an extra name is refused, also
  when that object is the member of a union of types (deliberate, spec FR-009), at
  build, with its location; an extra name or an open object accepts it; writing compared with the golden
  files. **Expected red**: does not compile.
- [x] T012 [US1] Implement: `ObjectSchema.required`, `required(String...)`, `requiredProperty(...)` in
  `modules/core/src/main/java/re/neotamia/schema/ObjectSchema.java` (data-model.md `ObjectSchema.required`,
  equality and `toBuilder()` included); `Category.MISSING_KEY` in
  `modules/core/src/main/java/re/neotamia/schema/validate/Category.java`; the check in `Traversal` (in the
  own-keyword order of report-format "Order of one validation"); `required` in
  `modules/core/src/main/java/re/neotamia/schema/internal/TreeWriter.java`. **Done when**:
  `./gradlew :modules:core:test --tests '*RequiredKeys*'`.
- [x] T013 [US1] Write `modules/core/src/test/java/re/neotamia/schema/DependenciesTest.java` (US1 sc. 3, 4, 6;
  data-model.md `ObjectSchema.dependentRequired`, `ObjectSchema.dependentSchemas`): `ssl` without
  `certificate` gives `missing-key` expected `certificate (required by ssl)`; a dependent shape broken by the
  value reports its anomalies at their paths (through a frame and a `Join`, merged in data order); a key with
  both kinds applies both; a key listed twice in one dependency is refused; a key a
  dependency requires that a closed object forbids is refused, like a required one; the translations of contract
  json-schema-output (golden files of T010), both dialects. **Expected red**: does not compile.
- [x] T014 [US1] Implement `dependentRequired`, `dependentSchema` and their accessors in `ObjectSchema`, the
  dependent shape as an in-place part evaluated in its own frame (`Traversal`), its edge in `ModelGraph`, and the
  two translations in `TreeWriter`. **Done when**: `./gradlew :modules:core:test --tests '*Dependencies*'`.
  **Decisions**: (1) a second `dependentSchema` for one key is refused at build (`dependentSchemas.<key>`), as a
  property declared twice is, rather than replacing the first; (2) a dependent shape is an in-place edge of
  `ModelGraph`, and the cycle rule of `SchemaDocument.Builder` already walks every in-place edge: without it,
  `A = object().dependentSchema("x", ref(A))` would make the validation of `{"x": 1}` loop in this phase. T037 and
  T038 (phase 2) add the logic edges and the full test of the in-place cycles; (3) the written-name segments of
  an extracted dependent shape are `dependentSchemas.<key>`.
- [x] T015 [US1] Write `modules/core/src/test/java/re/neotamia/schema/PropertyCountsTest.java` (US1 sc. 5;
  data-model.md `ObjectSchema.minProperties`, `ObjectSchema.maxProperties`): out of bounds gives `invalid-size`
  (`size >= n`, found `object (N entries)`), `minProperties > maxProperties` is refused. **Expected red**: does
  not compile.
- [x] T016 [US1] Implement `minProperties`/`maxProperties` on `ObjectSchema`, their check and their writing.
  **Done when**: `./gradlew :modules:core:test --tests '*PropertyCounts*'`.
- [x] T017 [US1] Write `modules/core/src/test/java/re/neotamia/schema/write/KeywordOrderTest.java` (R6, FR-042):
  the internal keyword order of `TreeWriter` equals the list of contract json-schema-output "Keyword order";
  every written object of the golden files of this spec follows it; `keyword-order-object` golden files; every
  golden of spec 001 is still produced byte for byte. **Expected red**: does not compile (the order list is not
  exposed).
- [x] T018 [US1] Replace the ad hoc order of `TreeWriter` by one order table (package-private, the full list of
  the contract) used by every shape. **Done when**: `./gradlew :modules:core:test --tests '*KeywordOrder*' --tests '*Writer*' --tests '*Dialect*'`.
  **Commit (T010 to T018)**: `feat(core): require keys and declare dependencies between keys`.
- [x] T019 [US1] Extend `modules/core/src/test/java/re/neotamia/schema/validate/ReferenceVerdictTest.java` with
  the data sets of T010, both dialects (SC-002), and `modules/core/src/test/java/re/neotamia/schema/write/MetaSchemaConformanceTest.java`
  with the new golden files if it lists them (SC-001); register in `SuiteCaseTest` the cases of the excerpts of
  T008 that the model of this phase expresses. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*'`.
  **Done**: the lists of `ReferenceVerdictTest` and `MetaSchemaConformanceTest` moved to T010 (see there); 20
  cases registered in `SuiteCaseTest`, those whose tests are all objects (an open object stands for a schema
  without type). The 15 others are listed in `SuiteCaseTest.DEFERRED` with the phase that expresses them (a
  shape without type or the `false` schema, phase 4), and a test fails when a case of a copied file is neither
  registered nor deferred.
- [x] T020 [US1] Kotlin (FR-060, SC-009, contract kotlin-dsl "Typed scopes"): add to
  `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/DslEquivalenceTest.kt` the cases of T010, then add
  `required`, `requiredProperty`, `dependentRequired`, `dependentSchema`, `minProperties`, `maxProperties` to
  `ObjectScope` in `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Builders.kt`, with KDoc. **Expected
  red**: the test does not compile. **Done when**: `./gradlew :modules:kotlin:check`.
  **Commit (T019, T020)**: `feat(kotlin): require keys and declare dependencies in the DSL`.
- [x] T021 Gate of phase 1 (conventions). **Done when**: the gate passes.
  **Done**: `./gradlew build` exits with 0 (733 core and 35 Kotlin tests, 7 performance tests; SC-006 medians
  about 4 to 5 ms against 100 ms); `git diff b353c76 -- modules/core/src/test/resources/golden/` only adds the 8
  goldens of this phase; the runtime classpath of the core shows `No dependencies`; JaCoCo covers every changed
  line and branch of `src/main`.

**Checkpoint**: required keys and dependencies written and validated in both dialects; spec 001 unchanged.

**Fixed in phase 1 after its Fable review** (found as `OutOfMemoryError` at 8,000 levels with a dependent shape at every level, and a quadratic time with two anomalies):

- [x] C1 The quadratic merge on adversarial data: with a `Join` and an anomaly at every level, each level sorted and
  merged again every anomaly below it, and the replay copied that range again (6.3 s at 10,000 levels, 28 s at
  20,000). The frames now hold the anomalies of a finished check or of a merge as one shared segment, the merge
  takes the runs of the parts in turn (k-way, no sort) and keeps one of two references to one segment at one place
  without opening it. **Test**: `validate/DeepJoinPerformanceTest` (tag `performance`, 10,000 levels under 2 s) and
  `FrameTest.sharesASegmentInsteadOfCopyingIt`. **Done**: the scratch model of the review takes 0.18 s at 10,000
  levels, 0.24 s at 20,000 and 0.55 s at 100,000 (whole JVM run).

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

**Carried over from the review of phase 1** (two items, tests first, each in its own commit):

- [x] C1 The quadratic merge on adversarial data: with a `Join` and an anomaly at every level, each level sorted and
  merged again every anomaly below it, and the replay copied that range again (6.3 s at 10,000 levels, 28 s at
  20,000). **Moved into phase 1** (`perf(core): merge the parts of a Join in linear time on nested data`, PR #19), after
  a review of phase 1 found an `OutOfMemoryError` at 8,000 levels with a dependent shape at every level; this phase only
  restores the identity of the anomalies that hold others (`Frame.Keys`).
- [x] C2 The clean-cache guard: a `Join` marked its value clean without checking its type, because only objects created
  a `Join` in phase 1. Phase 2 creates joins on scalars, so only a container is remembered. **Test**:
  `FrameTest.remembersOnlyAContainerAsClean`, red on T032 (a text validated against a shape with `allOf` was remembered
  as clean by identity).

- [x] C3 The memory of overlapping recursions (a review of phase 1, deferred to this phase): when two distinct
  recursive shapes check the same nested objects with an anomaly at every level, the merge of a level opened the two
  overlapping checks below it, and kept their anomalies as a flat run, so each finished segment retained a copy of
  every anomaly below it: quadratic in time and in the anomalies retained until the end of the validation. A merge now
  folds the items of each range it opens into one segment that remembers the segments opened at its base; the merge of
  the level above finds the other check inside it and keeps it whole. **Test**:
  `DeepJoinPerformanceTest.mergesTwoDistinctRecursionsOverTenThousandLevelsInLinearTime` (10,000 levels under 2 s).
  **Done**: 8,000 levels took 8.0 s and take 0.23 s; 100,000 levels take 0.79 s, and the smallest heap that completes
  grows linearly (64, 128 and 256 MB at 25,000, 50,000 and 100,000 levels, the data and the report included).

**From the pre-merge review of phase 2** (tests first, each in its own commit):

- [x] F1 A nullable reference on the selecting key (FR-057): the selector followed the references of the shape of the
  key without their `nullable`, so `ref("T").nullable(true)` with `T = constant("a")` fixed only `"a"`, and
  `{"type": null}` got `no-alternative-matches` although its alternative accepts it. A nullable reference of the chain
  now makes `null` a value of its alternative; two alternatives that accept `null` give no selector, as two that fix one
  value. **Test**: `KeySelectionTest.selectsTheAlternativeWhoseNullableReferenceAcceptsANullKey` (verdict of networknt in
  both dialects).
- [x] F2 The held alternatives were flat copies: each failing composition copied the anomalies of each alternative
  (`Frame.anomalies()`, then `List.copyOf`), and an alternative that restates a recursive property holds every level
  below, so memory was quadratic in the depth (out of memory at 16,000 levels with a 2 GB heap). An alternative now
  holds `internal/SharedAnomalies`, an immutable list over the items and segments of its frame, which
  `Anomaly.Alternative` keeps as it is; the identity of a composition anomaly in a merge sums up each held list by a
  digest of its anomalies computed through its segments, each segment once, and compares two held lists anomaly by
  anomaly only when their digests are equal. **Test**:
  `DeepJoinPerformanceTest.holdsTheAlternativesOfAHundredThousandFailingCompositionsWithoutCopyingThem` (100,000 levels
  under 5 s in the 512 MB of the test JVM), `FrameTest.holdsItsAnomaliesAsAListThatSharesItsSegments`,
  `CompositionTest.keepsOnceTwoIdenticalCompositionAnomaliesOfDistinctShapes`. **Done**: the model of the review takes
  0.6 s at 100,000 levels, and completes in a 256 MB heap.
- [x] F3 `ValidationReport.format()` and `toString()` were exponential in the nesting: the held anomalies are shared
  instances, and `format()` wrote them again at every place (117 MB of text at nesting 16, out of memory at 20).
  **Decision** (the parent thread, for the user): each held instance is written once, where it comes first; a later
  occurrence among held anomalies is one line, `(same as alternative 1 at $.children[0])`, and a top-level anomaly
  already written keeps its line, its held lines replaced by that reference. Written in contract report-format, "Line of
  format()". A report without held anomalies, every report of spec 001 included, formats as before. **Test**:
  `AnomalyAlternativesTest.formatsAHeldAnomalyOnceAndRefersToItAfterwards` and
  `formatsATreeOfSharedAlternativesInLinearSpace` (nesting 20 under 50,000 characters).
- [x] F4 (not blocking) `ValidationReport.prefixed` ran out of memory on a report nested 100,000 levels, with one
  recursing alternative and one bad leaf: each anomaly was moved alone, its path copied segment by segment, and each
  held list copied flat. A report is now rebuilt at once: each shared segment is visited once, a rebuilt held list is a
  view of the one it replaces (through the rebuilt anomalies, with its segments as views too), and the paths share their
  moved prefixes. `withSeverity` goes the same way. **Test**: the 100,000 levels of
  `DeepJoinPerformanceTest.holdsTheAlternativesOfAHundredThousandFailingCompositionsWithoutCopyingThem`, moved then
  re-severed under its 5 s.
- [x] F5 (not blocking, documented) `format()` of a report whose anomalies nest D levels deep, with one recursing
  alternative, writes on the order of D² characters (22 MB at 1,000 levels), and up to D³ when every level restates
  the recursion, one reference line per anomaly already written (80 MB at 320 levels, measured by the Fable review): each line writes the full path of its
  anomaly and four spaces per level, which only another line format would avoid. Written in contract report-format
  ("Line of format()") and in the Javadoc of `format()`: it is a diagnostic, and a consumer of such a report reads
  `anomalies()` and the held lists, which share their anomalies.
- [x] F6 (not blocking, documented) A map that holds the text of the selecting key twice (an `IdentityHashMap` of two
  `String` instances) is selected by the first of them in its iteration order, the entry spec 001 validates. Written in
  contract report-format ("Key selection"), the nullable reference of F1 with it. **Test**:
  `KeySelectionTest.selectsByTheFirstEntryOfAKeyAnIdentityMapHoldsTwice`.
- [x] F7 (follow-up of the Fable review) `(same as alternative 0 at $)` did not tell an `anyOf` from a `oneOf` that
  both fail at one path. **Decision** (the user): `Anomaly.keyword()` names the composition, and every header and
  reference of `format()` starts with it: `anyOf alternative 0:`, `oneOf key "type":`,
  `(same as anyOf alternative 0 at $)`. Written in contract report-format ("Anomalies held by an anomaly", "Line of
  format()") and data-model. **Test**: `CompositionTest.namesTheKeywordOfEachCompositionThatFailsAtOnePath`,
  `AnomalyAlternativesTest.namesTheKeywordOfTheCompositionInEachHeaderAndReference`.
- [x] F8 (follow-up of the Fable review) `get(int)` on a held list descended its shared segments, a cost per call
  proportional to the nesting. Once the reads of one list have visited eight items per anomaly it holds, it copies
  that list once into an array, linear in its size and kept as long as the list, and every later read takes constant
  time; a list that is only iterated (its `iterator()`: a for-each loop, a stream) never copies, while `listIterator`,
  `subList`, `indexOf` and `equals` read by index. Two threads that reach the copy together may each make one: the
  peak is one copy per such thread, and one copy is kept. The copy is budgeted on the work, not on the number of reads (the
  Fable review of #22): copying at the eighth read ran out of memory in 512 MB when reading `get(0..7)` of each level
  of a report nested 100,000 levels (42 ms on main), and so did `subList` and `indexOf`. Measured with the budget:
  43 ms, heap flat; three full indexed loops over a list of 30,000 anomalies, 16 ms against 11 s before. The memory a
  list keeps is at most an eighth of the work its reads already did, but a consumer that reads deep into every list of
  a deeply nested report keeps one copy per list, quadratic in the depth: it should iterate them instead. The view of
  a shared segment is made once even when two threads read one report, and so is the view a rebuild makes of a segment when two threads rebuild a
  report rebuilt before (pre-existing, found by the same review: 24 threads calling `withSeverity` on one `prefixed`
  report ran out of memory). **Test**: `FrameTest.holdsItsAnomaliesAsAListThatSharesItsSegments`,
  `FrameTest.makesOneViewOfASegmentWhenTwoThreadsAskForItTogether`.

The memo of the finished checks stays exact (container, shape and path, all by identity but the path) and confined to
the `Containers` of one validation. With many alternatives, it holds one shared segment per finished container check that
had anomalies, failing alternatives included, until the end of the validation: memory is linear in the anomalies the
validation computes, and only until the outermost `Join` ends: a replay needs a recording frame, which exists only under a
`Join`, and outside any `Join` each path is checked once, so the finished checks (and the identities of the anomalies
compared) are dropped then. Measured on 100,000 values each checked by a `oneOf` of three objects: the peak heap over the
data went from 534 MB to 262 MB, and 200,000 conforming values validate in a 128 MB heap, against 96 MB for an object of
spec 001 on the same data.

- [x] T022 [P] [US2] Write the golden files and data sets of this phase
  (`modules/core/src/test/resources/golden/{composition,conditional,not,const,key-selection,reference-forms}.{draft-07,2020-12}.json`,
  `modules/core/src/test/resources/datasets/{composition,conditional,key-selection,recursive-logic}/{valid,invalid}/*.json`)
  from contract json-schema-output ("Shape mapping", "Compositions in the shape of a reference form",
  "Example").
  **Done, spread over the tasks that produce them** (as T010 in phase 1: a golden or a data set without its model fails
  `MetaSchemaConformanceTest`, `SchemaWriterTest.hasACaseForEveryGoldenFile` and `ReferenceVerdictTest` at once):
  `composition`, `conditional`, `not` with T025; `const` with T027; the data sets `composition`, `conditional`,
  `recursive-logic` with T032; `key-selection` (golden and data sets) with T034; `reference-forms` with T036. Added to the
  list: the golden `recursive-logic`, since its data sets need a model of `CoverageModels`, which has one golden per case.
  The data sets of `key-selection` are lists, the root of the example of the contract.
- [x] T023 [P] [US2] Copy the US2 suite excerpts listed in the header, with the README rows.
- [x] T024 [US2] Write `modules/core/src/test/java/re/neotamia/schema/LogicModelTest.java` (R2; data-model.md
  `Schema.logic`, `Logic.allOf`, `Logic.anyOf`, `Logic.oneOf`, `Logic.not`, `Logic.condition`, `Logic.then`, `Logic.otherwise`):
  `allOf`/`anyOf`/`oneOf` append, `not`/`when`/`then`/`otherwise` keep the last value; `then` or `otherwise`
  without `when` are kept; logic on a `RefSchema` is refused at build; builder overloads prefix locations
  (`allOf[1].minLength`); equality and `toBuilder()` keep the logic; `Logic.empty()` on every spec 001 model.
  **Expected red**: does not compile.
- [x] T025 [US2] Create `modules/core/src/main/java/re/neotamia/schema/Logic.java`, add `logic()` to
  `modules/core/src/main/java/re/neotamia/schema/Schema.java` and the final methods to
  `modules/core/src/main/java/re/neotamia/schema/SchemaBuilder.java`, carried by every shape (equality,
  `toBuilder()`), the logic members as in-place edges in `ModelGraph`, and their writing in `TreeWriter`
  (`allOf`, `anyOf`, `oneOf`, `not`, `if`, `then`, `else`, each written even without the others).
  **Done when**: `./gradlew :modules:core:test --tests '*LogicModel*' --tests '*Writer*'`.
  **Commit (T024, T025)**: `feat(core): give every shape the logic keywords`.
  **Done, with T037 and T038 moved here**: the logic members are in-place edges of `ModelGraph`, and the cycle rule
  of `SchemaDocument.Builder` already walks every in-place edge (phase 1, T014 decision 2), so the cycles through the
  logic are refused as soon as the edges exist; `InPlaceCycleTest` is written with `LogicModelTest`, before `Logic`. The
  goldens `composition`, `conditional` and `not` of T022 and their models (`fixtures/CoverageModels`) land here, with
  the writing they test; their data sets land with T032, which validates them.
- [x] T026 [US2] Write `modules/core/src/test/java/re/neotamia/schema/ConstSchemaTest.java` (data-model.md
  `ConstSchema.value`; US4 sc. 6 shares it): `constant("v2")` with `"v3"` gives `not-in-enum` expected `"v2"`;
  `1` equals `1.0`; an object constant compares by JSON equality; `constant(null)` and a `nullable` constant are
  refused; written `const` in both dialects. **Expected red**: does not compile.
- [x] T027 [US2] Create `modules/core/src/main/java/re/neotamia/schema/ConstSchema.java` (and its builder), add
  it to the permits of `Schema` and `SchemaBuilder`, `Schemas.constant(Object)`, its writing and its check.
  **Done when**: `./gradlew :modules:core:test --tests '*ConstSchema*'`.
  **Commit**: `feat(core)!: add the constant shape` with the footer
  `BREAKING CHANGE: Schema permits ConstSchema; an exhaustive switch over Schema needs a new branch.`
  **Done**: the `const` golden of T022 and its model land here. A constant different from the value gives the generated
  message (`Expected "v2", found "v3".`), without the suggestion of an enumeration: the constant is the only value.
- [x] T028 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/AnomalyAlternativesTest.java`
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
- [x] T029 [US2] Implement `Anomaly.Alternative`, `Anomaly.Selection`, the builder methods and accessors in
  `modules/core/src/main/java/re/neotamia/schema/validate/Anomaly.java`, the recursive `prefixed`, the recursive
  `withSeverity` and the held lines of `format()` in
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationReport.java`, and the constants
  `NO_ALTERNATIVE_MATCHES`, `SEVERAL_ALTERNATIVES_MATCH`, `FORBIDDEN_SHAPE` in `Category`. **Done when**:
  `./gradlew :modules:core:test --tests '*AnomalyAlternatives*' --tests '*IntegratorReport*' --tests '*ValidationReport*'`.
  **Commit (T028, T029)**: `feat(validate): let an anomaly hold the anomalies of each alternative`.
  **Done**: `prefixed`, `ValidationReport.withSeverity` and `format()` walk the held anomalies with an explicit stack, so
  a report nested 10,000 levels deep is moved without a recursion per level (the indentation of `format()` grows with
  the depth, so its text does too). The identity of an anomaly in the merge of the frames includes what it holds.
- [x] T030 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/CompositionTest.java` (US2 sc. 1 to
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
- [x] T031 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/AlternativeReportTest.java`
  (SC-003): for every `no-alternative-matches` and `several-alternatives-match` produced by the data sets of
  T022 and by the suite cases of this phase, outside FR-057, each held alternative equals
  `Validator.of(document of that alternative).validate(value).prefixed(path of the value)`; the test also fails
  when a data set expected to produce a composition anomaly produces none. **Expected red**: no composition
  anomaly is produced yet.
- [x] T032 [US2] Implement the evaluation of the logic in `Traversal` with frames and `Join` (R9): own keywords
  first, then the parts in keyword order, verdict with the default severities, what is reported and what is
  held, no cascade, data-order merge and deduplication. **Done when**:
  `./gradlew :modules:core:test --tests '*Composition*' --tests '*AlternativeReport*'` and the spec 001 suite.
  **Done, with moves**: the data sets `composition`, `conditional` and `recursive-logic` of T022 land here, with the
  model and the golden `recursive-logic` (an addition to the list of T022: `ReferenceVerdictTest` reads the data sets of
  `CoverageModels`, which `MetaSchemaConformanceTest` gives one golden per case), and the extension of
  `ReferenceVerdictTest` of T040 to them and to the new categories. The dependent shapes of phase 1 now go through the
  same evaluation as the logic, last among the parts. A value refused by its own type (`missing-value`, `wrong-type`,
  `cyclic-value`) gets nothing else. A composition of one alternative says `any of 1 alternative`. **Commits**: the
  group T030 to T038 is split: T030 to T032 here, the clean-cache guard (C2) next, then T033 and T034, then T035 and
  T036 (T037 and T038 are in T025).
- [x] T033 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/KeySelectionTest.java` (US2 sc. 7,
  8; FR-057; SC-011; R14; report-format "Key selection"): ten actions fixing `type` to their constant; `volum`
  typo holds only the `sound` alternative (`missing-key` `volume`, `unknown-key` `volum`) with
  `selection()` = `type`, index; `"sond"` holds one `not-in-enum` at `$.type` listing every value, with the
  suggestion; no `type` holds one `missing-key`; `"type": null` holds one `missing-value` at `$.type`, unless an
  alternative's enumeration is `nullable`, which `null` then selects; a `null` value (not an object) gets the
  plain report, `several-alternatives-match` included when two alternatives accept `null`; selection through references and through an `EnumSchema`
  (nullable included); no selection when two alternatives share a value (`1` and `1.0`), when an alternative
  is not an object, or when the value is not an object (full report); verdicts equal to networknt.
  **Expected red**: the full report is produced instead of the selection.
- [x] T034 [US2] Create `modules/core/src/main/java/re/neotamia/schema/internal/Prepared.java` (facts computed at
  `Validator.of`: has logic, selecting key of each composition, compiled patterns moved from `Traversal`) and
  evaluate only the selected alternative in `Traversal`. **Done when**:
  `./gradlew :modules:core:test --tests '*KeySelection*' --tests '*Composition*'`.
  **Done**: the golden `key-selection` (the example of the contract, a list at the root) and its data sets land here;
  `ReferenceVerdictTest` and `AlternativeReportTest` read a data set as any JSON value, not only an object. The message of
  the anomaly of an absent key is `No alternative matches: "type" is missing.` (the contract gives only the two others);
  a selected alternative that passes is reported as a matching one (its warnings at their paths). `Prepared` holds no
  "has logic" fact: `Schema.logic().isEmpty()` is one field read. **After the rebase on phase 1** (FR-057 as amended):
  a selecting key present with `null`, which no alternative accepts, holds the `missing-value` of the key at its path,
  expected every value, with the message `No alternative matches: "type" is null.`; a `null` value is not an object and
  gets the plain report (`KeySelectionTest.holdsTheMissingValueOfANullKey`, `givesThePlainReportToANullValue`, data set
  `no-alternative-matches.null-type`).
- [x] T035 [US2] Write `modules/core/src/test/java/re/neotamia/schema/write/ReferenceFormsTest.java` (FR-042, R8,
  contract json-schema-output "Compositions in the shape of a reference form"): the three compositions write
  the text of the spec 001 reference they spell, in both dialects (the third in draft-07 only), with the inner
  reference bare even when its target accepts `null`; their report stays a composition report.
  **Expected red**: the natural writing differs for the target that accepts `null`.
- [x] T036 [US2] Implement the recognition of the three forms in `TreeWriter`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceForms*'`.
  **Done**: the golden `reference-forms` of T022 lands here. Two forms need a rule (a bare reference written where it
  would carry its own exclusion of `null`); the third, the draft-07 reference with neighbours, already has the text of
  the reference, which the test asserts. A composition is a form only on a free shape whose parts are bare and are not
  definitions of the plan.
- [x] T037 [US2] Write `modules/core/src/test/java/re/neotamia/schema/InPlaceCycleTest.java` (R5, FR-056,
  data-model.md `SchemaDocument` rule 2): `A = allOf(ref B)`, `B = anyOf(ref A)` refused with the location and
  the cycle; a cycle through `not`, `if`, `then`, `else` and dependent shapes refused; a recursion through
  `properties` or `items` accepted; spec 001's `A = ref B`, `B = ref A` still refused with its message.
  **Expected red**: the first document builds.
- [x] T038 [US2] Extend the cycle check of `SchemaDocument.Builder` to every in-place edge of `ModelGraph`.
  **Done when**: `./gradlew :modules:core:test --tests '*InPlaceCycle*' --tests '*SchemaDocument*'`.
  **Commit (T030 to T038)**: `feat(core): validate compositions and report their alternatives`.
  **Done in T025** (see there): nothing was left to extend.
- [x] T039 [US2] Write `modules/core/src/test/java/re/neotamia/schema/validate/CompositionPerformanceTest.java`
  (tag `performance`, SC-008, R12): 10,000 values each checked by a `oneOf` of three objects, conforming data and
  data where every value fails, median of 5 calls after warm-up below 300 ms each, protocol of
  `ValidationPerformance` of spec 001; the two SC-006 classes of spec 001 unchanged. **Done when**:
  `./gradlew :modules:core:performanceTest` (fix the frame allocation if it fails, never the threshold).
  **Done**: medians about 30 ms (conforming) and 36 ms (every value fails) against 300 ms; SC-006 unchanged (3 to 5 ms).
  The alternatives fix no key, so every one is evaluated: the selection of FR-057 is not the path measured. The memory of
  many alternatives was checked here: see C2 above and the commit `perf(core): forget the finished checks when the
  outermost Join ends`.
- [x] T040 [US2] Verdicts and conformance (SC-001, SC-002): data sets of T022 in `ReferenceVerdictTest`, both
  dialects; new golden files in `MetaSchemaConformanceTest`; suite cases of T023 in `SuiteCaseTest`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*'`.
  **Done**: the data sets and the categories of `ReferenceVerdictTest` moved to T032 and T034 (see there);
  `MetaSchemaConformanceTest` reads the goldens of `CoverageModels`, so it covers the new ones without a change. In
  `SuiteCaseTest`, 148 cases of the nine copied files (both dialects) are registered, 434 tests of the suite checked four
  ways each; the 93 others are listed in `DEFERRED_LOGIC` with what expresses them: the `true` and `false` schemas, an enumeration of containers,
  an empty enumeration and a shape without type (phase 4), `unevaluatedProperties` (phase 6b), `$id`, anchors and
  references by URI (phase 6a), and a JSON pointer to any place, a remote reference or a definition name outside
  `[A-Za-z0-9._-]` (spec 003). `{"const": null}` is registered as `nul()`. `SuiteCaseTest.registered()` is public, for
  `AlternativeReportTest`.
- [x] T041 [US2] Kotlin: cases of T022 in `DslEquivalenceTest.kt`, then `allOf`, `anyOf`, `oneOf`, `not`,
  `condition(test, then, otherwise)`, `then`, `otherwise` on `MetaScope` and `constant(...)` on `ShapeFactory`
  in `Builders.kt` (contract kotlin-dsl "Common part", "New factories"). **Expected red**: does not compile.
  **Done when**: `./gradlew :modules:kotlin:check`.
  **Commit (T039 to T041)**: `feat(kotlin): compose shapes in the DSL`.
  **Done, with an addition to contract kotlin-dsl**: `MetaScope` is also a `ShapeFactory`. Under `@SchemaDsl` the
  factories of an enclosing scope cannot be called implicitly, so a shape of the logic is otherwise built outside the
  block (the example of the contract hoists its references into vals); with it, `any { oneOf(ref("Sound"),
  ref("Message")) }` compiles as well. The seven goldens of this phase are built
  with the DSL and with the Java API (`DslEquivalenceTest`). **Commits**: T039 and T040 have their own
  (`test(core): …`), this one is `feat(kotlin): compose shapes in the DSL`.
- [x] T042 Gate of phase 2. **Done when**: the gate passes.
  **Done** (on `main` at 38b3721, after phase 1 was merged): `./gradlew clean build performanceTest` exits with 0: 1,814
  core tests, 38 Kotlin tests and 12 performance tests (SC-006 medians 4 to 7 ms against 100 ms, SC-008 medians 30 to
  35 ms against 300 ms, the two cases of 10,000 nested Joins of `DeepJoinPerformanceTest` under 2 s); `git diff
  origin/main -- modules/core/src/test/resources/golden/` only adds the 14 goldens of this phase; the runtime classpath
  of the core shows `No dependencies`. JaCoCo covers every changed line (750) and branch (634) of `src/main`.

**Checkpoint**: the two P1 stories of logic and required keys delivered; reports hold alternatives.

---

## Phase 3a (PR `feat/002-3a`): User Story 3 - Formats, part 1: parser, `regex` and the GraalJS harness (Priority: P1)

**Goal**: an ECMA-262 2025 parser in Unicode mode (R17), the `regex` format, the annotation mode of formats
(FR-022), and ECMA-262 patterns in the reference validator (R21).

**Independent test**: `./gradlew :modules:core:test --tests '*EcmaParser*' --tests '*Format*' --tests '*ValidationOptions*' --tests '*GraalJs*'`.

**Golden files added**: `formats-regex` (both dialects). **Corpora added**: suite `optional/format/regex.json`
(both dialects); `modules/core/src/test/resources/patterns/syntax.json` (every construct of contract patterns,
valid and invalid). **Draft-07 refusals added**: none.

- [x] T043 Add to `gradle/libs.versions.toml` the version `graaljs = "25.0.1"` and the libraries `graalSdk`
  (`org.graalvm.sdk:graal-sdk`), `graalJsLanguage` (`org.graalvm.js:js-language`), `graalTruffleRuntime`
  (`org.graalvm.truffle:truffle-runtime`); add them as `testImplementation` to
  `modules/core/build.gradle.kts`, with the system property `polyglot.engine.WarnInterpreterOnly=false` on every
  `Test` task. **Done when**: `./gradlew :modules:core:dependencies --configuration testRuntimeClasspath | grep -c 'org.graalvm'`
  is above 0 and `./gradlew :modules:core:verifyNoRuntimeDependencies` passes (FR-061).
- [x] T044 Write `modules/core/src/test/java/re/neotamia/schema/testing/GraalJsTest.java`: a context with
  `js.ecmascript-version=2025` compiles `(?i:a)` and `(?<y>a)|(?<y>b)` with the `u` flag, refuses `\a` with
  `u`, matches `/\p{L}/u` on `é`; one shared context, closed at the end of the JVM. **Expected red**: does not
  compile.
- [x] T045 Create `modules/core/src/test/java/re/neotamia/schema/testing/GraalJs.java` (`isValid(pattern)`,
  `find(pattern, text)`, the shared context). **Done when**: `./gradlew :modules:core:test --tests '*GraalJs*'`.
- [x] T046 Write `modules/core/src/test/java/re/neotamia/schema/testing/UnicodeRegularExpressionFactoryTest.java`
  (R21): networknt, through `NetworkntReferenceValidator`, validates a **draft-07** schema
  `{"pattern": "^\\p{L}$"}` against `"é"` (valid), `{"pattern": "^\\u{1F600}$"}` and `^.$` against `"😀"`
  (valid), which its own factory gets wrong in draft-07. **Expected red**: those draft-07 cases fail with the
  default JDK engine. Observed: only the code point escape fails there with a `PatternSyntaxException`; the two
  others pass with the JDK engine, which reads `.` as a code point and `\p{L}` as a property, so the case of `^.$`
  documents the target instead of failing. The factory still has to handle it, as the property escape of a
  pattern it reads in draft-07 proves.
- [x] T047 Create `modules/core/src/test/java/re/neotamia/schema/testing/UnicodeRegularExpressionFactory.java`
  (a networknt `RegularExpressionFactory` compiling `new RegExp(p, "u")` through `GraalJs`) and give it to the
  registry in `modules/core/src/test/java/re/neotamia/schema/testing/NetworkntReferenceValidator.java`.
  **Done when**: `./gradlew :modules:core:test --tests '*UnicodeRegularExpressionFactory*' --tests '*ReferenceVerdict*' --tests '*ReferenceValidator*'`.
  **Commit (T043 to T047)**: `test(core): compare patterns with an ECMA-262 engine in Unicode mode`.
- [x] T048 [P] [US3] Copy the suite `optional/format/regex.json` of both dialects and write
  `modules/core/src/test/resources/patterns/syntax.json` (each row of contract patterns: a pattern, valid or
  not, the construct and its code point index when refused).
- [x] T049 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/EcmaParserTest.java` (R17,
  contract patterns "Three outcomes", "Syntax errors"): every pattern of `syntax.json` is accepted or refused
  as listed, a refusal naming the construct and its index in code points; for every pattern of the file, the
  parser accepts it exactly when `GraalJs.isValid` does; the tree of `(?<year>\d{4})-\k<year>` holds a named
  group and a backreference with their positions. **Expected red**: does not compile.
- [x] T050 [US3] Create `modules/core/src/main/java/re/neotamia/schema/internal/regex/EcmaNode.java` (sealed
  internal tree with code point positions) and
  `modules/core/src/main/java/re/neotamia/schema/internal/regex/EcmaParser.java` (iterative where a nesting can be
  deep, early errors of ECMA-262 2025), with `package-info.java` ("not an API"). **Done when**:
  `./gradlew :modules:core:test --tests '*EcmaParser*'`.
- [x] T051 [US3] Write the `regex` and annotation-mode cases (US3 sc. 4, 5; FR-022; data-model.md
  `ValidationOptions.checkFormats`): in `modules/core/src/test/java/re/neotamia/schema/internal/FormatsTest.java`,
  the suite file `regex.json` of both dialects and a text that is valid ECMA-262 but refused by the
  translator still valid; in `modules/core/src/test/java/re/neotamia/schema/validate/ValidationOptionsTest.java`,
  `checkFormats(false)` gives no `invalid-format` for `date`, `uri`, `regex`, and still one for a local
  format; `checksFormats()` defaults to `true`; golden files `formats-regex` (`format: "regex"`).
  **Expected red**: does not compile (`StringFormat.REGEX`, `checkFormats` absent).
- [x] T052 [US3] Add `REGEX` to `modules/core/src/main/java/re/neotamia/schema/StringFormat.java` (Javadoc: ECMA-262
  2025, syntax only), its check in `modules/core/src/main/java/re/neotamia/schema/internal/Formats.java`
  through `EcmaParser` and its name in `Formats.byJsonName` (every later format task adds its names there too), `checkFormats`/`checksFormats` in
  `modules/core/src/main/java/re/neotamia/schema/validate/ValidationOptions.java`, honoured by `Traversal` for
  every format written as `format`. **Done when**:
  `./gradlew :modules:core:test --tests '*Format*' --tests '*ValidationOptions*'`.
- [x] T053 [US3] Kotlin: `validationOptions { checkFormats(false) }` and `string(format = StringFormat.REGEX)` in
  `DslEquivalenceTest.kt` and `DslMetadataTest.kt` (no new DSL symbol). **Done when**: `./gradlew :modules:kotlin:check`.
  **Commit (T048 to T053)**: `feat(core): check the regex format and allow formats as annotations`.
- [x] T054 Gate of phase 3a. **Done when**: the gate passes.

**Review round (Opus), after the two commits of the phase.** Each fix has a row of `syntax.json` or a test
that was red before it, checked against `GraalJs` as the reference:

- **R-a, duplicate group names in one pass.** `EcmaParser` copied the path of the pattern for every named
  group and compared every pair of names, so twenty thousand nested named groups ran out of memory, and fifty
  thousand groups, flat, in alternatives, or with fifty thousand references, took 4.5 s to 7.0 s. The names of
  the alternative being read, of the groups that closed in it, and of every enclosing alternative now form a
  set (`EcmaParser.frontier`): a name joins it in constant time, and leaves it when its alternative starts
  another branch. A closed group gives its names back, since a value that follows the group can still match a
  branch it did not take (`(?:(?<a>x)|y)(?<a>z)` is refused, as the engine refuses it), which the retired names
  of a frame restore when the frame closes. The names a frame holds are an immutable concatenation
  (`EcmaParser.Names`), so a group hands them to its parent in constant time however deep the pattern nests.
  `EcmaParserTest` holds the three timings: 100k nested named groups, 100k flat, 100k references.
- **R-b, duplicate names of sibling groups.** The comparison of the two paths ignored the disjunction of a
  step, so `(?:x|(?<a>y))(?:(?<a>z)|w)` was accepted. The frontier refuses it, and `syntax.json` holds it with
  the six shapes of the engine that the rule covers.
- **R-c, `(?i-:a)`.** Refused, while ECMA-262 2025 refuses a `-` only when it writes nothing at all (`(?-:a)`).
- **R-d, escapes of a group name.** `readUnicodeEscape` was called for any `\` of a name, so `(?<\x{41}>x)`,
  `(?<a\a0041>x)` and `(?<\q{41}>x)` were accepted. An escape of a name must be `\u`, for a group and for a
  reference alike.
- **R-e, identifier rules of a group name.** `Character.isUnicodeIdentifierStart` and `isUnicodeIdentifierPart`
  admit the identifier ignorable characters, which `(?<a\u0001>x)`, `(?<a\u00AD>x)`, `(?<a\u200B>x)`,
  `(?<a\uFEFF>x)`, `(?<a\u007F>x)` and `(?<a\u{E0001}>x)` used, and the vertical tilde U+2E2F, a letter of
  Pattern_Syntax. The predicate is now ID_Start and ID_Continue of UCD 16.0.0 (G5): `$`, `_`, ZWNJ, ZWJ,
  Other_ID_Start and Other_ID_Continue added, U+2E2F and the ignorable characters excluded.
- **R-f, `\p{space}`.** Refused, while ECMA-262 2025 names it as an alias of `White_Space`. The binary table is
  rebuilt from the database (R-g) from every field of `PropertyAliases.txt`, which adds `space` and nothing
  else: the other ECMA alias is not missing.
- **R-g, provenance of the property tables.** `PropertyAliases.txt`, `PropertyValueAliases.txt` and
  `DerivedCoreProperties.txt` of UCD 16.0.0 are committed under `modules/core/src/test/resources/ucd/`, with
  the licence header they are published with (the version follows G5). `EcmaPropertiesTest` rebuilds the three tables from them and compares, and checks every name
  of every table against `GraalJs`, in both directions: the twenty-five properties that ECMA-262 2025 does not
  name, and the script of scripts `Hrkt` and `Katakana_Or_Hiragana`, are refused by the engine too.
- **R-h, quantifier counts.** `a{99999999999999999999,99999999999999999998}` was accepted, since both counts
  saturate before the order check. They are compared as digit strings with the leading zeros removed, so
  `a{00012,00013}` is accepted and that one refused.
- **R-i, error paths and rows.** An unclosed `\p{L`, an unclosed `\u{41`, a second `-` in `(?i-m-s:a)`, `\e`,
  `\h`, `\G`, `\Z`, `\N{x}` and `(?<a>x)|\k<a>` are rows of `syntax.json` now, with every case of R-b to R-f.
- **R-j, Javadoc and wording.** `{@code \\p{...}}` rendered two backslashes in `EcmaParser` and
  `EcmaProperty`; the three em dashes of `DslMetadataTest.kt` are gone.
- **R-k, the Unicode version of the syntax (G5, R24).** The tables of `EcmaProperties` and the new
  `EcmaIdentifier` are the 16.0.0 ones, the version of the reference engine, so the verdict of a pattern no
  longer follows the `java.lang.Character` of the JDK. The seven scripts of 16.0 are accepted, the four of
  17.0 refused (`Sidetic`, `Tolong_Siki`, `Beria_Erfe` and `Tai_Yo`, the 172 entries of 16.0.0 becoming 176 in
  the 17.0.0 `PropertyValueAliases.txt`; the short name `Chis` of the corpus was no name of either edition,
  and `\p{scx=Tayo}` took its place), `(?<\u{10D50}>x)` is valid, and `EcmaIdentifierTest` rebuilds the two range tables from
  `DerivedCoreProperties.txt` and compares them with the engine on the characters of the edition.
- **R-l, the clock of the names (re-review).** The per-frame name sets of R-a cost 2^depth on one name under a nest
  of groups that each write an alternative and close right after it: a pattern of about a hundred code points took
  26 s, and since `format: "regex"` reads instance data, a client string hung the validation. Each name now keeps
  only the time of its last declaration, and a clock advances at every group opened and every `|` read; a
  declaration conflicts exactly when no frame that both declarations sit in has started another alternative
  since, which is one binary search over the frames that were open at the earlier time. Every earlier declaration
  of a name sits in a different alternative from the last one, so the last answers for all of them: 60,000
  patterns of the differential of the round and 200,000 name-dense patterns, one third of them with named groups,
  agree with the engine with no disagreement. `EcmaParserTest` holds the four shapes of the refusal at depth 30
  within 150 ms, and at 100,000 levels within the budget of a linear pass.
- **R-m, the identifier tables against the engine.** `EcmaIdentifierTest` checks the bounds of every range of both
  tables, the first three planes and a fixed sample, each as the start of a name, as the rest of a name and as a
  literal, which is 21,000 code points and no disagreement with the engine.
- **R-n, the two bugs of the engine (second re-review).** GraalJS 25.0.1 misjudges patterns of the duplicate
  name rule in both directions, and `GraalJs` reports each one instead of hiding it.
  - It raises an `AssertionError` in `JSRegexParser.canBothParticipate`, its own duplicate name check, on
    patterns that repeat a name across the alternatives of a quantified group, and it does so on patterns this
    parser refuses as well as on valid ones: `x(?<a>\k<a>|(?<a>)+)*|x` is invalid for ECMA-262 2025 and for
    this parser, and the engine asserts on it. `GraalJs.isAssertionOfTheEngine` matches a frame of the polyglot
    stack whose method is `canBothParticipate`, the failure names that frame and repeats the message of the
    engine, and `GraalJsTest` asserts on the cause's stack trace rather than on a text this code writes.
  - It silently refuses the valid `x|x(?<a>)?|(?<a>)` with a plain `SyntaxError`, while V8 and this parser accept
    it; `x|(?<a>)?|(?<a>)` and `(?<a>)?|(?<a>)`, its own shorter forms, are accepted by the engine, which is how
    the case was narrowed. `GraalJsTest` pins the refusal as a bug of the engine.
  - `EcmaParserDifferentialTest` reads 2,000 seeded name-dense patterns with the engine, so the "no disagreement"
    claim of R-l has a reproducible test. A disagreement fails it, and the two patterns above are the only ones
    it tolerates: an allowlist keyed by the exact pattern, each with the verdict of V8 taken through
    `node -e 'new RegExp(pattern, "u")'` (Node 26, V8 14), the engine being wrong on both. A second test,
    `allowsOnlyThePatternsWhereTheEngineIsWrong`, makes the allowlist self-checking: it asserts that the parser
    follows V8 on each entry and that the engine disagrees with V8 there, so a fixed engine fails it instead of
    silently widening the tolerance. The first version of the test tolerated every disagreement on a pattern with
    two `(?<`, which counts a negative lookbehind `(?<!` and would have masked a parser regression; the sample
    itself disagrees on no pattern (it refuses 1,437 of 2,000 and the engine refuses exactly those). `syntax.json`
    also holds an escape inside a reference, `(?<a>x)\k<\x{61}>` and `(?<a>x)\k<\q{61}>`, refused as the engine
    refuses them.
- **R-o, the search for the shared frame (second re-review).** Nothing pinned the binary search for the deepest
  frame open at the earlier declaration of a name: reaching for the innermost frame instead of that one still
  passed the whole suite, while it accepts `(?<a>x)(?:y|(?<a>z))`, which the engine refuses. `syntax.json` now
  holds five refusals that reach the rule `(?<a>x)(?:y|(?<a>z))`, `(?:(?<a>x)(?:y|(?<a>z)))`,
  `(?=(?<a>x))(?:y|(?<a>z))`, `(?:(?<a>x)|(?<a>y))(?<a>z)` and `((((?<a>x)|)|)|)(?<a>y)`, and four valid patterns
  that keep the rule from being too strict, among them `((((?<a>x)|)|)|(?<a>y))`. Two refusals also cover a
  deep nest: `refusesARepeatedNameOfADeepNestAndOfTheFrameThatFollowsIt`, where a name is written again after a
  thousand groups have closed, and `refusesARepeatedNameBelowADeepNestThatReadAnAlternative`, where the second
  name sits below a thousand groups entered after the first one and given an alternative, which is the shape the
  innermost frame gets wrong. With the innermost frame substituted for the shared one, the corpus test, the index
  test, the second refusal and the differential fail.
- **R-p, wording and timing (second re-review).** `barPrefix` was threaded from the parent frame and never used,
  since the frame the search returns was opened before the declaration and only its own `|` reads matter: it is
  `lastBar`, read as 0 on open. The branch `level < 0` of the search could not happen, as the root opens at time
  0 and the false answer of the search decides that case. The Javadoc of the class and of the test say one
  binary search per repeated name, O(n log depth), instead of a comparison per group. The timed tests carry the
  `performance` tag and `assertTimeoutPreemptively`, so a regression fails instead of hanging the `test` task
  under JaCoCo. `GraalJsTest` documents its two engine-bug tests as canaries that must go when GraalJS fixes
  them.
- **R-q, every branch of the parser (Codecov).** `codecov/patch` read 95.36 % of the diff, all of it partial
  branches of `EcmaParser` and `EcmaNode$Modifiers`. Fifty rows join `syntax.json`, each verdict checked against
  the engine by the corpus test: an escape at the end of a pattern (`a\0`, `a\0b`, `a\01`, `a\x4`, `a\u`,
  `a\u12`, `\x:0`, `\x4g`, `\xg0`, `\xG0`), the four forms of a surrogate escape (`\u0041`, `\uD800a`,
  `\uD800abcdefg`, `\uD800\\`, `\uD800\\abcdefg`, `\uD800\u0041`, `\uD800\u12Z4`, `\u{FFFFFFFFFFFFFFFFFFFF}`),
  a name and a reference that are not closed (`a\k`, `a\kx`, `[\k`, `[\x`, `[\u`, `[\c`, `[\c{`, `[\0`, `[\1`),
  the controls of a class (`\c{`, `\c[`), the modifier groups that remove a modifier or write one twice
  (`(?m-:a)`, `(?s-:a)`, `(?-m:a)`, `(?-s:a)`, `(?-ms:a)`, `(?-im:a)`, `(?-ii:a)`, `(?m-m:a)`, `(?s-s:a)`,
  `(?mm:a)`, `(?ss:a)`, `(?iim:a)`), and the counts of a quantifier (`a{5,120}`, `a{120,5}`, `a{,5}`, `a{1,`,
  `a{1,x}`). `EcmaNodeTest` covers the eighteen branches of `EcmaNode.Modifiers.applied` with the table of the
  scopes that add and remove a modifier. One guard went away instead of being covered: `readGroupName` repeated
  the check of `openGroup` that a `(?<` has a fourth code point, so its refusal was unreachable; `openGroup` is
  the only caller. `EcmaParser` is at 458 of 458 lines and 418 of 418 branches, `EcmaNode` and every other class
  of the package at 100 % of their instructions, lines and branches, with no exclusion and no target lowered.

**Commits of the round**: `19f747e fix(core): decide the group names of a pattern in one pass`,
`89ded93 fix(core): build the property tables from the Unicode database`,
`a2e2966 fix(core): read the syntax of a pattern at Unicode 16.0`,
`f04aeb7 fix(core): track the group names of a pattern with a clock`, which replaces the per-frame name sets of
the first with the clock of the last declaration (an exponential cost, found by the re-review),
`6d6658f Merge remote-tracking branch 'origin/dev' into feat/002-3a`,
`52626e3 fix(core): pin the duplicate name rule against the engine and report its two bugs`, which holds
R-n to R-p, `3f1b487 fix(core): cover every branch of the pattern parser`, which holds R-q, and
`test(core): fail the differential on every pattern the engine misreads` and
`docs(spec): name the four scripts of Unicode 17.0`, which hold the two findings of the CodeRabbit review of the
pull request.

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

- [ ] T055 [P] [US3] Write the RFC corpora of the header (each example with its RFC and section, contract
  formats "Formats of spec 002", among them `P1Y2D`, `PT1H2S`, `example.`, `01.1.1.1`, the nine `IPv6address`
  forms, `/a#b`, `0+1/x`, the valid `r3---sn-xxxx.googlevideo.com`) and copy the suite files, with the README rows.
- [ ] T056 [US3] Write the first group in `FormatsTest` (US3 sc. 1 to 3; contract formats): `duration` follows the
  chained ABNF (`PT1H30M` valid, `1h30`, `P1Y2D`, `PT1H2S`, `P1Y2W` invalid); `ipv4` (`192.168.0.1` valid,
  `256.1.1.1`, `01.1.1.1`, a Bengali digit invalid); `ipv6` (nine forms, no zone identifier); `hostname`
  (63-octet label limit, 253 in total, no trailing dot, no empty label, `r3---sn-xxxx.googlevideo.com`
  valid: `--` in positions 3 and 4 is refused only in a U-label, phase 3c); the suite and RFC corpora of those four formats, the `xn--` descriptions of
  `hostname.json` listed as deferred to 3c (gap G4). **Expected red**: does not compile (new `StringFormat`
  values absent).
- [ ] T057 [US3] Add `DURATION`, `IPV4`, `IPV6`, `HOSTNAME` to `StringFormat` (Javadoc with the grammar and its
  reference), and create `modules/core/src/main/java/re/neotamia/schema/internal/format/{Durations,IpAddresses,Hostnames}.java`
  (single-pass scanners, 001-R7), dispatched by `Formats`, written by `TreeWriter`. **Done when**:
  `./gradlew :modules:core:test --tests '*Format*'`.
- [ ] T058 [US3] Write the second group in `FormatsTest`: `uri-reference` and `iri-reference` (the empty text is
  valid), `iri` (`ucschar`, `iprivate` in the query only), `uri-template` (literals, operators, prefix 1 to
  9999, explode), `json-pointer` (`~0`, `~1`, `#` allowed), `relative-json-pointer` (no leading zero, index
  manipulation, `#`); their corpora. **Expected red**: does not compile.
- [ ] T059 [US3] Add `URI_REFERENCE`, `IRI`, `IRI_REFERENCE`, `URI_TEMPLATE`, `JSON_POINTER`,
  `RELATIVE_JSON_POINTER` to `StringFormat`, and create
  `modules/core/src/main/java/re/neotamia/schema/internal/format/{Iris,UriTemplates,JsonPointers}.java`. **Done
  when**: `./gradlew :modules:core:test --tests '*Format*'`.
- [ ] T060 [US3] Write the golden files `formats-002` and the data sets
  `modules/core/src/test/resources/datasets/formats-002/{valid,invalid}/*.json`; add to `ReferenceVerdictTest`
  the table of exceptions of FR-050 of [plan.md](plan.md) ("Exceptions of FR-050"), each entry with its RFC rule
  and the data file it applies to, so that every other verdict is compared (SC-002). **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*Writer*'`.
- [ ] T061 [US3] Kotlin: one `string(format = …)` case per new value in `DslEquivalenceTest.kt`. **Done when**:
  `./gradlew :modules:kotlin:check`.
  **Commit (T055 to T061)**: `feat(core): check the URI, address, duration and pointer formats`.
- [ ] T062 Gate of phase 3b. **Done when**: the gate passes.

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

- [ ] T063 [P] [US3] Copy the UCD 15.0.0 files and the IANA table of the header, with
  `modules/core/src/test/resources/ucd/README.md` and `modules/core/src/test/resources/iana/README.md` (source URL,
  date, licence). If IANA publishes no table for 15.0.0, apply the fallback of the plan ("To verify when the
  phase starts") and say it in the README.
- [ ] T064 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/unicode/UnicodeTablesTest.java`
  (R16, R24): the tables generated from the UCD files equal the committed ones; spot checks of
  Default_Ignorable_Code_Point (RFC 5892 §2.3), case folding C, S and F (U+0130, U+00DF, Cherokee), Hangul
  syllable types L, V, T (§2.9), joining types D, L, R, T, virama; the JDK reports Unicode 15.0 (a code point
  assigned in 15.0 and not before is assigned, one of 15.1 is not). **Expected red**: does not compile.
- [ ] T065 [US3] Create the test-scope generator
  `modules/core/src/test/java/re/neotamia/schema/internal/unicode/UnicodeTablesGenerator.java` (writes the
  generated source or resource), the generated
  `modules/core/src/main/java/re/neotamia/schema/internal/unicode/UnicodeTables.java` (compact ranges; a resource
  read at class initialisation if its size slows Spotless, plan "Constitution Check") and
  `modules/core/src/main/java/re/neotamia/schema/internal/unicode/CaseFolding.java`, with `package-info.java`.
  **Done when**: `./gradlew :modules:core:test --tests '*UnicodeTables*'`.
- [ ] T066 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/format/PunycodeTest.java` (RFC 3492
  §7.1 samples both ways, an overflow, an invalid digit, a label that does not re-encode to itself).
  **Expected red**: does not compile.
- [ ] T067 [US3] Create `modules/core/src/main/java/re/neotamia/schema/internal/format/Punycode.java`. **Done
  when**: `./gradlew :modules:core:test --tests '*Punycode*'`.
- [ ] T068 [US3] Write `modules/core/src/test/java/re/neotamia/schema/internal/format/IdnTablesTest.java` (R16,
  R21): the RFC 5892 derived property of every code point assigned by the JDK equals the IANA table; the
  CONTEXTJ and CONTEXTO rules of RFC 5892 appendix A on the cases of the corpus (MIDDLE DOT, KERAIA, GERESH,
  KATAKANA MIDDLE DOT, Arabic-Indic digits, ZWJ and ZWNJ); the Bidi rule of RFC 5893. **Expected red**: does
  not compile.
- [ ] T069 [US3] Create `modules/core/src/main/java/re/neotamia/schema/internal/format/Idna.java` (derived
  property, contextual rules, Bidi rule, U-label and A-label validation of RFC 5891 §5.3, §5.4). **Done when**:
  `./gradlew :modules:core:test --tests '*IdnTables*'`.
- [ ] T070 [P] [US3] Copy the suite files `idn-hostname.json`, `idn-email.json` (both dialects) and write the
  RFC corpora `idn-hostname`, `idn-email`, `punycode`.
- [ ] T071 [US3] In `FormatsTest`: `idn-hostname` and `idn-email` corpora; the `xn--` cases of `hostname.json`
  restored (gap G4: remove the deferred list), `XN--` matched without case; `java.net.IDN` never used (a test
  that a label IDNA2003 accepts and IDNA2008 refuses, such as a symbol, is refused). **Expected red**: does not
  compile (`IDN_HOSTNAME`, `IDN_EMAIL` absent).
- [ ] T072 [US3] Add `IDN_HOSTNAME` and `IDN_EMAIL` to `StringFormat`, with the Javadoc of the documented gap of
  R16 (Unicode versions, no UTS #46 mapping), and the A-label decoding of `Hostnames` through `Punycode` and
  `Idna`. **Done when**: `./gradlew :modules:core:test --tests '*Format*'`.
- [ ] T073 [US3] Golden files `formats-idn`, data sets `datasets/formats-idn/`, their verdicts in
  `ReferenceVerdictTest` (the IDN entries of the FR-050 exception table if networknt differs, with their RFC
  rule) and one Kotlin case in `DslEquivalenceTest.kt`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' :modules:kotlin:check`.
  **Commit (T063 to T073)**: `feat(core): check internationalised host names and e-mail addresses`.
- [ ] T074 Gate of phase 3c. **Done when**: the gate passes.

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

- [ ] T075 [P] [US4] Write the golden files and data sets of this phase
  (`modules/core/src/test/resources/golden/…`, `modules/core/src/test/resources/datasets/{pattern-properties,property-names,contains,tuple-rest,union,untyped,verdict,enum-containers}/…`),
  with patterns inside the whitelist of spec 001 (gap G3).
- [ ] T076 [P] [US4] Copy the US4 suite excerpts of the header, with the README rows.
- [ ] T077 [US4] Write `modules/core/src/test/java/re/neotamia/schema/KeyShapesTest.java` (US4 sc. 1, 2; FR-004;
  data-model.md `ObjectSchema.patternProperties`, `ObjectSchema.propertyNames`, `MapSchema.propertyNames`;
  report-format `invalid-key-name`): `{"perm.fly": "yes"}` gives `wrong-type` at `$['perm.fly']`; a key matched
  by a property and a pattern gets both shapes; a closed object refuses a key matched by neither; key `World-1`
  gives `invalid-key-name` at `$`, found `"World-1"`, expected the `expected` of the key's first error; a key
  shape requiring a number refuses every key; a pattern given twice is refused. **Expected red**: does not
  compile.
- [ ] T078 [US4] Implement `patternProperty`, `propertyNames` on `ObjectSchema` and `MapSchema`,
  `Category.INVALID_KEY_NAME`, their check (key names in a silent frame, FR-052) and their writing. **Done
  when**: `./gradlew :modules:core:test --tests '*KeyShapes*'`.
- [ ] T079 [US4] Write `modules/core/src/test/java/re/neotamia/schema/ContainsTest.java` (US4 sc. 3; FR-005;
  data-model.md `ArraySchema.contains`, `ArraySchema.minContains`, `ArraySchema.maxContains`; report-format
  `contains`): no admin gives `contains`, expected `matching items >= 1`, found `0 matching items`; `maxContains`
  0; `minContains` 0 never fails on its minimum; `minContains`/`maxContains` without `contains` kept, written in
  2020-12, no effect; `minContains > maxContains` refused; counted items' anomalies reported, the others never;
  draft-07: `contains` alone written, `minContains(1)` written as plain `contains`, and in
  `DialectRefusalTest` the three refusals of the header. **Expected red**: does not compile.
- [ ] T080 [US4] Implement the `contains` keywords on `ArraySchema`, `Category.CONTAINS`, their check, their
  writing and the three refusals in `DialectCheck`. **Done when**:
  `./gradlew :modules:core:test --tests '*Contains*' --tests '*DialectRefusal*'`.
- [ ] T081 [US4] Write `modules/core/src/test/java/re/neotamia/schema/TupleRestTest.java` (US4 sc. 7; FR-005;
  data-model.md `TupleSchema.rest`, `TupleSchema.minItems`, `TupleSchema.maxItems`, `TupleSchema.unique`,
  `TupleSchema.contains`, `TupleSchema.minContains`, `TupleSchema.maxContains`):
  `["a", 1, true, "x"]` against text, integer then booleans gives `wrong-type` at `$[3]`; closed, open and typed
  rests; no prefix item with an open or typed rest; `minItems` below the prefix; a closed tuple with
  `minItems` above its prefix refused, one with a `maxItems` below its `minItems` refused, and
  `items: [a, b], additionalItems: false, maxItems: 2` accepted and written as is; `contains` on a tuple; a spec 001 tuple written and
  reported as before. **Expected red**: does not compile.
- [ ] T082 [US4] Implement `TupleSchema.Rest` and the new tuple fields, their check and their writing in both
  dialects. **Done when**: `./gradlew :modules:core:test --tests '*TupleRest*' --tests '*Writer*'`.
- [ ] T083 [US4] Write `modules/core/src/test/java/re/neotamia/schema/UnionSchemaTest.java` (US4 sc. 4, 5; FR-006;
  data-model.md `UnionSchema.members`, `UnionSchema.typed`; R3): a text of at most 16 characters or an integer
  of at least 0, with `-1` and a 20-character text, gives each its own type's anomaly; another type gives
  `wrong-type` expected `text or integer`; `untyped(number().minimum(5))` lets `"abc"` pass and gives
  `out-of-range` for `3`; the rules of R3 (one member per type, member without metadata, untyped without
  `IntegerSchema`, `nullable` written last); a default must conform to one type; merged writing in the keyword
  order. **Expected red**: does not compile.
- [ ] T084 [US4] Create `modules/core/src/main/java/re/neotamia/schema/UnionSchema.java` (and its builder), add it
  to the permits, `Schemas.union`, `Schemas.untyped`, its writing and its check; its members as in-place edges.
  **Done when**: `./gradlew :modules:core:test --tests '*UnionSchema*'`.
  **Commit (T077 to T084)**: `feat(core)!: shape keys, contained items, tuple rests and unions of types` with
  the footer `BREAKING CHANGE: Schema permits UnionSchema.`
- [ ] T085 [US4] Write `modules/core/src/test/java/re/neotamia/schema/VerdictSchemaTest.java` (FR-006, FR-053;
  data-model.md `VerdictSchema.accepts`; report-format "Forbidden value"): `accept()` and `reject()` at every
  place a shape is, written `true`/`false`; `reject()` gives `forbidden-value`, `null` included, except
  `unknown-key` for additional properties and dictionary values, and `invalid-size` for a tuple rest;
  `accept()` still reports a value outside the model; nothing can be set on them. **Expected red**: does not
  compile.
- [ ] T086 [US4] Create `modules/core/src/main/java/re/neotamia/schema/VerdictSchema.java`, add it to the permits,
  `Schemas.accept`, `Schemas.reject`, `Category.FORBIDDEN_VALUE`, its writing and its check. **Done when**:
  `./gradlew :modules:core:test --tests '*VerdictSchema*'`.
  **Commit (T085, T086)**: `feat(core)!: add the true and false schemas` with the footer
  `BREAKING CHANGE: Schema permits VerdictSchema.`
- [ ] T087 [US4] Write `modules/core/src/test/java/re/neotamia/schema/AnnotationsTest.java` (FR-008;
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
- [ ] T088 [US4] Add the annotations to `Metadata` and `SchemaBuilder`, their writing, and lift the scalar-only
  rule of `EnumSchema`. **Done when**: `./gradlew :modules:core:test --tests '*Annotations*' --tests '*SchemaConstructionRules*'`.
- [ ] T089 [US4] Verdicts, conformance and suite cases of this phase (SC-001, SC-002). **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*'`.
- [ ] T090 [US4] Kotlin: cases of T075 in `DslEquivalenceTest.kt`, then `ArrayScope`, `TupleScope`, `MapScope`
  (new file `modules/kotlin/src/main/kotlin/re/neotamia/schema/kotlin/Scopes.kt`), `patternProperty`,
  `propertyNames` on `ObjectScope`, the annotations on `MetaScope`, `union`, `untyped`, `accept`, `reject` on
  `ShapeFactory` (contract kotlin-dsl). **Expected red**: does not compile. **Done when**:
  `./gradlew :modules:kotlin:check`.
  **Commit (T087 to T090)**: `feat(core): carry annotations and enumerations of any value`.
- [ ] T091 Gate of phase 4. **Done when**: the gate passes.

---

## Phase 5 (PR `feat/002-5`): User Story 5 - The full syntax of patterns (Priority: P2)

**Goal**: every ECMA-262 pattern the platform can express translated with the ECMA-262 meaning, the rest refused
by name and position, the whitelist of spec 001 replaced without changing any pattern it accepted (FR-030,
FR-031).

**Independent test**: [quickstart.md](quickstart.md) row "US5".

**Deep trees**: an `EcmaNode` nests as deep as its pattern, and the `equals`, `hashCode` and `toString` of a
record recurse over their components, so they overflow on a tree that a pattern of a hundred thousand groups
builds. The translator (T098) walks the tree iteratively, and never calls one of them on a deep tree.

**Golden files added**: `patterns-ecma` (both dialects; the patterns written as declared). **Corpora added**:
`ucd/15.0.0/{PropList,DerivedBinaryProperties,DerivedNormalizationProps,emoji-data,Scripts,ScriptExtensions,DerivedGeneralCategory}.txt`;
`patterns/corpus.json` (patterns × texts, the differences of 001-R8 included); suite `pattern.json` (both
dialects); `patternProperties.json` (phase 4, below in the stack) and `optional/ecmascript-regex.json` (spec 001)
are already present. **Draft-07
refusals added**: none.

- [ ] T092 [P] [US5] Copy the UCD files and the suite `pattern.json` of the header; write `modules/core/src/test/resources/patterns/corpus.json`
  (every translated row of contract patterns with texts on both sides of each difference: `\s` and U+00A0,
  U+FEFF; `.` and U+0085; `[^]`; `\b` before a combining mark; `$` before a trailing `\n`; backreferences to
  groups that did not participate; `(?i:…)` with U+0130, U+0131, U+017F, U+212A, and `\P{Lu}` against
  `[^\p{Lu}]` on `"A"`; the unbounded lookbehinds `(?<=a+)b`, `(?<=a*)b`, `(?<=a{2,})b`).
- [ ] T093 [P] [US5] Copy `modules/core/src/main/java/re/neotamia/schema/internal/Patterns.java`, as it is before
  this phase, to `modules/core/src/test/java/re/neotamia/schema/testing/LegacyPatterns.java` (renamed, R19).
- [ ] T094 [US5] Extend `UnicodeTablesTest` (R18, R21): the Script_Extensions and binary property tables equal
  what the generator builds from the UCD files; the JDK's General_Category and Script agree with
  `DerivedGeneralCategory.txt` and `Scripts.txt` on every code point; `Hex_Digit` excludes U+0660.
  **Expected red**: the tables are absent.
- [ ] T095 [US5] Extend `UnicodeTablesGenerator` and `UnicodeTables` with those tables. **Done when**:
  `./gradlew :modules:core:test --tests '*UnicodeTables*'`.
- [ ] T096 [US5] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/EcmaPatternsTest.java` (US5
  sc. 1 to 4; contract patterns "Inventory"): each "kept" and "translated" row with its example
  (`(?<year>\d{4})-\k<year>`, `\p{Script=Greek}+` on Greek and Latin, `\s`, `.`, `[^]`, `[]`, `\cX`, `\v`,
  `(?i:…)` with a negated class closed before negation and a complemented escape complemented before closure
  (`/[^\p{Lu}]/iu` refuses `"A"`, `/\P{Lu}/iu` accepts it), `\W` losing U+017F and U+212A, `(?<=a+)b`,
  `(?<=a*)b` and `(?<=a{2,})b` kept with the ECMA-262 matches, a backreference written outside a negative
  lookaround as the empty text); each "refused" row refused with its construct and index (`(?<=(?:ab)+)c`, `(?<=\d+\.\d+)x`, `(?<=a+b+)c`, `(?<=\s*,\s*)a`, `(?<!a+b+)c`, `(?<=a+b|c)d`, `(?<=foo\d+|bar\d+)z`, `(?<=a+b?b?b?)c`, `(?<=\d+\.?\d{0,2})x`, and the deliberately refused `(?<=a+|b+)c`; kept: `(?<=a+)b`, `(?<=x\d+)y`, `(?<=(?:a+))b`, `(?<=a+(?:b|c))d`,
  `/^(?:(?=(a))b|a)\1$/`, a backreference inside its own lookaround `/(?=(?:(a)|b)\1c)..Z/`, a backreference
  under `i`, into a repeated group, inside a lookbehind, `{2147483648}`). **Expected red**: the new constructs are refused by the whitelist.
- [ ] T097 [US5] Rewrite the cases of `modules/core/src/test/java/re/neotamia/schema/internal/PatternsTest.java`
  that expected the refusal of a construct now translated (`\1`, `\k<…>`, `\p{L}`, `[]`, `[^]`, `\cX`,
  `(?i:…)`, `\0`) into acceptance cases (R19; refusals, never written outputs or reports, so SC-007 is
  untouched). **Expected red**: the rewritten cases fail against the whitelist.
- [ ] T098 [US5] Create `modules/core/src/main/java/re/neotamia/schema/internal/regex/JavaTranslator.java` and make
  `Patterns.compile(pattern, location)` parse with `EcmaParser` and translate (R19: same entry point).
  **Done when**: `./gradlew :modules:core:test --tests '*EcmaPatterns*' --tests '*PatternsTest*'` and the whole suite.
- [ ] T099 [US5] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/LegacyPatternsDifferentialTest.java`
  (SC-005, US5 sc. 5): every pattern of the spec 001 tests and a generated corpus of whitelisted patterns
  compile with both translators and give the same `find()` on the texts of `corpus.json`. **Done when**:
  `./gradlew :modules:core:test --tests '*LegacyPatternsDifferential*'`.
- [ ] T100 [US5] Write `modules/core/src/test/java/re/neotamia/schema/internal/regex/EcmaDifferentialTest.java`
  (SC-005, R21): every accepted pattern of `corpus.json`, of `optional/ecmascript-regex.json` and of
  `pattern.json` matches like `GraalJs.find` on every text whose code points have the same properties in UCD
  15.0.0 and in GraalJS; every refused one names a construct of the refused table. **Done when**:
  `./gradlew :modules:core:test --tests '*EcmaDifferential*'`.
- [ ] T101 [US5] Golden files `patterns-ecma`, data sets `datasets/patterns-ecma/` (with `\s`, `.` and the
  property escapes, now comparable with networknt in both dialects thanks to T047), their verdicts, and one
  Kotlin case. **Done when**: `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' :modules:kotlin:check`.
  **Commit (T092 to T101)**: `feat(core): translate the full ECMA-262 pattern syntax`.
- [ ] T102 Gate of phase 5. **Done when**: the gate passes.

---

## Phase 6a (PR `feat/002-6a`): User Story 6 - Identity: embedded documents and anchors (Priority: P3)

**Goal**: resources as embedded documents, anchors, references by definition, anchor or document `$id` (FR-007,
FR-009, R4).

**Independent test**: `./gradlew :modules:core:test --tests '*EmbeddedDocument*' --tests '*Anchors*'`.

**Golden files added**: `embedded-document`, `anchors`, `references-by-id` (both dialects). **Corpora added**:
suite `anchor.json`, `defs.json` (2020-12), `ref.json` already present, `id.json` (both, where the tag has
them). **Draft-07 refusals added**: a shape that carries both a document `$id` and an anchor.

- [ ] T103 [P] [US6] Golden files, data sets `datasets/{embedded-document,anchors}/` and suite excerpts of the
  header.
- [ ] T104 [US6] Write `modules/core/src/test/java/re/neotamia/schema/EmbeddedDocumentTest.java` (data-model.md
  `SchemaDocument.embedded` and rules 1, 4; contract json-schema-output "Embedded documents and references"):
  `embed` requires an `$id`; written as one definition object (`$id` first, own definitions last, no `$schema`);
  a reference resolves in the document it is written in; a reference to an embedded document is written as its
  `$id`; a reference leaving an embedded document needs an absolute root `$id` (refused with its location
  otherwise) and is written absolute; two documents with the same resolved `$id` refused; extraction plans each
  document on its own; `resolve(RefSchema)` per document. **Expected red**: does not compile.
- [ ] T105 [US6] Implement `SchemaDocument.Builder.embed`, `SchemaDocument.embedded()`, the resources in
  `ModelGraph`, `DefinitionPlanner` per document, and the written forms in `TreeWriter`. **Done when**:
  `./gradlew :modules:core:test --tests '*EmbeddedDocument*' --tests '*Definitions*'`.
- [ ] T106 [US6] Write `modules/core/src/test/java/re/neotamia/schema/AnchorsTest.java` (US6 sc. 2; R4; data-model.md
  `Schema.anchor`, `RefSchema.target`, `Reference` table rows `DEFINITION`, `ANCHOR`, `DOCUMENT`): an anchor only on a root or a
  definition shape, its syntax, a static name once per document; `refAnchor` resolves to the anchored shape;
  `Reference.definition(id, name)` and `Reference.document(id)`; draft-07 writes `$id: "#name"` and wraps a
  reference that carries an anchor in `allOf`; `DialectRefusalTest` gains the `$id`-and-anchor refusal; written
  forms of the reference table. **Expected red**: does not compile.
- [ ] T107 [US6] Create `modules/core/src/main/java/re/neotamia/schema/Reference.java`, add `RefSchema.target()`,
  `Schemas.ref(Reference)`, `Schemas.refAnchor`, `anchor(...)` on `SchemaBuilder` and `Schema.anchor()`, their
  resolution, their writing and the refusal in `DialectCheck`. **Done when**:
  `./gradlew :modules:core:test --tests '*Anchors*' --tests '*DialectRefusal*'`.
- [ ] T108 [US6] Verdicts, conformance, suite cases; Kotlin: `embed` on `DocumentScope`, `anchor` on `MetaScope`,
  `refAnchor(anchor)`, `refAnchor(document, anchor)`, `ref(document, name)`, `refDocument` (test first in `DslEquivalenceTest.kt`). **Done when**:
  `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*' :modules:kotlin:check`.
  **Commit (T103 to T108)**: `feat(core): embed documents and resolve anchors`.
- [ ] T109 Gate of phase 6a. **Done when**: the gate passes.

---

## Phase 6b (PR `feat/002-6b`): User Story 6 - Unevaluated properties and items (Priority: P3)

**Goal**: annotation collection and `unevaluatedProperties`/`unevaluatedItems` (FR-007, R10).

**Independent test**: `./gradlew :modules:core:test --tests '*Unevaluated*'`.

**Golden files added**: `unevaluated` (2020-12 only). **Corpora added**: suite `unevaluatedProperties.json`,
`unevaluatedItems.json` (2020-12). **Draft-07 refusals added**: `unevaluatedProperties`, `unevaluatedItems`.

- [ ] T110 [P] [US6] Golden file, data sets `datasets/unevaluated/` and suite excerpts of the header.
- [ ] T111 [US6] Write `modules/core/src/test/java/re/neotamia/schema/validate/UnevaluatedTest.java` (US6 sc. 1;
  R10, R12; data-model.md `ObjectSchema.unevaluatedProperties`, `ArraySchema.unevaluatedItems`,
  `TupleSchema.unevaluatedItems`): `allOf` of two shapes closed by `unevaluatedProperties: false` gives
  `unknown-key` for a key no succeeding part evaluates, and none for keys of properties, patterns of keys,
  additional properties, a passing alternative or a passing `if`; `expected` lists the declared names;
  `unevaluatedItems: false` gives `forbidden-value` per item; prefix, rest and `contains` evaluate items; a
  mistyped key inside a failing `allOf` member is not also reported unknown (the simplification of R10); a
  container cached clean without annotations is not reused where annotations are needed; draft-07 refusals in
  `DialectRefusalTest`. **Expected red**: does not compile.
- [ ] T112 [US6] Implement annotation collection in `Frame` (on demand, flag carried by the check), the cache key
  with the annotation flag in `Traversal`, the two keywords on `ObjectSchema`, `ArraySchema` and `TupleSchema`,
  their writing and refusals. **Done when**: `./gradlew :modules:core:test --tests '*Unevaluated*' --tests '*DialectRefusal*'`
  and `./gradlew :modules:core:performanceTest`.
- [ ] T113 [US6] Verdicts, conformance, suite cases; Kotlin `unevaluatedProperties`, `unevaluatedItems` (test
  first). **Done when**: `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*' :modules:kotlin:check`.
  **Commit (T110 to T113)**: `feat(core): close objects and lists over what no part evaluated`.
- [ ] T114 Gate of phase 6b. **Done when**: the gate passes.

---

## Phase 6c (PR `feat/002-6c`): User Story 6 - Dynamic references (Priority: P3)

**Goal**: dynamic anchors and references, to the current or another document, along the dynamic scope (FR-007,
FR-009, R11). Based on phase 6b: T118 holds every construct draft-07 cannot express (`unevaluated*` of 6b, the
`contains` bounds of 4), and the "strict-tree" case of `dynamicRef.json` uses `unevaluatedProperties: false`.

**Independent test**: `./gradlew :modules:core:test --tests '*DynamicScope*' --tests '*DialectRefusal*'`.

**Golden files added**: `dynamic-references` (2020-12 only). **Corpora added**: suite `dynamicRef.json`
(2020-12). **Draft-07 refusals added**: a dynamic anchor, a dynamic reference.

- [ ] T115 [P] [US6] Golden file, data sets `datasets/dynamic-references/` and the suite excerpt of the header.
- [ ] T116 [US6] Write `modules/core/src/test/java/re/neotamia/schema/validate/DynamicScopeTest.java` (R11;
  data-model.md `Schema.dynamicAnchor`, `Reference` row `DYNAMIC`; FR-009): the extensible tree resolves through
  the scope; a dynamic reference to another document (`"extended#meta"`, `"inner_scope#thingy"` cases of the
  suite); a target without a dynamic anchor acts as a static reference and is not refused; a dynamic reference
  resolving to nothing is refused; the in-place cycle check counts dynamic edges; a shape below a dynamic
  reference is not cached; draft-07 refusals in `DialectRefusalTest`. **Expected red**: does not compile.
- [ ] T117 [US6] Implement `Reference.dynamic` (both forms), `Schemas.dynamicRef` (both forms),
  `dynamicAnchor(...)`, the scope in `Traversal`, the resolutions in `Prepared`, the writing and the refusals.
  **Done when**: `./gradlew :modules:core:test --tests '*DynamicScope*' --tests '*DialectRefusal*'`.
- [ ] T118 [US6] Complete `DialectRefusalTest` for SC-006 (US6 sc. 3): one model holding every construct
  draft-07 cannot express gives one `DialectException` listing all of them, in writing order, and nothing is
  written; the same model writes in 2020-12. **Done when**: `./gradlew :modules:core:test --tests '*DialectRefusal*'`.
- [ ] T119 [US6] Verdicts, conformance, suite cases; Kotlin `dynamicRef(anchor)`, `dynamicRef(document, anchor)`, `dynamicAnchor`
  (test first). **Done when**: `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*MetaSchema*' --tests '*SuiteCase*' :modules:kotlin:check`.
  **Commit (T115 to T119)**: `feat(core): resolve dynamic references along the dynamic scope`.
- [ ] T120 Gate of phase 6c. **Done when**: the gate passes.

**Checkpoint**: every construct of the two dialects expressible, written and validated.

---

## Phase 7 (PR `feat/002-7`): Polish & cross-cutting concerns

- [ ] T121 [P] Update `README.md`: the new constructs with one Java and one Kotlin example (the plugin actions of
  contract json-schema-output "Example"), the format list and the IDN note of R16, the annotation mode, the
  `!` of the sealed hierarchy; extend `modules/core/src/test/java/re/neotamia/schema/ReadmeExampleTest.java` and
  `modules/kotlin/src/test/kotlin/re/neotamia/schema/kotlin/ReadmeExampleTest.kt` so the new blocks are the code
  they run, with golden files `readme-actions.{draft-07,2020-12}.json`. **Done when**:
  `./gradlew :modules:core:test --tests '*ReadmeExampleTest*' :modules:kotlin:test --tests '*ReadmeExampleTest*'`.
- [ ] T122 [P] Update `AGENTS.md`: GraalJS as a test dependency of the core, the `regex`, `format` and `unicode`
  sub-packages of `internal`, the UCD generator and how to regenerate the tables.
  **Done when**: `grep -q 'GraalJS' AGENTS.md && grep -q 'UnicodeTablesGenerator' AGENTS.md`.
- [ ] T123 Check the breaking commits (gap G1): `git log --format='%s%n%b' spec/002-json-schema-coverage..HEAD`
  shows `feat(core)!:` with a `BREAKING CHANGE:` footer for `ConstSchema`, `UnionSchema`, `VerdictSchema`, the
  release notes release-please builds from them. **Done when**: the three footers are found.
- [ ] T124 Run [quickstart.md](quickstart.md) end to end and tick the FR and SC coverage table below against the
  test names that exist. **Done when**: every command exits with code 0 and every row of the table names an
  existing test.
- [ ] T125 Final gate, and the open points of [plan.md](plan.md) for the parent thread (NTConfig roadmap note,
  outside this repository). **Done when**: the gate passes.
  **Commit (T121 to T125)**: `docs: describe the full JSON Schema coverage`.

---

## Requirement coverage

| Requirement | Tasks |
|---|---|
| FR-001 | T011, T012 |
| FR-002 | T013 to T016 |
| FR-003 | T024, T025, T030, T032, T037, T038 |
| FR-004 | T077, T078 |
| FR-005 | T079 to T082 |
| FR-006 | T026, T027, T083 to T086 |
| FR-007 | T104 to T107, T111, T112, T116, T117 |
| FR-008 | T087, T088 |
| FR-009 | T011 (forbidden required key), T015 (property counts), T037 (cycles), T079 (contains bounds), T096 (patterns), T104, T106 (references, anchors), T116 (dynamic references) |
| FR-020 | T051, T052, T056 to T059, T068 to T072 |
| FR-021 | T060 |
| FR-022 | T051, T052 |
| FR-030 | T096, T098, T100 |
| FR-031 | T096 to T099 |
| FR-040 | T013 (dependencies), T081 (tuple and rest), T104 (definitions), T106 (anchors), T035 (reference with neighbours) |
| FR-041 | T006, T007, T079, T106, T111, T116, T118 |
| FR-042 | T017, T018, T035, T036, every MetaSchema task |
| FR-050 | T019, T040, T047, T060, T073, T089, T101, T108, T113, T119 |
| FR-051 | T030, T032 |
| FR-052 | T004, T030, T078 |
| FR-053 | T030, T077, T079, T085 |
| FR-054 | T028, T029 |
| FR-055 | T012, T029, T078, T080, T086 |
| FR-056 | T004, T030, T037, T039 |
| FR-057 | T033, T034 |
| FR-060 | T020, T041, T053, T061, T073, T090, T101, T108, T113, T119 |
| FR-061 | T043, every gate |
| SC-001 | T019, T040, T060, T073, T089, T101, T108, T113, T119 |
| SC-002 | T019, T040, T047, T060, T073, T089, T101, T108, T113, T119 |
| SC-003 | T031 |
| SC-004 | T055 to T059, T063 to T072 |
| SC-005 | T099, T100 |
| SC-006 | T118 |
| SC-007 | T001, T003, T017, every gate |
| SC-008 | T039 |
| SC-009 | T020, T041, T053, T061, T073, T090, T101, T108, T113, T119 |
| SC-010 | T043, every gate |
| SC-011 | T033 |

---

## Dependencies & Execution Order

### Phases

One linear stack, in this order; each phase is based on the previous one and merged in this order.

| Phase (PR) | Tasks | Based on | Uses from below in the stack |
|---|---|---|---|
| 1 | T001 to T021 | `spec/002-json-schema-coverage` | - |
| 2 | T022 to T042 | `feat/002-1` | frames, `ModelGraph`, refusal framework |
| 3a | T043 to T054 | `feat/002-2` | refusal framework, `Traversal` of 2 |
| 3b | T055 to T062 | `feat/002-3a` | harness of 3a |
| 3c | T063 to T074 | `feat/002-3b` | `Hostnames` of 3b |
| 4 | T075 to T091 | `feat/002-3c` | logic and frames of 2 |
| 5 | T092 to T102 | `feat/002-4` | parser of 3a, generator of 3c, `patternProperties` of 4 |
| 6a | T103 to T109 | `feat/002-5` | logic of 2 |
| 6b | T110 to T114 | `feat/002-6a` | logic of 2, tuple and `contains` of 4 |
| 6c | T115 to T120 | `feat/002-6b` | anchors of 6a, `unevaluated*` of 6b, `contains` bounds of 4 |
| 7 | T121 to T125 | `feat/002-6c` | everything |

### Within each phase

Resources and golden files (`[P]`) first, then strict test → implementation pairs in number order (one test
source set per module), then verdicts and suite cases, then Kotlin, then the gate. A commit never lands on a
red state.

### Parallel opportunities

The stack is linear, so the phases follow each other; within a phase, the `[P]` resource tasks (T008, T010,
T022, T023, T048, T055, T063, T070, T075, T076, T092, T093, T103, T110, T115, T121, T122) run while the code
tasks before them proceed, and must be finished before the first test that reads them.

## Parallel Example: one phase

```text
Agent A (code, in number order) : T024 → T025 → … → T042
Agent B (resources)             : T022, T023 (before T024, which reads them)
```

## Implementation Strategy

### MVP first (phase 1, User Story 1 only)

1. Phase 1: frames, refusal framework, required keys and dependencies. Stop on the gate: the most common
   assertion of real schemas, with spec 001 unchanged.

### Incremental delivery

1. Phases 1 and 2 give the two P1 stories of the model (required keys, logic): the first delivery useful to the
   Minecraft plugins (forms chosen by a `type` key).
2. Phases 3a to 3c complete the third P1 story (formats).
3. Phases 4 and 5 (P2), then 6a to 6c (P3), then 7.
4. Each phase ends on a green, committed state, mergeable as its own PR.

## Notes

- Review: at each gate, re-read the diff of the phase against the cited contracts, and check that every
  "Expected red" was observed.
- **Accepted exception to constitution V**: `CompositionPerformanceTest` (T039) is written after the code it
  measures (T032, T034). It adds no behaviour, it measures one (SC-008), so there is no red state to observe
  before an implementation; it fails the phase if the threshold is missed.
- `CompositionPerformanceTest` and the spec 001 performance tests measure a time outside JaCoCo: on a slow CI a
  threshold may be exceeded without a regression. Do not relax a threshold without a decision; report it.
- A divergence with networknt that is not in the FR-050 exception table of the plan is a bug, never a new
  exception, unless the reference grammar of the format says NTSchema is right: then the table of the plan and
  of `ReferenceVerdictTest` gain the entry with its RFC rule, in the same commit.
