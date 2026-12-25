package re.neotamia.schema.kotlin

import re.neotamia.schema.SchemaDocument
import re.neotamia.schema.write.Dialect
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.lang.reflect.Modifier
import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The Kotlin snippets of the README, run as they are written.
 *
 * Each snippet sits in this file between a `// README <name>: begin` and a `// README <name>: end` comment.
 * The build passes the path of the README and of this source file as the `ntschema.readme` and
 * `ntschema.readmeTest` system properties (both inputs of the test task), and [theReadmeShowsTheCodeThisTestRuns]
 * compares each snippet with its fenced block of the README, whitespace outside the literals aside, and the
 * imports of the example with the ones its code needs. The other test runs them: the DSL example writes, in
 * both dialects, the `readme-example` golden files of the core, which pin the output of the Java example of
 * the README, read from the folder the build script passes as the `goldenFolder` system property, and prints
 * the report the README shows; the dialect snippet writes both dialects.
 */
class ReadmeExampleTest {
    internal companion object {
        /**
         * The name of the golden files of the README example: `DslEquivalenceTest` counts it apart from its
         * cases, since this class compares the DSL with them.
         */
        const val GOLDEN_CASE: String = "readme-example"

        private val IMPORT = Regex("import ([\\w.]+)")
        private val IMPORT_LINE = Regex("import\\s.*")
    }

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

            assertEquals(golden("draft-07"), json, "the draft-07 text of the Java example")
            assertEquals(golden("2020-12"), doc.toJson(Dialect.DRAFT_2020_12), "the 2020-12 text of the Java example")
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
        val example = fencedBlock(readme, "## Example", "kotlin")
        assertEquals(normalised(mainBody(example)), normalised(snippet(source, "example")), "the example")
        assertEquals(importsNeededBy(snippet(source, "example"), source), importsOf(example), "the imports of the example")
        assertEquals(
            normalised(fencedBlock(readme, "## Choose the dialect", "kotlin")),
            normalised(snippet(source, "dialect")),
            "the dialect"
        )
    }

    @Test
    fun theImportsOfTheReadmeAreReadOneTypeAtATime() {
        assertEquals(listOf("a.B", "c.D"), importsOf("import c.D\nval x = 1\nimport a.B"))
        assertFailsWith<AssertionError>("a wildcard is not skipped") { importsOf("import a.B\nimport no.such.packagename.*") }
        assertFailsWith<AssertionError>("nor an alias") { importsOf("import a.B as C") }
        assertFailsWith<AssertionError>("nor an import followed by a tab") { importsOf("import\ta.B") }
    }

    @Test
    fun theNormalisationKeepsTheLineFeedThatEndsALineComment() {
        val code = "val draft07 = doc.toJson() // Dialect.DRAFT_07\nval draft2020 = doc.toJson(Dialect.DRAFT_2020_12)"

        assertEquals(
            normalised(code),
            normalised("val draft07 = doc.toJson()   //  Dialect.DRAFT_07  \n\n    val draft2020 =\n doc.toJson(Dialect.DRAFT_2020_12,)"),
            "the layout aside"
        )
        assertNotEquals(
            normalised(code),
            normalised("val draft07 = doc.toJson() // Dialect.DRAFT_07 val draft2020 = doc.toJson(Dialect.DRAFT_2020_12)"),
            "a declaration moved into the comment"
        )
        assertEquals("val a=1//don't,)\nval b=2", normalised("val a = 1 // don't, )\nval b = 2"), "a quote and a comma inside a comment")
        assertNotEquals(normalised("val a = 1\nval b = 2"), normalised("val a = 1 val b = 2"), "two statements joined on one line")
        assertNotEquals(
            normalised("val json = doc.toJson()\nval config = 1"),
            normalised("val json = doc.toJson() val config = 1"),
            "nor after a call"
        )
        assertEquals(
            normalised("val doc =\n    schema {\n        int(\"a\")\n            .build()\n    }"),
            normalised("val doc = schema {\n    int(\"a\").build()\n}"),
            "a wrapped expression goes on"
        )
        assertNotEquals(
            normalised("define(\n    obj {\n        property(\"a\", string())\n        property(\"b\", string())\n    },\n)"),
            normalised("define(obj { property(\"a\", string()) property(\"b\", string()) })"),
            "nor two statements of a block passed as an argument"
        )
        assertNotEquals(normalised("val a = b!!\nval c = 1"), normalised("val a = b!! val c = 1"), "nor after a non-null assertion")
        assertNotEquals(normalised("i++\nfoo()"), normalised("i++ foo()"), "nor after an increment")
        assertNotEquals(normalised("var a: String?\nfoo()"), normalised("var a: String? foo()"), "nor after a nullable type")
        assertNotEquals(normalised("val a: List<String>\nfoo()"), normalised("val a: List<String> foo()"), "nor after a type argument")
        assertEquals(normalised("list.map { it ->\n    it + 1\n}"), normalised("list.map { it -> it + 1 }"), "an arrow goes on")
    }

    private fun assertDialects(doc: SchemaDocument, json: String) {
        // README dialect: begin
        val draft07 = doc.toJson() // Dialect.DRAFT_07
        val draft2020 = doc.toJson(Dialect.DRAFT_2020_12)
        // README dialect: end

        assertEquals(json, draft07, "draft-07 is the default dialect")
        assertTrue(draft2020.contains("\"\$defs\""), "the definitions under \$defs")
    }

    /** The golden file of the README example of the core in [dialect]. */
    private fun golden(dialect: String): String {
        val file = File(property("goldenFolder"), "$GOLDEN_CASE.$dialect.json")
        assertTrue(file.isFile, "the golden file $file exists")
        return file.readText()
    }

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
        assertTrue(end >= 0, "the $language block of the section $heading has a closing fence")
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
     * The imports of a README block, sorted: the qualified names its `import` lines name. An `import` line this
     * cannot read, such as a wildcard or an alias, fails rather than being skipped, since the comparison would then
     * miss it.
     */
    private fun importsOf(block: String): List<String> =
        block
            .lines()
            .map(String::trim)
            .filter { IMPORT_LINE.matches(it) }
            .map { IMPORT.matchEntire(it)?.groupValues?.get(1) ?: fail("the README imports one type by its qualified name: $it") }
            .sorted()

    /**
     * The imports a snippet of this file needs, sorted: each name of its code, outside the literals, that this
     * file imports, or that names a top-level function of this package (the DSL entry point and the extensions,
     * which this file reaches without an import). The README must import exactly these: a missing one would
     * not compile, and an extra one, or one of the wrong package, would lie.
     */
    private fun importsNeededBy(snippet: String, source: String): List<String> {
        val imported = source
            .lines()
            .mapNotNull { IMPORT.matchEntire(it)?.groupValues?.get(1) }
            .associateBy { it.substringAfterLast('.') }
        val topLevel = topLevelFunctions()
        return Regex("\\b\\w+")
            .findAll(withoutLiterals(snippet))
            .map { it.value }
            .mapNotNull { name -> imported[name] ?: if (name in topLevel) "${javaClass.packageName}.$name" else null }
            .toSortedSet()
            .toList()
    }

    /**
     * The names of the public top-level functions of this package: the static methods of its file facades
     * (`<File>Kt` classes), read from the folder of the compiled main classes.
     */
    private fun topLevelFunctions(): Set<String> {
        val location = File(
            DocumentScope::class.java.protectionDomain.codeSource.location
                .toURI()
        )
        val folder = File(location, javaClass.packageName.replace('.', '/'))
        assertTrue(folder.isDirectory, "the main classes of the DSL are a folder: $folder")
        return folder
            .listFiles()
            .orEmpty()
            .filter { it.name.endsWith("Kt.class") }
            .map { Class.forName("${javaClass.packageName}.${it.name.removeSuffix(".class")}", false, javaClass.classLoader) }
            .flatMap { facade -> facade.declaredMethods.filter { Modifier.isPublic(it.modifiers) && Modifier.isStatic(it.modifiers) } }
            .map { it.name }
            .filterNot { '$' in it }
            .toSet()
    }

    /** The code with the content of each string and character literal removed, so that a word inside one is not read as a name. */
    private fun withoutLiterals(code: String): String {
        val out = StringBuilder()
        var index = 0
        while (index < code.length) {
            val character = code[index]
            out.append(character)
            if (character == '"' || character == '\'') {
                index = literalEnd(code, index)
                out.append(character)
            }
            index++
        }
        return out.toString()
    }

    /** The index of the quote that closes the literal opened at [start], a backslash escaping the character after it. */
    private fun literalEnd(code: String, start: Int): Int {
        val quote = code[start]
        var index = start + 1
        while (code[index] != quote) {
            index += if (code[index] == '\\') 2 else 1
        }
        return index
    }

    /**
     * The code without its layout: outside the string and character literals, a run of whitespace that ends a
     * `//` comment becomes one line feed, a run between two identifier characters becomes one space, any other
     * run disappears, and a trailing comma is dropped, so that ktlint and the hand layout of the README compare
     * equal while a changed token, a changed space inside a literal, or code moved into a comment, does not. A
     * quote inside a comment opens no literal. A line feed at the top level or directly in a block (not inside
     * parentheses or brackets, even when the block itself is an argument) that the line around it does not
     * continue (no binary operator, dot, comma, arrow or opening bracket before it, no dot, operator or closing
     * bracket after it) ends a statement and becomes a `;`, so that two statements joined on one line, which
     * Kotlin does not compile, differ from the same two on their own lines. This is stricter than Kotlin: a valid
     * layout ktlint would not write, such as `else` or an infix call on the next line, also differs, and fails the
     * comparison loudly.
     */
    private fun normalised(code: String): String {
        val text = code.trim()
        val out = StringBuilder()
        var comment = false
        val open = ArrayDeque<Char>()
        var index = 0
        while (index < text.length) {
            val character = text[index]
            when {
                character.isWhitespace() -> {
                    var end = index
                    while (text[end].isWhitespace()) end++
                    val lineFeed = '\n' in text.substring(index, end)
                    if (comment && lineFeed) {
                        out.append('\n')
                        comment = false
                    } else if (!comment && lineFeed && open.lastOrNull().let { it == null || it == '{' } && endsStatement(text, index, text[end])) {
                        out.append(';')
                    } else if (isIdentifierPart(text[index - 1]) && isIdentifierPart(text[end])) {
                        out.append(' ')
                    }
                    index = end
                }

                !comment && (character == '"' || character == '\'') -> {
                    val end = literalEnd(text, index)
                    out.append(text, index, end + 1)
                    index = end + 1
                }

                !comment && character == ',' && nextNonBlank(text, index + 1) == ')' -> {
                    index++
                }

                else -> {
                    comment = comment || text.startsWith("//", index)
                    if (!comment && character in "([{") open.addLast(character)
                    if (!comment && character in ")]}") open.removeLastOrNull()
                    out.append(character)
                    index++
                }
            }
        }
        return out.toString()
    }

    /**
     * Whether the line feed in the whitespace that starts at [at] ends a statement rather than wrapping one: `++`,
     * `--`, `!!` and the end of a block comment end one, an arrow or a binary operator before it, or a dot, an
     * operator or a closing bracket after it, wrap it.
     */
    private fun endsStatement(text: String, at: Int, after: Char): Boolean {
        val pair = text.substring(maxOf(0, at - 2), at)
        if (pair in setOf("++", "--", "!!", "*/")) return true
        return pair != "->" && text[at - 1] !in "=+-*/%,.([{&|:" && after !in ".)]}?:&|=*/%<>"
    }

    private fun nextNonBlank(text: String, from: Int): Char? = text.substring(from).firstOrNull { !it.isWhitespace() }

    private fun isIdentifierPart(character: Char): Boolean = character.isLetterOrDigit() || character == '_' || character == '$'
}
