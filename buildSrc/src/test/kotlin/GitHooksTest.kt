import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
