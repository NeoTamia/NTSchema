# Meta-schemas (test resources)

The official meta-schemas of the two dialects, copied **verbatim** so that the tests validate a written
schema against the very document the specification publishes, without network access and without the
internal copy of a third-party library (research.md R3).

| File | Original URL |
|---|---|
| `draft-07/schema.json` | <https://json-schema.org/draft-07/schema> (canonical `$id`: `http://json-schema.org/draft-07/schema#`) |
| `2020-12/schema.json` | <https://json-schema.org/draft/2020-12/schema> |
| `2020-12/meta/core.json` | <https://json-schema.org/draft/2020-12/meta/core> |
| `2020-12/meta/applicator.json` | <https://json-schema.org/draft/2020-12/meta/applicator> |
| `2020-12/meta/unevaluated.json` | <https://json-schema.org/draft/2020-12/meta/unevaluated> |
| `2020-12/meta/validation.json` | <https://json-schema.org/draft/2020-12/meta/validation> |
| `2020-12/meta/meta-data.json` | <https://json-schema.org/draft/2020-12/meta/meta-data> |
| `2020-12/meta/format-annotation.json` | <https://json-schema.org/draft/2020-12/meta/format-annotation> |
| `2020-12/meta/content.json` | <https://json-schema.org/draft/2020-12/meta/content> |

Copied on 2026-12-14.

## License

The meta-schemas are published by the JSON Schema initiative as part of the specification. The
specification repository (`json-schema-org/json-schema-spec`) is distributed under the BSD 3-Clause license,
"Copyright (c) 2022 JSON Schema Specification Authors"; the meta-schema documents are reproduced here
unchanged for testing purposes only. The full text of that license is copied verbatim next to this file as
`LICENSE`, fetched from
<https://raw.githubusercontent.com/json-schema-org/json-schema-spec/main/LICENSE>.

The suite files of `../test-suite/` come from another repository, under another license: their full text is
`../test-suite/LICENSE`, the verbatim MIT license of `json-schema-org/JSON-Schema-Test-Suite`.

Neither the meta-schemas nor the suite files are ever shipped in the library: they live in the test
resources, and the published JAR contains neither them nor a dependency on them.
