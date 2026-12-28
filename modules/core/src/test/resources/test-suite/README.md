# JSON-Schema-Test-Suite excerpts (test resources)

Excerpts of the official test suite, copied **verbatim** as the arbiter of the format checks (research.md
R7) and of the semantics of patterns (research.md R8) of spec 001, and of the curated cases of spec 002
(`SuiteCatalog`, `SuiteCaseTest`, research.md R21 of spec 002).

- Repository: <https://github.com/json-schema-org/JSON-Schema-Test-Suite>
- Tag: `Test-JSON-Schema-Acceptance-1.041` (annotated tag object `5bef592…`)
- Commit: `245a45abc90190c0bff04d97e6d2b541b4bb9f12` (gap E5: the `main` branch has since been reorganized,
  so the tag is pinned)
- Copied on 2026-12-14; the keyword files of spec 002 (phase 1 onwards: `required`, `dependencies`,
  `dependentRequired`, `dependentSchemas`, `minProperties`, `maxProperties`) on 2026-12-25, those of phase 2 (`allOf`,
  `anyOf`, `oneOf`, `not`, `if-then-else`, `const`, `enum`, `ref`, `infinite-loop-detection`) on 2026-12-25 too, and the
  `regex` format of phase 3a on 2026-12-27, from the same commit.

| File | Original path in the repository |
|---|---|
| `draft7/optional/format/date.json` | `tests/draft7/optional/format/date.json` |
| `draft7/optional/format/time.json` | `tests/draft7/optional/format/time.json` |
| `draft7/optional/format/date-time.json` | `tests/draft7/optional/format/date-time.json` |
| `draft7/optional/format/uri.json` | `tests/draft7/optional/format/uri.json` |
| `draft7/optional/format/email.json` | `tests/draft7/optional/format/email.json` |
| `draft7/optional/ecmascript-regex.json` | `tests/draft7/optional/ecmascript-regex.json` |
| `draft2020-12/optional/format/date.json` | `tests/draft2020-12/optional/format/date.json` |
| `draft2020-12/optional/format/time.json` | `tests/draft2020-12/optional/format/time.json` |
| `draft2020-12/optional/format/date-time.json` | `tests/draft2020-12/optional/format/date-time.json` |
| `draft2020-12/optional/format/uri.json` | `tests/draft2020-12/optional/format/uri.json` |
| `draft2020-12/optional/format/email.json` | `tests/draft2020-12/optional/format/email.json` |
| `draft2020-12/optional/format/uuid.json` | `tests/draft2020-12/optional/format/uuid.json` |
| `draft2020-12/optional/ecmascript-regex.json` | `tests/draft2020-12/optional/ecmascript-regex.json` |
| `draft7/optional/format/regex.json` | `tests/draft7/optional/format/regex.json` |
| `draft2020-12/optional/format/regex.json` | `tests/draft2020-12/optional/format/regex.json` |
| `draft7/required.json` | `tests/draft7/required.json` |
| `draft7/dependencies.json` | `tests/draft7/dependencies.json` |
| `draft7/minProperties.json` | `tests/draft7/minProperties.json` |
| `draft7/maxProperties.json` | `tests/draft7/maxProperties.json` |
| `draft2020-12/required.json` | `tests/draft2020-12/required.json` |
| `draft2020-12/dependentRequired.json` | `tests/draft2020-12/dependentRequired.json` |
| `draft2020-12/dependentSchemas.json` | `tests/draft2020-12/dependentSchemas.json` |
| `draft2020-12/minProperties.json` | `tests/draft2020-12/minProperties.json` |
| `draft2020-12/maxProperties.json` | `tests/draft2020-12/maxProperties.json` |
| `draft7/allOf.json` | `tests/draft7/allOf.json` |
| `draft7/anyOf.json` | `tests/draft7/anyOf.json` |
| `draft7/oneOf.json` | `tests/draft7/oneOf.json` |
| `draft7/not.json` | `tests/draft7/not.json` |
| `draft7/if-then-else.json` | `tests/draft7/if-then-else.json` |
| `draft7/const.json` | `tests/draft7/const.json` |
| `draft7/enum.json` | `tests/draft7/enum.json` |
| `draft7/ref.json` | `tests/draft7/ref.json` |
| `draft7/infinite-loop-detection.json` | `tests/draft7/infinite-loop-detection.json` |
| `draft2020-12/allOf.json` | `tests/draft2020-12/allOf.json` |
| `draft2020-12/anyOf.json` | `tests/draft2020-12/anyOf.json` |
| `draft2020-12/oneOf.json` | `tests/draft2020-12/oneOf.json` |
| `draft2020-12/not.json` | `tests/draft2020-12/not.json` |
| `draft2020-12/if-then-else.json` | `tests/draft2020-12/if-then-else.json` |
| `draft2020-12/const.json` | `tests/draft2020-12/const.json` |
| `draft2020-12/enum.json` | `tests/draft2020-12/enum.json` |
| `draft2020-12/ref.json` | `tests/draft2020-12/ref.json` |
| `draft2020-12/infinite-loop-detection.json` | `tests/draft2020-12/infinite-loop-detection.json` |

`draft7/optional/format/` has no `uuid.json` at that commit: `uuid` is not a draft-07 format (gap E6).

## License

MIT, "Copyright (c) 2012 Julian Berman"; the full licence text is copied verbatim next to this file as
`LICENSE`, fetched from <https://raw.githubusercontent.com/json-schema-org/JSON-Schema-Test-Suite/main/LICENSE>.
The files are used by the tests only and are never part of a published artifact.

The meta-schemas of `../metaschemas/` come from another repository, under another license: their full text is
`../metaschemas/LICENSE`, the verbatim BSD 3-Clause license of `json-schema-org/json-schema-spec`, pointed at
by `../metaschemas/README.md`.
