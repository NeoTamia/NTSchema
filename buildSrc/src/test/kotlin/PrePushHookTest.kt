import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Runs `.githooks/pre-push` through real `git push`es to a scratch remote, with a fake `gradlew` that
 * records where it runs, on which commit and with which git variables, and fails when the commit holds
 * a file named `red`.
 */
class PrePushHookTest {
    @TempDir
    lateinit var root: File

    private lateinit var work: File
    private lateinit var remote: File
    private lateinit var log: File
    private lateinit var tmp: File

    /** One call of the fake `gradlew`. */
    private data class Run(
        val directory: String,
        val commit: String,
        val arguments: String,
        val gitDir: String,
        val gitIndexFile: String,
        val gitWorkTree: String
    )

    @BeforeEach
    fun createTheRepositories() {
        ScratchGit.assumeAvailable("git", "--version")
        ScratchGit.assumeAvailable("bash", "--version")
        log = root.resolve("gradlew.log")
        tmp = root.resolve("tmp").apply { mkdirs() }
        remote = root.resolve("remote.git")
        ScratchGit.git(root, "init", "--quiet", "--bare", remote.path)
        work = ScratchGit.init(root.resolve("work"))

        val hook = work.resolve(".githooks/pre-push")
        hook.parentFile.mkdirs()
        File(System.getProperty("ntschema.prePushHook")).copyTo(hook)
        hook.setExecutable(true)
        work.resolve("gradlew").apply {
            writeText(
                """
                |#!/bin/sh
                |printf '%s|%s|%s|%s|%s|%s\n' "${'$'}(pwd -P)" "${'$'}(git rev-parse HEAD)" "${'$'}*" \
                |    "${'$'}{GIT_DIR-unset}" "${'$'}{GIT_INDEX_FILE-unset}" "${'$'}{GIT_WORK_TREE-unset}" >> "${'$'}FAKE_GRADLEW_LOG"
                |[ ! -e red ]
                |
                """.trimMargin()
            )
            setExecutable(true)
        }
        ScratchGit.git(work, "add", ".githooks/pre-push", "gradlew")
        ScratchGit.git(work, "commit", "--quiet", "-m", "hook")
        ScratchGit.git(work, "config", "--local", "core.hooksPath", ".githooks")
        ScratchGit.git(work, "remote", "add", "origin", remote.path)
    }

    @Test
    fun checksACleanHeadInPlace() {
        push("origin", "main").assertSucceeded()

        assertEquals(listOf(Run(work.canonicalPath, head(), "--quiet check", "unset", "unset", "unset")), runs())
        assertNoTemporaryWorktree()
    }

    @Test
    fun checksADirtyTreeInATemporaryWorktree() {
        work.resolve("README").appendText("not committed\n")

        push("origin", "main").assertSucceeded()

        val run = runs().single()
        assertEquals(head(), run.commit)
        assertNotEquals(work.canonicalPath, run.directory, "not in the working tree, whose change the push does not send")
        assertFalse(File(run.directory).exists(), "the temporary worktree is removed")
        assertNoTemporaryWorktree()
    }

    @Test
    fun checksACommitThatIsNotHeadInATemporaryWorktreeWithoutTheVariablesOfThePush() {
        val other = commitOn("other")
        // Pushing with GIT_DIR set, as git may do from a linked worktree: the build of the temporary
        // worktree must still see its own commit.
        val gitDir = ScratchGit.git(work, "rev-parse", "--absolute-git-dir")

        push("origin", "other", extra = mapOf("GIT_DIR" to gitDir, "GIT_INDEX_FILE" to "$gitDir/index")).assertSucceeded()

        val run = runs().single()
        assertEquals(Run(run.directory, other, "--quiet check", "unset", "unset", "unset"), run)
        assertNotEquals(work.canonicalPath, run.directory)
        assertEquals("", ScratchGit.git(work, "status", "--porcelain"), "the index of the push is left as it was")
        assertNoTemporaryWorktree()
    }

    @Test
    fun checksADistinctCommitOnce() {
        ScratchGit.git(work, "branch", "copy")

        push("origin", "main", "copy").assertSucceeded()

        assertEquals(1, runs().size)
    }

    @Test
    fun skipsADeletion() {
        commitOn("other")
        push("--no-verify", "origin", "other").assertSucceeded()

        push("origin", "--delete", "other").assertSucceeded()

        assertEquals(emptyList(), runs())
    }

    @Test
    fun checksATagOfACommitNoRemoteBranchContains() {
        val side = commitOn("side")
        ScratchGit.git(work, "tag", "--annotate", "-m", "release", "v1", "side")

        push("origin", "v1").assertSucceeded()

        assertEquals(listOf(side), runs().map(Run::commit), "the annotated tag is checked through its commit")
        assertNoTemporaryWorktree()
    }

    @Test
    fun skipsATagOfACommitARemoteBranchContains() {
        push("--no-verify", "origin", "main").assertSucceeded()
        ScratchGit.git(work, "tag", "v1")

        push("origin", "v1").assertSucceeded()

        assertEquals(emptyList(), runs())
    }

    @Test
    fun skipsATagThatNamesNoCommit() {
        ScratchGit.git(work, "tag", "tree", "HEAD^{tree}")

        push("origin", "tree").assertSucceeded()

        assertEquals(emptyList(), runs())
    }

    @Test
    fun blocksAPushWhoseCheckFails() {
        work.resolve("red").writeText("the build refuses this commit\n")
        ScratchGit.git(work, "add", "red")
        ScratchGit.git(work, "commit", "--quiet", "-m", "red")

        val result = push("origin", "main")

        assertNotEquals(0, result.exitCode, result.output)
        assertEquals(1, runs().size)
        assertFalse(ScratchGit.run(remote, "git", "rev-parse", "--verify", "--quiet", "refs/heads/main").exitCode == 0, "the remote did not receive main")
    }

    @Test
    fun blocksATagWhoseCheckFails() {
        ScratchGit.git(work, "tag", "v1", commitOn("red"))

        val result = push("origin", "v1")

        assertNotEquals(0, result.exitCode, result.output)
        assertFalse(ScratchGit.run(remote, "git", "rev-parse", "--verify", "--quiet", "refs/tags/v1").exitCode == 0, "the remote did not receive v1")
        assertNoTemporaryWorktree()
    }

    private fun push(vararg arguments: String, extra: Map<String, String> = emptyMap()): ScratchGit.Result =
        ScratchGit.run(
            work,
            "git",
            "push",
            "--quiet",
            *arguments,
            extra = mapOf("FAKE_GRADLEW_LOG" to log.path, "TMPDIR" to tmp.path) + extra
        )

    private fun ScratchGit.Result.assertSucceeded() {
        assertEquals(0, exitCode, output)
    }

    private fun head(): String = ScratchGit.git(work, "rev-parse", "HEAD")

    /** Commits a file [name] on a new branch [name], then goes back to `main`, and returns the commit. */
    private fun commitOn(name: String): String {
        ScratchGit.git(work, "switch", "--quiet", "-c", name)
        work.resolve(name).writeText("$name\n")
        ScratchGit.git(work, "add", name)
        ScratchGit.git(work, "commit", "--quiet", "-m", name)
        ScratchGit.git(work, "switch", "--quiet", "main")
        return ScratchGit.git(work, "rev-parse", name)
    }

    private fun runs(): List<Run> =
        if (!log.exists()) {
            emptyList()
        } else {
            log.readLines().filter(String::isNotEmpty).map { line ->
                val fields = line.split('|')
                Run(fields[0], fields[1], fields[2], fields[3], fields[4], fields[5])
            }
        }

    private fun assertNoTemporaryWorktree() {
        val worktrees = ScratchGit.git(work, "worktree", "list", "--porcelain").lines().count { it.startsWith("worktree ") }
        assertEquals(1, worktrees, "only the main worktree is left")
        assertTrue(tmp.listFiles().isNullOrEmpty(), "the scratch directory of the hook is removed")
    }
}
