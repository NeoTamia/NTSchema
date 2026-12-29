package re.neotamia.schema.kotlin

import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.Schemas
import re.neotamia.schema.StringFormat
import re.neotamia.schema.write.Dialect
import re.neotamia.schema.write.SchemaWriter
import java.io.File
import java.math.BigDecimal
import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * User Story 5, scenario 1: the DSL writes the same document as the Java API.
 *
 * The module has no access to the test classes of the core, so the cases are rebuilt here, twice: once
 * with the DSL and once with the builders of the Java API called from Kotlin. Both must give the same text in
 * both dialects, and that text must be the golden file of the core, read from the folder the build script
 * passes as the `goldenFolder` system property (it is also an input of the test, so a modified golden reruns
 * it).
 */
class DslEquivalenceTest {
    @Test
    fun theExampleOfTheContractIsTheOneOfTheJavaApi() {
        val java = SchemaDocument
            .builder()
            .define(
                "Server",
                Schemas
                    .`object`()
                    .property("host", Schemas.string().minLength(1).description("Host name"))
                    .property("port", Schemas.integer().range(1, 65535).defaultValue(25565))
            ).root(
                Schemas
                    .`object`()
                    .property("servers", Schemas.list(Schemas.ref("Server")))
                    .allowExtra("\$schema")
            ).build()

        val dsl = schemaDocument {
            define(
                "Server",
                obj {
                    property("host", string(minLength = 1) { description = "Host name" })
                    property("port", integer(min = 1, max = 65535) { default = 25565 })
                }
            )
            root(
                obj {
                    property("servers", list(ref("Server")))
                    allowExtra("\$schema")
                }
            )
        }

        assertEquals(SchemaWriter.draft07().toJson(java), dsl.toJson(), "draft-07")
        assertEquals(java.toJson(Dialect.DRAFT_2020_12), dsl.toJson(Dialect.DRAFT_2020_12), "2020-12")
    }

    @Test
    fun writesWhatTheJavaApiWrites() {
        for (case in cases()) {
            assertEquals(SchemaWriter.draft07().toJson(case.java), case.dsl.toJson(), "${case.name}: draft-07")
            assertEquals(
                SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(case.java),
                case.dsl.toJson(Dialect.DRAFT_2020_12),
                "${case.name}: 2020-12"
            )
        }
    }

    @Test
    fun writesTheGoldenFilesOfTheCore() {
        for (case in cases()) {
            assertEquals(golden(case.name, "draft-07"), case.dsl.toJson(), "${case.name}: draft-07 golden")
            assertEquals(
                golden(case.name, "2020-12"),
                case.dsl.toJson(Dialect.DRAFT_2020_12),
                "${case.name}: 2020-12 golden"
            )
        }
    }

    /**
     * Every golden file of the core has its case here: a golden added to the core without its DSL case fails
     * this test, instead of leaving the DSL unchecked against it.
     *
     * The name of a case is the name of its file without the suffix of its dialect, so a case whose name holds
     * a dot keeps it; a file that ends with no known suffix fails the test, since it would name no case.
     */
    @Test
    fun coversEveryGoldenFileOfTheCore() {
        val files = goldenFolder()
            .listFiles()
            .orEmpty()
            .filter { it.isFile }
            .map { it.name }
        val unknown = files.filter { name -> GOLDEN_SUFFIXES.none { name.endsWith(it) } }
        assertTrue(
            unknown.isEmpty(),
            "every golden file ends with one of $GOLDEN_SUFFIXES, these do not: ${unknown.sorted()}"
        )
        val goldens = files
            .map { name -> name.removeSuffix(GOLDEN_SUFFIXES.first { name.endsWith(it) }) }
            .distinct()
            .sorted()

        assertTrue(goldens.isNotEmpty(), "the golden folder lists the cases")
        // The golden of the README example is compared by ReadmeExampleTest, with the DSL example of the README.
        assertEquals(
            goldens,
            (cases().map { it.name } + ReadmeExampleTest.GOLDEN_CASE).sorted(),
            "a DSL case for each golden file of the core"
        )
    }

    private companion object {
        /** The suffix of a golden file in each dialect, after the name of its case. */
        val GOLDEN_SUFFIXES = listOf(".draft-07.json", ".2020-12.json")
    }

    private fun goldenFolder(): File {
        val folder = requireNotNull(System.getProperty("goldenFolder")) {
            "the `goldenFolder` system property, set by the build script"
        }
        return File(folder)
    }

    private fun golden(name: String, dialect: String): String {
        val file = File(goldenFolder(), "$name.$dialect.json")
        assertTrue(file.isFile, "the golden file $file exists")
        return file.readText()
    }

    private class Case(
        val name: String,
        val dsl: SchemaDocument,
        val java: SchemaDocument
    )

    private fun cases(): List<Case> =
        listOf(
            Case("example", dslExample(), javaExample()),
            Case("all-shapes", dslAllShapes(), javaAllShapes()),
            Case("metadata", dslMetadata(), javaMetadata()),
            Case("numbers", dslNumbers(), javaNumbers()),
            Case("escaping", dslEscaping(), javaEscaping()),
            Case("local-formats", dslLocalFormats(), javaLocalFormats()),
            Case("ref-neighbors", dslRefNeighbors(), javaRefNeighbors()),
            Case("definitions-named", dslDefinitionsNamed(), javaDefinitionsNamed()),
            Case("definitions-extracted", dslDefinitionsExtracted(), javaDefinitionsExtracted()),
            Case("extraction-scope", dslExtractionScope(), javaExtractionScope()),
            Case("extraction-segments", dslExtractionSegments(), javaExtractionSegments()),
            Case("recursive", dslRecursive(), javaRecursive()),
            Case("required-keys", dslRequiredKeys(), javaRequiredKeys()),
            Case("dependencies", dslDependencies(), javaDependencies()),
            Case("property-counts", dslPropertyCounts(), javaPropertyCounts()),
            Case("keyword-order-object", dslKeywordOrderObject(), javaKeywordOrderObject()),
            Case("composition", dslComposition(), javaComposition()),
            Case("conditional", dslConditional(), javaConditional()),
            Case("not", dslNot(), javaNot()),
            Case("const", dslConst(), javaConst()),
            Case("recursive-logic", dslRecursiveLogic(), javaRecursiveLogic()),
            Case("key-selection", dslKeySelection(), javaKeySelection()),
            Case("reference-forms", dslReferenceForms(), javaReferenceForms()),
            Case("formats-regex", dslFormatsRegex(), javaFormatsRegex())
        )

    // ---------------------------------------------------------------- example

    private fun javaExample(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Server",
                Schemas
                    .`object`()
                    .property("host", Schemas.string().minLength(1).description("Host name"))
                    .property("port", Schemas.integer().range(1, 65535).defaultValue(25565))
            ).root(
                Schemas
                    .`object`()
                    .property("servers", Schemas.list(Schemas.ref("Server")))
                    .allowExtra("\$schema")
            ).build()

    private fun dslExample(): SchemaDocument =
        schemaDocument {
            define(
                "Server",
                obj {
                    property("host", string(minLength = 1) { description = "Host name" })
                    property("port", integer(min = 1, max = 65535) { default = 25565 })
                }
            )
            root(
                obj {
                    property("servers", list(ref("Server")))
                    allowExtra("\$schema")
                }
            )
        }

    // ------------------------------------------------------------- all-shapes

    private fun javaAllShapes(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Server",
                Schemas
                    .`object`()
                    .property("host", Schemas.string().minLength(1))
                    .property("port", Schemas.integer().range(1, 65535))
            ).define("Loose", Schemas.`object`().property("note", Schemas.string()).nullable(true))
            .root(
                Schemas
                    .`object`()
                    .property(
                        "text",
                        Schemas
                            .string()
                            .minLength(1)
                            .maxLength(10)
                            .pattern("^[a-z]+$")
                    ).property("date", Schemas.string().format(StringFormat.DATE))
                    .property("time", Schemas.string().format(StringFormat.TIME))
                    .property("date-time", Schemas.string().format(StringFormat.DATE_TIME))
                    .property("uri", Schemas.string().format(StringFormat.URI))
                    .property("email", Schemas.string().format(StringFormat.EMAIL))
                    .property("uuid", Schemas.string().format(StringFormat.UUID))
                    .property(
                        "count",
                        Schemas
                            .integer()
                            .minimum(1)
                            .exclusiveMinimum(0)
                            .maximum(10)
                            .exclusiveMaximum(11)
                            .multipleOf(2)
                    ).property("ratio", Schemas.number().minimum(0.5).maximum(1.5))
                    .property("flag", Schemas.bool())
                    .property("nothing", Schemas.nul())
                    .property("level", Schemas.enumOf("easy", "normal", "hard"))
                    .property("closed", Schemas.`object`().property("a", Schemas.string()).allowExtra("\$schema"))
                    .property("open", Schemas.`object`().property("b", Schemas.integer()).open())
                    .property(
                        "typed",
                        Schemas.`object`().property("c", Schemas.string()).additional(Schemas.integer().build())
                    ).property("list", Schemas.list(Schemas.string()).minItems(1).maxItems(3))
                    .property("set", Schemas.set(Schemas.string()))
                    .property("tuple", Schemas.tuple(Schemas.string().build(), Schemas.integer().build()))
                    .property("dictionary", Schemas.map(Schemas.string()).minEntries(1).maxEntries(2))
                    .property("free", Schemas.any())
                    .property("nullable-text", Schemas.string().nullable(true))
                    .property("nullable-level", Schemas.enumOf("high", "low").nullable(true))
                    .property("server", Schemas.ref("Server"))
                    .property("loose", Schemas.ref("Loose"))
                    .property("numeric-enum", Schemas.enumOf(1, 2.5f, "a"))
                    .property("nullable-integer", Schemas.integer().nullable(true))
                    .property("nullable-number", Schemas.number().nullable(true))
                    .property("nullable-boolean", Schemas.bool().nullable(true))
                    .property("nullable-object", Schemas.`object`().property("d", Schemas.string()).nullable(true))
                    .property("nullable-list", Schemas.list(Schemas.string()).nullable(true))
                    .property(
                        "nullable-tuple",
                        Schemas.tuple(Schemas.string().build(), Schemas.integer().build()).nullable(true)
                    ).property("nullable-map", Schemas.map(Schemas.string()).nullable(true))
                    .property("nullable-server", Schemas.ref("Server").nullable(true))
            ).build()

    private fun dslAllShapes(): SchemaDocument =
        schemaDocument {
            define(
                "Server",
                obj {
                    property("host", string(minLength = 1))
                    property("port", integer(min = 1, max = 65535))
                }
            )
            define(
                "Loose",
                obj {
                    nullable = true
                    property("note", string())
                }
            )
            root(
                obj {
                    property("text", string(minLength = 1, maxLength = 10, pattern = "^[a-z]+$"))
                    property("date", string(format = StringFormat.DATE))
                    property("time", string(format = StringFormat.TIME))
                    property("date-time", string(format = StringFormat.DATE_TIME))
                    property("uri", string(format = StringFormat.URI))
                    property("email", string(format = StringFormat.EMAIL))
                    property("uuid", string(format = StringFormat.UUID))
                    property(
                        "count",
                        integer(min = 1, max = 10, exclusiveMin = 0, exclusiveMax = 11, multipleOf = 2)
                    )
                    property("ratio", number(min = BigDecimal("0.5"), max = BigDecimal("1.5")))
                    property("flag", bool())
                    property("nothing", nul())
                    property("level", enumOf("easy", "normal", "hard"))
                    property(
                        "closed",
                        obj {
                            property("a", string())
                            allowExtra("\$schema")
                        }
                    )
                    property(
                        "open",
                        obj {
                            property("b", integer())
                            open()
                        }
                    )
                    property(
                        "typed",
                        obj {
                            property("c", string())
                            additional(integer())
                        }
                    )
                    property("list", list(string(), minItems = 1, maxItems = 3))
                    property("set", set(string()))
                    property("tuple", tuple(string(), integer()))
                    property("dictionary", map(string(), minEntries = 1, maxEntries = 2))
                    property("free", any())
                    property("nullable-text", string { nullable = true })
                    property(
                        "nullable-level",
                        enumOf("high", "low") { nullable = true }
                    )
                    property("server", ref("Server"))
                    property("loose", ref("Loose"))
                    property("numeric-enum", enumOf(1, 2.5f, "a"))
                    property("nullable-integer", integer { nullable = true })
                    property("nullable-number", number { nullable = true })
                    property("nullable-boolean", bool { nullable = true })
                    property(
                        "nullable-object",
                        obj {
                            nullable = true
                            property("d", string())
                        }
                    )
                    property("nullable-list", list(string()) { nullable = true })
                    property(
                        "nullable-tuple",
                        tuple(string(), integer()) { nullable = true }
                    )
                    property("nullable-map", map(string()) { nullable = true })
                    property("nullable-server", ref("Server") { nullable = true })
                }
            )
        }

    // -------------------------------------------------------------- metadata

    private fun javaMetadata(): SchemaDocument =
        SchemaDocument
            .builder()
            .id("https://example.com/metadata.schema.json")
            .root(
                Schemas
                    .`object`()
                    .property("titled", Schemas.string().title("A title"))
                    .property("described", Schemas.string().description("A description"))
                    .property(
                        "formatted",
                        Schemas.string().markdownDescription("A **formatted** description")
                    ).property(
                        "both",
                        Schemas
                            .string()
                            .description("Plain")
                            .markdownDescription("A **formatted** description")
                    ).property("with-default", Schemas.string().nullable(true).defaultValue(null))
                    .property("object-default", Schemas.map(Schemas.integer()).defaultValue(linkedMapOf("a" to 1)))
                    .property("examples", Schemas.integer().examples(1, 2))
                    .property("deprecated", Schemas.string().deprecated())
                    .property("deprecated-message", Schemas.string().deprecated("Use x."))
                    .property(
                        "extension",
                        Schemas
                            .string()
                            .extension("x-vendor", 1)
                            .extension("x-other", linkedMapOf("k" to "v"))
                    )
            ).build()

    private fun dslMetadata(): SchemaDocument =
        schemaDocument {
            id = "https://example.com/metadata.schema.json"
            root(
                obj {
                    property("titled", string { title = "A title" })
                    property("described", string { description = "A description" })
                    property("formatted", string { markdownDescription = "A **formatted** description" })
                    property(
                        "both",
                        string {
                            description = "Plain"
                            markdownDescription = "A **formatted** description"
                        }
                    )
                    property(
                        "with-default",
                        string {
                            nullable = true
                            default = null
                        }
                    )
                    property(
                        "object-default",
                        map(integer()) { default = linkedMapOf<String, Any?>("a" to 1) }
                    )
                    property("examples", integer { examples = listOf(1, 2) })
                    property("deprecated", string { deprecated = "" })
                    property("deprecated-message", string { deprecated = "Use x." })
                    property(
                        "extension",
                        string {
                            extension("x-vendor", 1)
                            extension("x-other", linkedMapOf("k" to "v"))
                        }
                    )
                }
            )
        }

    // --------------------------------------------------------------- numbers

    private fun javaNumbers(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("max", Schemas.integer().maximum(Long.MAX_VALUE))
                    .property("beyond", Schemas.integer().minimum(BigInteger("1180591620717411303424")))
                    .property("port", Schemas.integer().range(1, 65535).defaultValue(25565.0))
                    .property("min", Schemas.number().minimum(0.5))
                    .property("tiny", Schemas.number().maximum(0.000001))
            ).build()

    private fun dslNumbers(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("max", integer(max = Long.MAX_VALUE))
                    property("beyond", bigInteger(min = BigInteger("1180591620717411303424")))
                    property("port", integer(min = 1, max = 65535) { default = 25565.0 })
                    property("min", number(min = BigDecimal("0.5")))
                    property("tiny", number(max = BigDecimal("0.000001")))
                }
            )
        }

    // -------------------------------------------------------------- escaping

    private fun javaEscaping(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("quotes", Schemas.string().description("a \"quoted\" text"))
                    .property("backslash", Schemas.string().description("a \\ backslash"))
                    .property("lines", Schemas.string().description("first\nsecond"))
                    .property("control", Schemas.string().description("a \u0001 control"))
                    .property("emoji", Schemas.string().description("an \ud83d\ude00 emoji"))
            ).build()

    private fun dslEscaping(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("quotes", string { description = "a \"quoted\" text" })
                    property("backslash", string { description = "a \\ backslash" })
                    property("lines", string { description = "first\nsecond" })
                    property("control", string { description = "a \u0001 control" })
                    property("emoji", string { description = "an \ud83d\ude00 emoji" })
                }
            )
        }

    // --------------------------------------------------------- local-formats

    private fun javaLocalFormats(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("when", Schemas.string().format(StringFormat.LOCAL_DATE_TIME))
                    .property("at", Schemas.string().format(StringFormat.LOCAL_TIME))
            ).build()

    private fun dslLocalFormats(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("when", string(format = StringFormat.LOCAL_DATE_TIME))
                    property("at", string(format = StringFormat.LOCAL_TIME))
                }
            )
        }

    // --------------------------------------------------------- formats-regex

    private fun javaFormatsRegex(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(Schemas.`object`().property("regex", Schemas.string().format(StringFormat.REGEX)))
            .build()

    private fun dslFormatsRegex(): SchemaDocument =
        schemaDocument {
            root(obj { property("regex", string(format = StringFormat.REGEX)) })
        }

    // --------------------------------------------------------- ref-neighbors

    private fun javaRefNeighbors(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Root",
                Schemas
                    .`object`()
                    .property("described", Schemas.ref("Server").description("A server"))
                    .property("nullable", Schemas.ref("Server").nullable(true))
                    .property("exclusive", Schemas.ref("Tolerant"))
                    .property("described-exclusive", Schemas.ref("Tolerant").description("Not null"))
                    .property(
                        "described-nullable",
                        Schemas.ref("Server").nullable(true).description("A nullable server")
                    ).property(
                        "defaulted",
                        Schemas
                            .ref("Server")
                            .defaultValue(linkedMapOf<String, Any?>())
                            .examples(linkedMapOf("host" to "example"))
                            .extension("x-order", 1)
                    ).property("anything", Schemas.ref("Anything"))
                    .property("nothing", Schemas.ref("Nothing"))
            ).define("Server", Schemas.`object`().property("host", Schemas.string()))
            .define("Tolerant", Schemas.`object`().property("note", Schemas.string()).nullable(true))
            .define("Anything", Schemas.any())
            .define("Nothing", Schemas.nul())
            .root(Schemas.ref("Root"))
            .build()

    private fun dslRefNeighbors(): SchemaDocument =
        schemaDocument {
            define(
                "Root",
                obj {
                    property("described", ref("Server") { description = "A server" })
                    property("nullable", ref("Server") { nullable = true })
                    property("exclusive", ref("Tolerant"))
                    property("described-exclusive", ref("Tolerant") { description = "Not null" })
                    property(
                        "described-nullable",
                        ref("Server") {
                            nullable = true
                            description = "A nullable server"
                        }
                    )
                    property(
                        "defaulted",
                        ref("Server") {
                            default = linkedMapOf<String, Any?>()
                            examples = listOf(linkedMapOf("host" to "example"))
                            extension("x-order", 1)
                        }
                    )
                    property("anything", ref("Anything"))
                    property("nothing", ref("Nothing"))
                }
            )
            define("Server", obj { property("host", string()) })
            define(
                "Tolerant",
                obj {
                    nullable = true
                    property("note", string())
                }
            )
            define("Anything", any())
            define("Nothing", nul())
            root(ref("Root"))
        }

    // ---------------------------------------------------- definitions-named

    private fun javaDefinitionsNamed(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Server",
                Schemas
                    .`object`()
                    .property("host", Schemas.string().minLength(1))
                    .property("port", Schemas.integer().range(1, 65535))
            ).define("Lone", Schemas.string().pattern("^[a-z]+$"))
            .define("Unused", Schemas.integer().minimum(0))
            .root(
                Schemas
                    .`object`()
                    .property("primary", Schemas.ref("Server"))
                    .property("secondary", Schemas.ref("Server"))
                    .property("backup", Schemas.ref("Server"))
                    .property("note", Schemas.ref("Lone"))
            ).build()

    private fun dslDefinitionsNamed(): SchemaDocument =
        schemaDocument {
            define(
                "Server",
                obj {
                    property("host", string(minLength = 1))
                    property("port", integer(min = 1, max = 65535))
                }
            )
            define("Lone", string(pattern = "^[a-z]+$"))
            define("Unused", integer(min = 0))
            root(
                obj {
                    property("primary", ref("Server"))
                    property("secondary", ref("Server"))
                    property("backup", ref("Server"))
                    property("note", ref("Lone"))
                }
            )
        }

    // ---------------------------------------------------- definitions-extracted

    private fun javaDefinitionsExtracted(): SchemaDocument {
        val host = Schemas.string().build()
        val label = Schemas.string().build()
        val tags = Schemas.string().minLength(1).build()
        return SchemaDocument
            .builder()
            .define("servers.items", Schemas.string())
            .define("Server", Schemas.`object`().property("host", Schemas.string()).property("tags", tags))
            .define("Alias", Schemas.`object`().property("tags", tags))
            .root(
                Schemas
                    .`object`()
                    .property("servers", Schemas.list(host))
                    .property("backups", Schemas.list(host))
                    .property("my key", label)
                    .property("labels", Schemas.list(label))
                    .property("subtitle", Schemas.string().minLength(1))
                    .property("title", Schemas.string().minLength(1))
                    .property("delegate", Schemas.ref("Server"))
            ).build()
    }

    private fun dslDefinitionsExtracted(): SchemaDocument {
        // A shape reused twice is extracted, a shape built twice is not: the writer decides on the identity of
        // the instances, which the DSL shares exactly as the Java API does.
        val host = schema { string() }
        val label = schema { string() }
        val tags = schema { string(minLength = 1) }
        return schemaDocument {
            define("servers.items", schema { string() })
            define(
                "Server",
                obj {
                    property("host", string())
                    property("tags", tags)
                }
            )
            define("Alias", obj { property("tags", tags) })
            root(
                obj {
                    property("servers", list(host))
                    property("backups", list(host))
                    property("my key", label)
                    property("labels", list(label))
                    property("subtitle", string(minLength = 1))
                    property("title", string(minLength = 1))
                    property("delegate", ref("Server"))
                }
            )
        }
    }

    // -------------------------------------------------------- extraction-scope

    private fun javaExtractionScope(): SchemaDocument {
        val text = Schemas.string().minLength(2).build()
        val level = Schemas.enumOf("low", "high").build()
        val reference = Schemas.ref("Server").build()
        return SchemaDocument
            .builder()
            .define("Server", Schemas.`object`().property("host", Schemas.string()))
            .root(
                Schemas
                    .`object`()
                    .property("first", text)
                    .property("second", text)
                    .property("level-a", level)
                    .property("level-b", level)
                    .property("one", reference)
                    .property("two", reference)
            ).build()
    }

    private fun dslExtractionScope(): SchemaDocument {
        val text = schema { string(minLength = 2) }
        val level = schema { enumOf("low", "high") }
        val reference = schema { ref("Server") }
        return schemaDocument {
            define("Server", obj { property("host", string()) })
            root(
                obj {
                    property("first", text)
                    property("second", text)
                    property("level-a", level)
                    property("level-b", level)
                    property("one", reference)
                    property("two", reference)
                }
            )
        }
    }

    // ----------------------------------------------------- extraction-segments

    private fun javaExtractionSegments(): SchemaDocument {
        val count = Schemas.integer().minimum(0).build()
        val label = Schemas.string().minLength(1).build()
        val flag = Schemas.bool().build()
        return SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("t", Schemas.tuple(Schemas.string().build(), count))
                    .property("m", Schemas.map(label))
                    .property("o", Schemas.`object`().additional(flag))
                    .property("again", Schemas.tuple(count, label, flag))
            ).build()
    }

    private fun dslExtractionSegments(): SchemaDocument {
        val count = schema { integer(min = 0) }
        val label = schema { string(minLength = 1) }
        val flag = schema { bool() }
        return schemaDocument {
            root(
                obj {
                    property("t", tuple(string(), count))
                    property("m", map(label))
                    property("o", obj { additional(flag) })
                    property("again", tuple(count, label, flag))
                }
            )
        }
    }

    // ------------------------------------------------------------- recursive

    private fun javaRecursive(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Node",
                Schemas
                    .`object`()
                    .property("name", Schemas.string())
                    .property("children", Schemas.list(Schemas.ref("Node")))
            ).root(Schemas.ref("Node"))
            .build()

    private fun dslRecursive(): SchemaDocument =
        schemaDocument {
            define(
                "Node",
                obj {
                    property("name", string())
                    property("children", list(ref("Node")))
                }
            )
            root(ref("Node"))
        }

    // --------------------------------------------------------- required-keys

    private fun javaRequiredKeys(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("host", Schemas.string().minLength(1))
                    .property("port", Schemas.integer().range(1, 65535))
                    .required("host", "port")
                    .requiredProperty("id", Schemas.string())
                    .property("options", Schemas.`object`().open().required("mode"))
                    .property("meta", Schemas.`object`().allowExtra("\$schema").required("\$schema"))
                    .allowExtra("\$schema")
            ).build()

    private fun dslRequiredKeys(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("host", string(minLength = 1))
                    property("port", integer(min = 1, max = 65535))
                    required("host", "port")
                    requiredProperty("id", string())
                    property(
                        "options",
                        obj {
                            open()
                            required("mode")
                        }
                    )
                    property(
                        "meta",
                        obj {
                            allowExtra("\$schema")
                            required("\$schema")
                        }
                    )
                    allowExtra("\$schema")
                }
            )
        }

    // ---------------------------------------------------------- dependencies

    private fun javaDependencies(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("ssl", Schemas.bool())
                    .property("certificate", Schemas.string())
                    .property("key", Schemas.string())
                    .property("port", Schemas.integer())
                    .property("proxy", Schemas.string())
                    .dependentRequired("ssl", "certificate", "key")
                    .dependentSchema("certificate", Schemas.`object`().open().property("key", Schemas.string().minLength(16)))
                    .dependentRequired("proxy", "port")
                    .dependentSchema("proxy", Schemas.`object`().open().property("port", Schemas.integer().minimum(1024)))
            ).build()

    private fun dslDependencies(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("ssl", bool())
                    property("certificate", string())
                    property("key", string())
                    property("port", integer())
                    property("proxy", string())
                    dependentRequired("ssl", "certificate", "key")
                    dependentSchema(
                        "certificate",
                        obj {
                            open()
                            property("key", string(minLength = 16))
                        }
                    )
                    dependentRequired("proxy", "port")
                    dependentSchema(
                        "proxy",
                        obj {
                            open()
                            property("port", integer(min = 1024))
                        }
                    )
                }
            )
        }

    // ------------------------------------------------------- property-counts

    private fun javaPropertyCounts(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property(
                        "tags",
                        Schemas
                            .`object`()
                            .open()
                            .minProperties(1)
                            .maxProperties(3)
                    ).property("empty", Schemas.`object`().open().maxProperties(0))
            ).build()

    private fun dslPropertyCounts(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property(
                        "tags",
                        obj {
                            open()
                            minProperties = 1
                            maxProperties = 3
                        }
                    )
                    property(
                        "empty",
                        obj {
                            open()
                            maxProperties = 0
                        }
                    )
                }
            )
        }

    // -------------------------------------------------- keyword-order-object

    private fun javaKeywordOrderObject(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .extension("x-order", 1)
                    .maxProperties(5)
                    .examples(linkedMapOf("a" to "y", "b" to 2L, "c" to 3L))
                    .defaultValue(linkedMapOf("a" to "x", "b" to 1L, "c" to 2L))
                    .dependentSchema("b", Schemas.`object`().open().required("c"))
                    .dependentRequired("a", "b")
                    .minProperties(1)
                    .required("a")
                    .additional(Schemas.integer().build())
                    .property("a", Schemas.string())
                    .description("Every keyword of an object of phase 1")
                    .title("Order")
            ).build()

    private fun dslKeywordOrderObject(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    extension("x-order", 1)
                    maxProperties = 5
                    examples = listOf(linkedMapOf("a" to "y", "b" to 2L, "c" to 3L))
                    default = linkedMapOf("a" to "x", "b" to 1L, "c" to 2L)
                    dependentSchema(
                        "b",
                        obj {
                            open()
                            required("c")
                        }
                    )
                    dependentRequired("a", "b")
                    minProperties = 1
                    required("a")
                    additional(integer())
                    property("a", string())
                    description = "Every keyword of an object of phase 1"
                    title = "Order"
                }
            )
        }

    // ----------------------------------------------------------- composition

    private fun javaComposition(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("icon", Schemas.any().anyOf(Schemas.string(), Schemas.`object`().requiredProperty("name", Schemas.string())))
                    .property("id", Schemas.any().oneOf(Schemas.string().maxLength(4), Schemas.string().pattern("^[a-z]+$")))
                    .property(
                        "limits",
                        Schemas
                            .`object`()
                            .open()
                            .property("min", Schemas.integer())
                            .allOf(
                                Schemas.`object`().open().property("min", Schemas.integer().minimum(0)),
                                Schemas.`object`().open().property("max", Schemas.integer().maximum(100))
                            )
                    ).property("port", Schemas.integer().minimum(1).allOf(Schemas.integer().maximum(65535)))
            ).build()

    private fun dslComposition(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("icon", any { anyOf(string(), obj { requiredProperty("name", string()) }) })
                    property("id", any { oneOf(string(maxLength = 4), string(pattern = "^[a-z]+$")) })
                    property(
                        "limits",
                        obj {
                            open()
                            property("min", integer())
                            allOf(
                                obj {
                                    open()
                                    property("min", integer(min = 0))
                                },
                                obj {
                                    open()
                                    property("max", integer(max = 100))
                                }
                            )
                        }
                    )
                    property("port", integer(min = 1) { allOf(integer(max = 65535)) })
                }
            )
        }

    // ----------------------------------------------------------- conditional

    private fun javaConditional(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("type", Schemas.string())
                    .property("volume", Schemas.number())
                    .property("item", Schemas.string())
                    .property("legacy", Schemas.string().then(Schemas.string().minLength(3)))
                    .property("note", Schemas.string().`when`(Schemas.string().maxLength(2)))
                    .`when`(
                        Schemas
                            .`object`()
                            .open()
                            .property("type", Schemas.enumOf("sound"))
                            .required("type")
                    ).then(Schemas.`object`().open().required("volume"))
                    .otherwise(Schemas.`object`().open().required("item"))
            ).build()

    private fun dslConditional(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("type", string())
                    property("volume", number())
                    property("item", string())
                    property("legacy", string { then = string(minLength = 3) })
                    property("note", string { condition(string(maxLength = 2)) })
                    condition(
                        obj {
                            open()
                            property("type", enumOf("sound"))
                            required("type")
                        },
                        then =
                            obj {
                                open()
                                required("volume")
                            },
                        otherwise =
                            obj {
                                open()
                                required("item")
                            }
                    )
                }
            )
        }

    // ------------------------------------------------------------------- not

    private fun javaNot(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("role", Schemas.string().not(Schemas.enumOf("admin")))
                    .property("tag", Schemas.any().not(Schemas.bool()))
                    .property("port", Schemas.integer().not(Schemas.integer().maximum(1023)))
            ).build()

    private fun dslNot(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("role", string { not(enumOf("admin")) })
                    property("tag", any { not(bool()) })
                    property("port", integer { not(integer(max = 1023)) })
                }
            )
        }

    // ----------------------------------------------------------------- const

    private fun javaConst(): SchemaDocument =
        SchemaDocument
            .builder()
            .root(
                Schemas
                    .`object`()
                    .property("version", Schemas.constant("v2"))
                    .property("origin", Schemas.constant(linkedMapOf("x" to 1L, "y" to listOf(2L, "b"))))
                    .property("enabled", Schemas.constant(true))
                    .property("ratio", Schemas.constant(1L))
            ).build()

    private fun dslConst(): SchemaDocument =
        schemaDocument {
            root(
                obj {
                    property("version", constant("v2"))
                    property("origin", constant(linkedMapOf("x" to 1L, "y" to listOf(2L, "b"))))
                    property("enabled", constant(true))
                    property("ratio", constant(1L))
                }
            )
        }

    // ------------------------------------------------------- recursive-logic

    private fun javaRecursiveLogic(): SchemaDocument =
        SchemaDocument
            .builder()
            .define("Tree", Schemas.any().anyOf(Schemas.ref("Leaf"), Schemas.ref("Branch")))
            .define("Leaf", Schemas.string().minLength(1))
            .define(
                "Branch",
                Schemas
                    .`object`()
                    .property("left", Schemas.ref("Tree"))
                    .property("right", Schemas.ref("Tree"))
                    .allOf(Schemas.`object`().open().required("left"))
            ).root(Schemas.ref("Tree"))
            .build()

    private fun dslRecursiveLogic(): SchemaDocument =
        schemaDocument {
            define("Tree", any { anyOf(ref("Leaf"), ref("Branch")) })
            define("Leaf", string(minLength = 1))
            define(
                "Branch",
                obj {
                    property("left", ref("Tree"))
                    property("right", ref("Tree"))
                    allOf(
                        obj {
                            open()
                            required("left")
                        }
                    )
                }
            )
            root(ref("Tree"))
        }

    // --------------------------------------------------------- key-selection

    private fun javaKeySelection(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Sound",
                Schemas
                    .`object`()
                    .requiredProperty("type", Schemas.constant("sound"))
                    .requiredProperty("volume", Schemas.number().minimum(0.0))
            ).define(
                "Message",
                Schemas
                    .`object`()
                    .requiredProperty("type", Schemas.constant("message"))
                    .requiredProperty("text", Schemas.string())
            ).root(Schemas.list(Schemas.any().oneOf(Schemas.ref("Sound"), Schemas.ref("Message"))))
            .build()

    private fun dslKeySelection(): SchemaDocument =
        schemaDocument {
            define(
                "Sound",
                obj {
                    requiredProperty("type", constant("sound"))
                    requiredProperty("volume", number(min = 0))
                }
            )
            define(
                "Message",
                obj {
                    requiredProperty("type", constant("message"))
                    requiredProperty("text", string())
                }
            )
            root(list(any { oneOf(ref("Sound"), ref("Message")) }))
        }

    // ------------------------------------------------------- reference-forms

    private fun javaReferenceForms(): SchemaDocument =
        SchemaDocument
            .builder()
            .define("Optional", Schemas.string().nullable(true))
            .define("Strict", Schemas.string().minLength(1))
            .root(
                Schemas
                    .`object`()
                    .property("nullable", Schemas.any().anyOf(Schemas.ref("Optional"), Schemas.nul()))
                    .property(
                        "excluded",
                        Schemas.any().description("Never null").allOf(Schemas.ref("Optional"), Schemas.any().not(Schemas.nul()))
                    ).property("neighbours", Schemas.any().title("Strict").allOf(Schemas.ref("Strict")))
            ).build()

    private fun dslReferenceForms(): SchemaDocument =
        schemaDocument {
            define("Optional", string { nullable = true })
            define("Strict", string(minLength = 1))
            root(
                obj {
                    property("nullable", any { anyOf(ref("Optional"), nul()) })
                    property(
                        "excluded",
                        any {
                            description = "Never null"
                            allOf(ref("Optional"), any { not(nul()) })
                        }
                    )
                    property(
                        "neighbours",
                        any {
                            title = "Strict"
                            allOf(ref("Strict"))
                        }
                    )
                }
            )
        }
}
