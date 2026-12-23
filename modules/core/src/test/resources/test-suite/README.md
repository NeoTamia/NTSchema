# JSON-Schema-Test-Suite excerpts (test resources)

Excerpts of the official test suite, copied **verbatim** as the arbiter of the format checks (research.md
R7) and of the semantics of patterns (research.md R8).

- Repository: <https://github.com/json-schema-org/JSON-Schema-Test-Suite>
- Tag: `Test-JSON-Schema-Acceptance-1.041` (annotated tag object `5bef592…`)
- Commit: `245a45abc90190c0bff04d97e6d2b541b4bb9f12` (gap E5: the `main` branch has since been reorganized,
  so the tag is pinned)
- Copied on 2026-12-14.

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

`draft7/optional/format/` has no `uuid.json` at that commit: `uuid` is not a draft-07 format (gap E6).

## License

MIT, "Copyright (c) 2012 Julian Berman"; the full licence text is copied verbatim next to this file as
`LICENSE`, fetched from <https://raw.githubusercontent.com/json-schema-org/JSON-Schema-Test-Suite/main/LICENSE>.
The files are used by the tests only and are never part of a published artifact.

The meta-schemas of `../metaschemas/` come from another repository, under another license: their full text is
`../metaschemas/LICENSE`, the verbatim BSD 3-Clause license of `json-schema-org/json-schema-spec`, pointed at
by `../metaschemas/README.md`.
