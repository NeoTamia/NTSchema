import org.gradle.api.GradleException
import org.gradle.testfixtures.ProjectBuilder
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class GitHooksTest {
    private val root: File = Files.createTempDirectory("git-hooks").toFile()

    @AfterTest
    fun cleanUp() {
        root.deleteRecursively()
    }

    @Test
    fun installsInAFreshCloneOfTheProject() {
        assertEquals(GitHooksDecision.Install(replaced = null), GitHooks.decide(root, root, null, force = false))
        assertEquals(GitHooksDecision.Install(replaced = null), GitHooks.decide(root, root, "  ", force = false))
    }

    @Test
    fun doesNothingWhenTheHooksAreAlreadyThere() {
        listOf(".githooks", "./.githooks", ".githooks/").forEach { current ->
            assertEquals(GitHooksDecision.AlreadyInstalled, GitHooks.decide(root, root, current, force = false), current)
        }
    }

    @Test
    fun keepsAnotherHooksPathUnlessForced() {
        assertEquals(GitHooksDecision.KeepOther("/home/me/hooks"), GitHooks.decide(root, root, "/home/me/hooks", force = false))
        assertEquals(GitHooksDecision.Install(replaced = "/home/me/hooks"), GitHooks.decide(root, root, "/home/me/hooks", force = true))
    }

    @Test
    fun refusesAWorkTreeThatIsNotTheProject() {
        val vendored = root.resolve("vendor/NTSchema").apply { mkdirs() }

        val decision = assertIs<GitHooksDecision.Refuse>(GitHooks.decide(vendored, root, null, force = true))
        assertTrue(decision.reason.contains("vendored"), decision.reason)
    }

    @Test
    fun refusesADirectoryOutsideAnyWorkTree() {
        assertIs<GitHooksDecision.Refuse>(GitHooks.decide(root, null, null, force = true))
    }

    @Test
    fun comparesTheCanonicalDirectories() {
        val sub = root.resolve("sub").apply { mkdirs() }

        assertEquals(GitHooksDecision.AlreadyInstalled, GitHooks.decide(sub.resolve(".."), root, ".githooks", force = false))
    }

    @Test
    fun recognisesAnAbsolutePathToTheHooksOfTheProject() {
        val hooks = root.resolve(".githooks").apply { mkdirs() }

        assertEquals(GitHooksDecision.AlreadyInstalled, GitHooks.decide(root, root, hooks.absolutePath, force = false))
        assertEquals(GitHooksDecision.AlreadyInstalled, GitHooks.decide(root, root, "${root.absolutePath}/sub/../.githooks/", force = false))
    }

    @Test
    fun keepsAnAbsolutePathToTheHooksOfAnotherClone() {
        val other = root.resolve("other/.githooks").apply { mkdirs() }

        assertEquals(GitHooksDecision.KeepOther(other.absolutePath), GitHooks.decide(root, root, other.absolutePath, force = false))
    }

    @Test
    fun failsTheTaskWhenItKeepsAnotherHooksPath() {
        ScratchGit.assumeAvailable("git", "--version")
        val clone = ScratchGit.init(root.resolve("clone"))
        ScratchGit.git(clone, "config", "--local", "core.hooksPath", "/elsewhere/hooks")
        val project = ProjectBuilder.builder().withProjectDir(clone).build()
        val task =
            project.tasks.register("installGitHooks", InstallGitHooksTask::class.java) {
                projectDirectory.set(project.layout.projectDirectory)
                force.set(false)
            }

        val failure = assertFailsWith<GradleException> { task.get().install() }

        assertEquals(GitHooks.keepOtherReason("/elsewhere/hooks"), failure.message)
        assertTrue(failure.message!!.contains("-Pforce"), failure.message)
        assertEquals("/elsewhere/hooks", ScratchGit.git(clone, "config", "--get", "core.hooksPath"), "the hooks path is left alone")
    }
}
