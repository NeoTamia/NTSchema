import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.util.concurrent.TimeUnit

/** Runs git, and the shell, in scratch repositories of the tests, isolated from the clone that runs them. */
object ScratchGit {
    /** Skips the test when [command] cannot be run on this machine. */
    fun assumeAvailable(vararg command: String) {
        val available =
            try {
                ProcessBuilder(*command).redirectErrorStream(true).start().run {
                    inputStream.readAllBytes()
                    waitFor(30, TimeUnit.SECONDS) && exitValue() == 0
                }
            } catch (_: Exception) {
                false
            }
        assumeTrue(available, "`${command.joinToString(" ")}` is not available")
    }

    /**
     * The environment of a scratch command: no variable of the git that may run the tests (a hook sets
     * `GIT_DIR`), no global or system configuration, and a fixed identity.
     */
    fun environment(base: Map<String, String>): MutableMap<String, String> {
        val environment = base.filterKeys { !it.startsWith("GIT_") }.toMutableMap()
        environment["GIT_CONFIG_GLOBAL"] = "/dev/null"
        environment["GIT_CONFIG_NOSYSTEM"] = "1"
        environment["GIT_AUTHOR_NAME"] = "Test"
        environment["GIT_AUTHOR_EMAIL"] = "test@example.com"
        environment["GIT_COMMITTER_NAME"] = "Test"
        environment["GIT_COMMITTER_EMAIL"] = "test@example.com"
        return environment
    }

    /** What a command answered. */
    data class Result(
        val exitCode: Int,
        val output: String
    )

    /**
     * Runs [command] in [dir], with the variables of [extra] on top of [environment] and nothing on its
     * standard input, and returns its exit code and output.
     */
    fun run(dir: File, vararg command: String, extra: Map<String, String> = emptyMap()): Result {
        val builder = ProcessBuilder(*command).directory(dir).redirectErrorStream(true)
        val environment = environment(builder.environment())
        environment.putAll(extra)
        builder.environment().clear()
        builder.environment().putAll(environment)
        val process = builder.start()
        process.outputStream.close()
        val output = process.inputStream.readAllBytes().decodeToString()
        check(process.waitFor(120, TimeUnit.SECONDS)) { "`${command.joinToString(" ")}` did not finish" }
        return Result(process.exitValue(), output)
    }

    /** Runs git in [dir] and returns its trimmed output, failing the test when git fails. */
    fun git(dir: File, vararg arguments: String): String {
        val result = run(dir, "git", *arguments)
        check(result.exitCode == 0) { "git ${arguments.joinToString(" ")} failed: ${result.output}" }
        return result.output.trim()
    }

    /** Creates a repository in [dir] with one commit on `main`. */
    fun init(dir: File): File {
        dir.mkdirs()
        git(dir, "init", "--quiet", "--initial-branch=main")
        dir.resolve("README").writeText("scratch\n")
        git(dir, "add", "README")
        git(dir, "commit", "--quiet", "-m", "initial")
        return dir
    }
}
