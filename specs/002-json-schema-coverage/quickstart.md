# Quickstart: verify the feature end to end

Verification guide, not implementation. It extends [the quickstart of spec 001](../001-schema-model-validation/quickstart.md),
whose checks all keep running unchanged: they are the guard of SC-007. The test classes named below are the
ones the plan creates; `/speckit-tasks` may split them further, keeping these names as the entry points.

## Prerequisites

- Any JDK to start Gradle; JDK 21 is provisioned by the toolchain (Unicode 15.0, research.md R24).
- No network access during the tests: the meta-schemas, the excerpts of the JSON-Schema-Test-Suite (tag
  `Test-JSON-Schema-Acceptance-1.041`), the RFC corpora, the UCD 15.0.0 files and the IANA IDNA table are in
  `modules/core/src/test/resources/`.
- GraalJS runs in interpreter mode on the stock JDK, with `js.ecmascript-version=2025`; its "interpreter
  only" warning is turned off by the test task (`polyglot.engine.WarnInterpreterOnly=false`). networknt gets
  the test-only `UnicodeRegularExpressionFactory`, which compiles every pattern with the `u` flag in both
  dialects.

## 1. Build and integrity

```bash
./gradlew spotlessApply
./gradlew build                        # compile, Spotless, rewriteDryRun, tests, Javadoc, verifyNoRuntimeDependencies
./gradlew :modules:core:dependencies --configuration runtimeClasspath
./gradlew :modules:core:performanceTest
```

Expected: green build; the runtime classpath of the core is still empty (SC-010), GraalJS and networknt appear
only in `testRuntimeClasspath`; the POM of `ntschema-core` still has no `<dependencies>` block.

## 2. Scenarios per user story

| Story | Command | What is checked |
|---|---|---|
| SC-007 guard | `./gradlew :modules:core:test --tests '*Writer*' --tests '*Validator*' --tests '*Dialect*' --tests '*Definitions*'` | every golden and every report of spec 001 unchanged, byte for byte |
| US1 required, dependencies | `./gradlew :modules:core:test --tests '*RequiredKeys*' --tests '*Dependencies*'` | `{"host": "a"}` with `host`, `port` required → one `missing-key` at `$`, expected `port`; no required key → empty object passes; `ssl` without `certificate` → `missing-key` expected `certificate (required by ssl)`; dependent shape anomalies at their paths; property counts → `invalid-size`; `dependencies` in draft-07, `dependentRequired`/`dependentSchemas` in 2020-12; present `null` → `missing-value`, never `missing-key`; a required key a closed object forbids is refused at build |
| US2 logic | `./gradlew :modules:core:test --tests '*Composition*' --tests '*KeySelection*' --tests '*AlternativeReport*'` | `42` against text-or-object → one `no-alternative-matches` holding each alternative's own report (SC-003); `oneOf` matched twice → `several-alternatives-match` naming both; `allOf` breaking two shapes → their anomalies at their paths, in data order, duplicates once; `not` matched → `forbidden-shape`; `if type = "sound"` → only the applying branch reported; `25565.0` matches an integer alternative; ten actions selected by `type`: `volum` typo → only the `sound` alternative, `sond` → one `not-in-enum` on `type`, no `type` → one `missing-key` (SC-011); nested logic through recursive references terminates with full paths; `A = allOf(ref B)`, `B = anyOf(ref A)` refused at build |
| US2 FR-042 | `./gradlew :modules:core:test --tests '*ReferenceForms*'` | the three compositions of research.md R8 write the text of the spec 001 reference form, in both dialects |
| US3 formats | `./gradlew :modules:core:test --tests '*Format*' --tests '*IdnTables*' --tests '*UnicodeTables*'` | corpora of [formats.md](contracts/formats.md) (SC-004): `256.1.1.1`, `01.1.1.1` refused, `192.168.0.1` accepted; a 64-octet label refused, `example.` refused, an `XN--` label decoded; `PT1H30M` accepted, `1h30`, `P1Y2D` and `PT1H2S` refused; an invalid ECMA-262 text refused by `regex`; `checkFormats(false)` → no anomaly; `duration`/`uuid` written as is in draft-07 and checked; the derived IDNA property of every code point equals the IANA 15.0.0 table; the committed Unicode tables equal what the generator builds from UCD 15.0.0 |
| US4 keys, items, values | `./gradlew :modules:core:test --tests '*KeyShapes*' --tests '*Contains*' --tests '*TupleRest*' --tests '*UnionSchema*' --tests '*VerdictSchema*' --tests '*Annotations*' --tests '*ConstSchema*'` | `{"perm.fly": "yes"}` → `wrong-type` at `$['perm.fly']`; key `World-1` → `invalid-key-name` at `$`, found `"World-1"`; no admin → `contains`, expected `matching items >= 1`, found `0 matching items`; text ≤ 16 or integer ≥ 0 with `-1` and a 20-character text → each its own type's anomaly; `untyped(number().minimum(5))`: `"abc"` passes, `3` → `out-of-range`; `constant("v2")` with `"v3"` → `not-in-enum` expected `"v2"`; tuple of text, integer then booleans with `["a", 1, true, "x"]` → `wrong-type` at `$[3]`; `true`/`false` everywhere a shape is; annotations written and never checked |
| US5 patterns | `./gradlew :modules:core:test --tests '*EcmaPatterns*' --tests '*LegacyPatternsDifferential*' --tests '*EcmaDifferential*'` | `(?<year>\d{4})-\k<year>` accepted with ECMA-262 matches; `\p{Script=Greek}+` matches Greek and not Latin; `\s` and U+00A0/U+FEFF, `.` and U+0085, `[^]` give the ECMA-262 verdicts; each refused construct of [patterns.md](contracts/patterns.md) refused with its name and index; every pattern of spec 001 keeps its matches (SC-005, against `LegacyPatterns`); every accepted corpus pattern matches like GraalJS on the text corpus |
| US6 identity | `./gradlew :modules:core:test --tests '*Unevaluated*' --tests '*DynamicScope*' --tests '*EmbeddedDocument*' --tests '*DialectRefusal*'` | `allOf` of two shapes closed by `unevaluatedProperties: false` → `unknown-key` for a key no succeeding part evaluates, none for keys of properties, patterns, additional properties, a passing alternative, a passing `if`; a reference to an anchor resolves; the extensible tree of the suite resolves `$dynamicRef` through the scope; every construct draft-07 cannot express → `DialectException` naming each, nothing written (SC-006); a dynamic reference to another document (`"extended#meta"`) resolves |
| Verdicts | `./gradlew :modules:core:test --tests '*ReferenceVerdict*' --tests '*SuiteCase*'` | every data set of every new construct: NTSchema `isSuccess()` equals networknt (Unicode-mode GraalJS regex, format assertion on) on the written schema, both dialects (SC-002); every curated suite case agrees four ways (the ignored `then`/`else` without `if` and `minContains`/`maxContains` without `contains` included) (suite expectation, networknt on the suite schema, networknt on the written schema, NTSchema) |
| Conformance | `./gradlew :modules:core:test --tests '*MetaSchema*'` | every new golden and every generated schema valid against its meta-schema (SC-001) |
| SC-008 | `./gradlew :modules:core:performanceTest` | 10,000 values each checked by a `oneOf` of three, < 300 ms, median of 5 after warm-up, on conforming and on failing data; the spec 001 classes (SC-006) still < 100 ms |
| US2-US6 Kotlin | `./gradlew :modules:kotlin:check` (its `test` and the ABI check task of the Kotlin Gradle plugin, whatever name the pinned plugin version gives it) | the DSL writes the same text as the Java API for every new golden (SC-009); the public ABI of spec 001 is unchanged |

## 3. Manual try in VS Code (optional)

1. Write the schema of the example of [json-schema-output.md](contracts/json-schema-output.md#example-2020-12-a-plugin-action-chosen-by-its-type)
   into `actions.schema.json`.
2. Create `actions.json` holding `[{"type": "sound", "volum": 2}]` with `"$schema": "./actions.schema.json"` at
   a place the editor reads it (or the YAML extension's modeline): the editor underlines `volum`, and offers
   `volume` once `type` is `"sound"`.
3. Run the Java example of [java-api.md](contracts/java-api.md#usage-example-non-normative): its report holds
   the same two anomalies under the `sound` alternative.

## 4. What makes the verification fail

- A golden or a report of spec 001 changes (SC-007).
- A dependency appears in the runtime classpath or the POM of the core (SC-010).
- A written schema is refused by its meta-schema, or a draft-07 write drops a construct instead of throwing.
- A verdict differs from networknt outside the exceptions of FR-050 (a 2020-12-only format written in
  draft-07; a format case where networknt is looser than or differs from the RFC, listed in
  `ReferenceVerdictTest` with its RFC rule; the index manipulation of `relative-json-pointer` in draft-07).
- A held alternative differs from the validation of the value against that alternative alone (SC-003).
- A pattern accepted by spec 001 changes its matches, or an accepted pattern matches differently from GraalJS.
- An exception escapes `Validator.validate`, or a validation of recursive or cyclic data does not terminate.
