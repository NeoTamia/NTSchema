package re.neotamia.schema.kotlin

import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.Schemas
import re.neotamia.schema.write.Dialect
import re.neotamia.schema.write.SchemaWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The Kotlin snippets of the README, run as they are written.
 *
 * Each snippet sits in this file between a `// README <name>: begin` and a `// README <name>: end` comment.
 * The build passes the path of the README and of this source file as the `ntschema.readme` and
 * `ntschema.readmeTest` system properties (both inputs of the test task), and [theReadmeShowsTheCodeThisTestRuns]
 * compares each snippet with its fenced block of the README, whitespace aside. The other test runs them: the
 * DSL example writes the text of the Java example of the README in both dialects and prints the report the
 * README shows, and the dialect snippet writes both dialects.
 */
class ReadmeExampleTest {
    @Test
    fun theKotlinExampleOfTheReadmeWritesTheJavaDocument() {
        val standardOutput = System.out
        val printed = ByteArrayOutputStream()
        System.setOut(PrintStream(printed, true, Charsets.UTF_8))
        try {
            // README example: begin
            val doc = schemaDocument {
                define(
                    "Server",
                    obj {
                        property("host", string(minLength = 1) { description = "Host name" })
                        property("port", integer(min = 1, max = 65535) { default = 25565 })
                        property("tls", bool { default = true })
                        property("maxPlayers", integer(min = 1, max = 1000) { default = 100 })
                        property("compression", integer(min = 0, max = 9) { default = 2 })
                    }
                )
                define(
                    "World",
                    obj {
                        property("name", string(minLength = 1))
                        property("seed", integer { nullable = true })
                        property("difficulty", enumOf("easy", "normal", "hard"))
                        property("viewDistance", integer(min = 2, max = 32) { default = 10 })
                        property("keepInventory", bool { default = false })
                    }
                )
                root(
                    obj {
                        property("server", ref("Server"))
                        property("worlds", list(ref("World")))
                        property("plugins", list(string()))
                        property("permissions", map(bool()))
                        property(
                            "motd",
                            string(maxLength = 64) {
                                markdownDescription = "**Message** shown in the server list"
                            }
                        )
                        property("logLevel", enumOf("OFF", "SEVERE", "WARNING", "INFO", "FINE"))
                        property(
                            "autosaveMinutes",
                            number(
                                min = BigDecimal("0.5"),
                                max = BigDecimal("60"),
                                multipleOf = BigDecimal("0.5")
                            ) { default = 5.0 }
                        )
                        property("whitelist", set(string()))
                        property(
                            "spawnProtection",
                            integer(min = 0, max = 64) {
                                deprecated = "Use the world settings."
                            }
                        )
                        property("enableQuery", bool { default = false })
                        allowExtra("\$schema")
                    }
                )
            }

            val json = doc.toJson()

            val config = linkedMapOf<String, Any?>(
                "server" to mapOf("host" to "play.example.com", "port" to 25566),
                "logLevel" to "LOUD",
                "autosaveMinutes" to 7.3,
                "prot" to 25565
            )

            val report = doc.validate(config)
            print(report.format())
            // README example: end

            val java = javaDocument()
            assertEquals(SchemaWriter.draft07().toJson(java), json, "draft-07")
            assertEquals(SchemaWriter.of(Dialect.DRAFT_2020_12).toJson(java), doc.toJson(Dialect.DRAFT_2020_12), "2020-12")
            val shown = fencedBlock(readme(), "## Example", "text")
            assertEquals(shown, report.format(), "the report of the README")
            assertEquals(shown, printed.toString(Charsets.UTF_8), "what the example prints")

            assertDialects(doc, json)
        } finally {
            System.setOut(standardOutput)
        }
    }

    @Test
    fun theReadmeShowsTheCodeThisTestRuns() {
        val readme = readme()
        val source = File(property("ntschema.readmeTest")).readText()
        assertEquals(
            normalised(mainBody(fencedBlock(readme, "## Example", "kotlin"))),
            normalised(snippet(source, "example")),
            "the example"
        )
        assertEquals(
            normalised(fencedBlock(readme, "## Choose the dialect", "kotlin")),
            normalised(snippet(source, "dialect")),
            "the dialect"
        )
    }

    private fun assertDialects(doc: SchemaDocument, json: String) {
        // README dialect: begin
        val draft07 = doc.toJson() // Dialect.DRAFT_07
        val draft2020 = doc.toJson(Dialect.DRAFT_2020_12)
        // README dialect: end

        assertEquals(json, draft07, "draft-07 is the default dialect")
        assertTrue(draft2020.contains("\"\$defs\""), "the definitions under \$defs")
    }

    /** The Java example of the README, built with the builders of the core called from Kotlin. */
    private fun javaDocument(): SchemaDocument =
        SchemaDocument
            .builder()
            .define(
                "Server",
                Schemas
                    .`object`()
                    .property("host", Schemas.string().minLength(1).description("Host name"))
                    .property("port", Schemas.integer().range(1, 65535).defaultValue(25565))
                    .property("tls", Schemas.bool().defaultValue(true))
                    .property("maxPlayers", Schemas.integer().range(1, 1000).defaultValue(100))
                    .property("compression", Schemas.integer().range(0, 9).defaultValue(2))
            ).define(
                "World",
                Schemas
                    .`object`()
                    .property("name", Schemas.string().minLength(1))
                    .property("seed", Schemas.integer().nullable(true))
                    .property("difficulty", Schemas.enumOf("easy", "normal", "hard"))
                    .property("viewDistance", Schemas.integer().range(2, 32).defaultValue(10))
                    .property("keepInventory", Schemas.bool().defaultValue(false))
            ).root(
                Schemas
                    .`object`()
                    .property("server", Schemas.ref("Server"))
                    .property("worlds", Schemas.list(Schemas.ref("World")))
                    .property("plugins", Schemas.list(Schemas.string()))
                    .property("permissions", Schemas.map(Schemas.bool()))
                    .property("motd", Schemas.string().maxLength(64).markdownDescription("**Message** shown in the server list"))
                    .property("logLevel", Schemas.enumOf("OFF", "SEVERE", "WARNING", "INFO", "FINE"))
                    .property(
                        "autosaveMinutes",
                        Schemas
                            .number()
                            .range(0.5, 60.0)
                            .multipleOf(0.5)
                            .defaultValue(5.0)
                    ).property("whitelist", Schemas.set(Schemas.string()))
                    .property("spawnProtection", Schemas.integer().range(0, 64).deprecated("Use the world settings."))
                    .property("enableQuery", Schemas.bool().defaultValue(false))
                    .allowExtra("\$schema")
            ).build()

    private fun readme(): String = File(property("ntschema.readme")).readText()

    private fun property(name: String): String = assertNotNull(System.getProperty(name), "the $name system property, set by the build script")

    /** The content of the first [language] fenced block of the README section that starts with [heading]. */
    private fun fencedBlock(readme: String, heading: String, language: String): String {
        val section = readme.indexOf("\n$heading\n")
        assertTrue(section >= 0, "the README has a section $heading")
        val next = readme.indexOf("\n## ", section + 1)
        val text = if (next < 0) readme.substring(section) else readme.substring(section, next)
        val fence = "\n```$language\n"
        val start = text.indexOf(fence)
        assertTrue(start >= 0, "the section $heading has a $language block")
        val end = text.indexOf("\n```", start + fence.length - 1)
        return text.substring(start + fence.length, end + 1)
    }

    /** The body of the `main` function, without its braces. */
    private fun mainBody(example: String): String {
        val lines = example.lines()
        val main = lines.indexOfFirst { it.startsWith("fun main() {") }
        val end = lines.indexOfFirst { it == "}" }
        assertTrue(main >= 0 && end > main, "the example has a main function")
        return lines.subList(main + 1, end).joinToString("\n")
    }

    /** The lines of this source file between `// README <name>: begin` and `// README <name>: end`. */
    private fun snippet(source: String, name: String): String {
        val lines = source.lines().map(String::trim)
        val begin = lines.indexOf("// README $name: begin")
        val end = lines.indexOf("// README $name: end")
        assertTrue(begin >= 0 && end > begin, "the $name snippet is marked in the test source")
        return lines.subList(begin + 1, end).joinToString("\n")
    }

    /**
     * The code without its layout: a run of whitespace between two identifier characters becomes one space, any
     * other run disappears, and a trailing comma is dropped, so that ktlint and the hand layout of the README
     * compare equal while a changed token does not.
     */
    private fun normalised(code: String): String {
        val text = code.trim()
        return Regex("\\s+")
            .replace(text) { match ->
                if (isIdentifierPart(text[match.range.first - 1]) && isIdentifierPart(text[match.range.last + 1])) " " else ""
            }.replace(",)", ")")
    }

    private fun isIdentifierPart(character: Char): Boolean = character.isLetterOrDigit() || character == '_' || character == '$'
}
