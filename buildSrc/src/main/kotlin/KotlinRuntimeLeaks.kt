import groovy.json.JsonSlurper
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The leak detection of `<prefix>-kotlin-provided`, kept free of Gradle types so it can be unit
 * tested: the task and the convention plugin are only wiring around these functions.
 *
 * `<prefix>-kotlin-provided` promises that the environment provides the Kotlin runtime. Four things
 * break that promise, and each one has its own reader: a declaration on `apiElements` or
 * `runtimeElements`, the generated POM, the generated module metadata, and the resolved
 * `runtimeClasspath` (a project or a library that brings the stdlib in transitively).
 */
object KotlinRuntimeLeaks {
    const val KOTLIN_GROUP = "org.jetbrains.kotlin"

    private const val PLATFORM_CATEGORY = "platform"
    private const val ENFORCED_PLATFORM_CATEGORY = "enforced-platform"

    /**
     * A BOM carries no runtime: `platform(kotlin("bom"))` and `kotlin-bom` only align versions, and
     * the Kotlin plugin pulls one in on its own. Flagging it would make the check unusable.
     */
    fun isBom(name: String?, category: String?): Boolean =
        name == "kotlin-bom" ||
            name?.endsWith("-bom") == true ||
            category == PLATFORM_CATEGORY ||
            category == ENFORCED_PLATFORM_CATEGORY

    /** `true` when the coordinate belongs to the Kotlin group and is not a version-only BOM. */
    fun isRuntimeArtifact(group: String?, name: String?, category: String?): Boolean =
        group == KOTLIN_GROUP && name != null && !isBom(name, category)

    /**
     * Reads `/project/dependencies/dependency` only. `<dependencyManagement>`, where a
     * `constraints { … }` entry and an imported platform land, is not a dependency of the consumer.
     */
    fun pomLeaks(pom: File): List<String> {
        val document =
            DocumentBuilderFactory
                .newInstance()
                .apply {
                    isNamespaceAware = false
                    setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
                }.newDocumentBuilder()
                .parse(pom)

        val project = document.documentElement
        val dependencies = (0 until project.childNodes.length)
            .map { project.childNodes.item(it) }
            .firstOrNull { it.nodeName == "dependencies" }
            ?: return emptyList()

        return (0 until dependencies.childNodes.length).mapNotNull { index ->
            val dependency = dependencies.childNodes.item(index)
            if (dependency.nodeName != "dependency") return@mapNotNull null

            val children = dependency.childNodes
            var group: String? = null
            var artifact: String? = null
            for (childIndex in 0 until children.length) {
                val node = children.item(childIndex)
                when (node.nodeName) {
                    "groupId" -> group = node.textContent.trim()
                    "artifactId" -> artifact = node.textContent.trim()
                }
            }
            if (isRuntimeArtifact(group, artifact, null)) "${pom.name} -> $group:$artifact" else null
        }
    }

    /**
     * Reads the `dependencies` arrays of the variants only. A `dependencies` block also carries
     * `excludes` (with a `group` and a `module`), the variants carry `dependencyConstraints`, and a
     * platform shows up as a dependency of category `platform`: none of them is published as a
     * dependency of the consumer.
     */
    fun moduleMetadataLeaks(metadata: File): List<String> {
        val root = JsonSlurper().parse(metadata) as? Map<*, *> ?: return emptyList()
        val variants = root["variants"] as? List<*> ?: return emptyList()

        return variants.filterIsInstance<Map<*, *>>().flatMap { variant ->
            val variantName = variant["name"] as? String ?: "?"
            val dependencies = variant["dependencies"] as? List<*> ?: return@flatMap emptyList()
            dependencies.filterIsInstance<Map<*, *>>().mapNotNull { dependency ->
                val group = dependency["group"] as? String
                val module = dependency["module"] as? String
                val category = (dependency["attributes"] as? Map<*, *>)?.get("org.gradle.category") as? String
                if (isRuntimeArtifact(group, module, category)) {
                    "${metadata.name} ($variantName) -> $group:$module"
                } else {
                    null
                }
            }
        }
    }
}
