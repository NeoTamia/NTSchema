<div align="center">
  <a href="https://github.com/NeoTamia/NTSchema">
    <img src="https://avatars.githubusercontent.com/u/210235009?s=200&v=4" alt="Logo" width="80" height="80">
  </a>

<h3 align="center">NTSchema</h3>

  <p align="center">
    Describe the shape of a value once: write it as JSON Schema, validate data against it.<br />
    <br />
    <a href="https://github.com/NeoTamia/NTSchema/issues">Report Bug</a>
    ·
    <a href="https://github.com/NeoTamia/NTSchema/issues">Request Feature</a>
  </p>
</div>

## What NTSchema does

NTSchema is a small Java library that describes the expected shape of a tree-shaped value (a configuration
file, a payload), writes that description as JSON Schema, and validates generic data against it with a
precise report.

- **Describe**: an immutable model built with a Java API — text, integer, decimal, boolean, null,
  enumeration, object (closed, open or typed), list, set, tuple, dictionary, free shape, named definitions
  and references (recursive ones included), with metadata, default values and constraints.
- **Write**: deterministic JSON text (`toJson`) or a generic tree (`toTree`), in draft-07 by default or in
  2020-12, both accepted by the official meta-schema of their dialect. A named definition is written once
  under `definitions` (resp. `$defs`) and referenced; a reused anonymous shape is extracted under a
  deterministic name instead of being duplicated.
- **Validate**: a complete report of anomalies, each with its path (`$.servers[2].port`), its category
  (`wrong-type`), its severity, the expected and the found value. The validation never throws because of the
  data: deep values, cyclic values and values of any Java type produce a report.
- **Kotlin**: a separate module offers the same model as a declarative DSL.

The core is plain Java 21 with **zero runtime dependency**: it applies nowhere, conflicts with nothing. The
JSON Schema writer and the validator are both part of it; no JSON library is needed, the reader of a schema
is not part of the scope (the library produces schemas, it does not consume them).

## Install

Plain libraries, no fat JAR, publishing the JAR with its sources and its Javadoc:

| Artifact | Content |
|---|---|
| `re.neotamia.schema:ntschema-core` | the schema model, the JSON Schema writer, the validator |
| `re.neotamia.schema:ntschema-kotlin` | the Kotlin DSL, on top of `ntschema-core` (and `kotlin-stdlib`) |

```kotlin
repositories {
    maven("https://repo.neotamia.re/releases")
}

dependencies {
    implementation("re.neotamia.schema:ntschema-core:<version>")     // Java
    implementation("re.neotamia.schema:ntschema-kotlin:<version>")   // plus the Kotlin DSL
}
```

Java 21 is required. Only the Kotlin module brings a runtime dependency (the Kotlin standard library).

## Example

A configuration schema of twenty keys: a server section, a world section (both written as definitions), and
the settings of the root. It describes, writes and validates.

```java
import java.util.LinkedHashMap;
import java.util.Map;
import re.neotamia.schema.SchemaDocument;
import re.neotamia.schema.Schemas;
import re.neotamia.schema.validate.ValidationReport;
import re.neotamia.schema.validate.Validator;
import re.neotamia.schema.write.SchemaWriter;

public final class Example {

    public static void main(String[] args) {
        SchemaDocument doc = SchemaDocument.builder()
                .define(
                        "Server",
                        Schemas.object()
                                .property("host", Schemas.string().minLength(1).description("Host name"))
                                .property(
                                        "port",
                                        Schemas.integer().range(1, 65535).defaultValue(25565))
                                .property("tls", Schemas.bool().defaultValue(true))
                                .property(
                                        "maxPlayers",
                                        Schemas.integer().range(1, 1000).defaultValue(100))
                                .property(
                                        "compression",
                                        Schemas.integer().range(0, 9).defaultValue(2)))
                .define(
                        "World",
                        Schemas.object()
                                .property("name", Schemas.string().minLength(1))
                                .property("seed", Schemas.integer().nullable(true))
                                .property("difficulty", Schemas.enumOf("easy", "normal", "hard"))
                                .property(
                                        "viewDistance",
                                        Schemas.integer().range(2, 32).defaultValue(10))
                                .property("keepInventory", Schemas.bool().defaultValue(false)))
                .root(Schemas.object()
                        .property("server", Schemas.ref("Server"))
                        .property("worlds", Schemas.list(Schemas.ref("World")))
                        .property("plugins", Schemas.list(Schemas.string()))
                        .property("permissions", Schemas.map(Schemas.bool()))
                        .property(
                                "motd",
                                Schemas.string()
                                        .maxLength(64)
                                        .markdownDescription("**Message** shown in the server list"))
                        .property("logLevel", Schemas.enumOf("OFF", "SEVERE", "WARNING", "INFO", "FINE"))
                        .property(
                                "autosaveMinutes",
                                Schemas.number().range(0.5, 60).multipleOf(0.5).defaultValue(5.0))
                        .property("whitelist", Schemas.set(Schemas.string()))
                        .property(
                                "spawnProtection",
                                Schemas.integer().range(0, 64).deprecated("Use the world settings."))
                        .property("enableQuery", Schemas.bool().defaultValue(false))
                        .allowExtra("$schema"))
                .build();

        String json = SchemaWriter.draft07().toJson(doc);

        Map<String, Object> config = new LinkedHashMap<>();
        config.put("server", Map.of("host", "play.example.com", "port", 25566));
        config.put("logLevel", "LOUD");
        config.put("autosaveMinutes", 7.3);
        config.put("prot", 25565);

        ValidationReport report = Validator.of(doc).validate(config);
        System.out.print(report.format());
    }
}
```

`json` is the text of `example.schema.json`, ready for the JSON or YAML language server of an editor:
`SchemaWriter.draft07()` is the default dialect, and the output is the same on every run. The data of
`config` carries three mistakes, so the report prints:

```text
ERROR $.logLevel [not-in-enum] Expected one of: "OFF", "SEVERE", "WARNING", "INFO", "FINE", found "LOUD".
ERROR $.autosaveMinutes [not-multiple-of] Expected multiple of 0.5, found 7.3.
ERROR $.prot [unknown-key] Unknown key "prot".
```

One line per anomaly: `<SEVERITY> <path> [<category>] <message>`. The path is a RFC 9535 JSONPath
(`$['a.b'].port` for a key holding a dot, `$['servers'][2]['port']` for the normalized form), the category is
a stable code, and the message reads on its own. `report.isSuccess()` is `true` when no `ERROR` is left;
`report.anomalies()`, `errors()` and `warnings()` give the structured fields (`path`, `category`, `severity`,
`expected`, `found`), which are the contractual part — the text of a message is not.

The same document, with the Kotlin DSL:

```kotlin
import java.math.BigDecimal
import re.neotamia.schema.kotlin.schemaDocument
import re.neotamia.schema.kotlin.toJson
import re.neotamia.schema.kotlin.validate

fun main() {
    val doc = schemaDocument {
        define("Server", obj {
            property("host", string(minLength = 1) { description = "Host name" })
            property("port", integer(min = 1, max = 65535) { default = 25565 })
            property("tls", bool { default = true })
            property("maxPlayers", integer(min = 1, max = 1000) { default = 100 })
            property("compression", integer(min = 0, max = 9) { default = 2 })
        })
        define("World", obj {
            property("name", string(minLength = 1))
            property("seed", integer { nullable = true })
            property("difficulty", enumOf("easy", "normal", "hard"))
            property("viewDistance", integer(min = 2, max = 32) { default = 10 })
            property("keepInventory", bool { default = false })
        })
        root(obj {
            property("server", ref("Server"))
            property("worlds", list(ref("World")))
            property("plugins", list(string()))
            property("permissions", map(bool()))
            property("motd", string(maxLength = 64) {
                markdownDescription = "**Message** shown in the server list"
            })
            property("logLevel", enumOf("OFF", "SEVERE", "WARNING", "INFO", "FINE"))
            property("autosaveMinutes", number(
                min = BigDecimal("0.5"),
                max = BigDecimal("60"),
                multipleOf = BigDecimal("0.5"),
            ) { default = 5.0 })
            property("whitelist", set(string()))
            property("spawnProtection", integer(min = 0, max = 64) {
                deprecated = "Use the world settings."
            })
            property("enableQuery", bool { default = false })
            allowExtra("\$schema")
        })
    }

    val json = doc.toJson()

    val config = linkedMapOf<String, Any?>(
        "server" to mapOf("host" to "play.example.com", "port" to 25566),
        "logLevel" to "LOUD",
        "autosaveMinutes" to 7.3,
        "prot" to 25565,
    )

    val report = doc.validate(config)
    print(report.format())
}
```

The two documents are the same: `doc.toJson()` of the DSL and `SchemaWriter.draft07().toJson(doc)` of the
Java API produce the same text. Each function of the DSL calls exactly one builder of the core, so nothing
exists in Kotlin that the Java API cannot do.

## Choose the dialect

draft-07 is the default, because the JSON service built into VS Code does not handle 2020-12 properly.

```java
String draft07 = SchemaWriter.draft07().toJson(doc);
String draft2020 = SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(doc);
```

```kotlin
val draft07 = doc.toJson()                              // Dialect.DRAFT_07
val draft2020 = doc.toJson(Dialect.DRAFT_2020_12)
```

Only the keywords of the dialect change: `definitions` becomes `$defs`, `#/definitions/…` becomes
`#/$defs/…`, a tuple is written with `prefixItems`, and the deprecation uses `deprecated`. The model and the
verdicts stay the same.

## Strictness

Every category has a default severity: `ERROR` for an anomaly that makes the value invalid for JSON Schema,
`WARNING` for `decimal-for-integer` (a `25565.0` where an integer is expected is a valid integer for JSON
Schema). The severity of a category can be replaced without touching the model, and integrators can declare
their own categories and anomalies in the same report format:

```java
ValidationOptions strict = ValidationOptions.builder()
        .severity(Category.DECIMAL_FOR_INTEGER, Severity.ERROR)
        .build();
ValidationReport report = Validator.of(doc, strict).validate(config);
```

## Documentation

The normative documents of the feature live in
[`specs/001-schema-model-validation/`](specs/001-schema-model-validation/):

| Document | Content |
|---|---|
| [contracts/java-api.md](specs/001-schema-model-validation/contracts/java-api.md) | the public Java API, normative signatures, a first example |
| [contracts/json-schema-output.md](specs/001-schema-model-validation/contracts/json-schema-output.md) | what the writer emits, keyword by keyword, and the dialect table |
| [contracts/report-format.md](specs/001-schema-model-validation/contracts/report-format.md) | the report: categories, severities, paths, `format()` |
| [contracts/kotlin-dsl.md](specs/001-schema-model-validation/contracts/kotlin-dsl.md) | the Kotlin surface |
| [quickstart.md](specs/001-schema-model-validation/quickstart.md) | the commands that verify the feature end to end |

## Build

```bash
./gradlew spotlessApply build              # compile, Spotless, tests, Javadoc, JaCoCo, integrity checks
./gradlew :modules:core:performanceTest    # SC-006: 10,000 values validated, outside JaCoCo
```

The core publishes no dependency at run time, and the build fails if one appears
(`verifyNoRuntimeDependencies`). The tests compare every written schema to its meta-schema and every verdict
to a third-party reference validator.

## Contributing

Read the [contributing guide](CONTRIBUTING.md) and the
[constitution](.specify/memory/constitution.md) before opening a pull request.

## License

Distributed under the MIT License. See [LICENSE](LICENSE) for more information.
