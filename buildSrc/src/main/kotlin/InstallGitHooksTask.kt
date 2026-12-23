import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import java.io.File
import javax.inject.Inject

/** What `installGitHooks` does with a clone, decided from what git answered. */
sealed interface GitHooksDecision {
    /** Points `core.hooksPath` at the hooks, replacing [replaced] when one was set and forced away. */
    data class Install(
        val replaced: String?
    ) : GitHooksDecision

    /** `core.hooksPath` already points at the hooks of the project: nothing to write. */
    data object AlreadyInstalled : GitHooksDecision

    /** Another `core.hooksPath` is set, local or global: it is left alone without `-Pforce`, and the task fails. */
    data class KeepOther(
        val current: String
    ) : GitHooksDecision

    /** The clone is not the one of this project: nothing is written, and the build says why. */
    data class Refuse(
        val reason: String
    ) : GitHooksDecision
}

/**
 * The decision of `installGitHooks`, plain Kotlin: it reads the state it is given and calls no git.
 *
 * `core.hooksPath` is written relative, `.githooks`: git resolves a relative hooks path against the
 * root of the work tree that runs the hook, so one setting of the clone serves every linked
 * worktree, each with the hooks of its own checkout.
 */
object GitHooks {
    /** The directory of the hooks, relative to the root of the project, as `core.hooksPath` holds it. */
    const val DIRECTORY = ".githooks"

    /**
     * Decides what to do with the clone.
     *
     * The hooks are already installed when `core.hooksPath` names the `.githooks` of this project, written
     * relative (resolved against the root of the work tree, as git does) or absolute.
     *
     * @param projectDir the root directory of this Gradle build
     * @param topLevel what `git rev-parse --show-toplevel` answered, `null` outside a work tree
     * @param currentHooksPath the effective `core.hooksPath` (any scope), `null` when unset
     * @param force whether a different `core.hooksPath` may be replaced
     */
    fun decide(projectDir: File, topLevel: File?, currentHooksPath: String?, force: Boolean): GitHooksDecision {
        if (topLevel == null) {
            return GitHooksDecision.Refuse("$projectDir is not inside a git work tree: there is no clone to install the hooks in.")
        }
        if (topLevel.canonicalFile != projectDir.canonicalFile) {
            return GitHooksDecision.Refuse(
                "The git work tree is $topLevel, not the root of this project ($projectDir): the project is vendored " +
                    "or included in another build, and the hooks of that repository are not this build's to change."
            )
        }
        val current = currentHooksPath?.trim().orEmpty()
        return when {
            current.isEmpty() -> GitHooksDecision.Install(replaced = null)
            namesTheHooksOf(projectDir, current) -> GitHooksDecision.AlreadyInstalled
            force -> GitHooksDecision.Install(replaced = current)
            else -> GitHooksDecision.KeepOther(current)
        }
    }

    /**
     * The reason the task fails when it keeps another `core.hooksPath`.
     *
     * @param current the `core.hooksPath` that is kept
     */
    fun keepOtherReason(current: String): String =
        "core.hooksPath is already set to '$current' (see `git config --show-origin core.hooksPath`): it is left alone. " +
            "Run `./gradlew installGitHooks -Pforce` to point this clone at $DIRECTORY instead."

    private fun namesTheHooksOf(projectDir: File, hooksPath: String): Boolean =
        projectDir.resolve(hooksPath).canonicalFile == projectDir.resolve(DIRECTORY).canonicalFile
}

/**
 * Points git at the hooks of the project (`.githooks`) for this clone, on request only.
 *
 * Never wired to another task: writing the configuration of a clone is the contributor's decision,
 * taken once with `./gradlew installGitHooks`. The task refuses a clone whose root is not the root of
 * this build, and fails rather than replace a different `core.hooksPath` unless `-Pforce` is given.
 *
 * Everything it reads comes from its properties and git, so it stays configuration-cache compatible.
 */
abstract class InstallGitHooksTask : DefaultTask() {
    /** The root directory of the build, where `.githooks` lives. */
    @get:Internal
    abstract val projectDirectory: DirectoryProperty

    /** Replaces a different `core.hooksPath` instead of keeping it. */
    @get:Internal
    abstract val force: Property<Boolean>

    /** Runs git. */
    @get:Inject
    abstract val execOperations: ExecOperations

    init {
        group = "build setup"
        description = "Points core.hooksPath at .githooks for this clone (-Pforce replaces another hooks path)."
    }

    /** Applies the decision of [GitHooks.decide]. */
    @TaskAction
    fun install() {
        val dir = projectDirectory.get().asFile
        val topLevel = git(dir, "rev-parse", "--show-toplevel")?.let(::File)
        val current = git(dir, "config", "--get", "core.hooksPath")
        when (val decision = GitHooks.decide(dir, topLevel, current, force.getOrElse(false))) {
            is GitHooksDecision.Refuse -> {
                throw GradleException(decision.reason)
            }

            GitHooksDecision.AlreadyInstalled -> {
                logger.lifecycle("core.hooksPath already points at ${GitHooks.DIRECTORY}: nothing to do.")
            }

            is GitHooksDecision.KeepOther -> {
                throw GradleException(GitHooks.keepOtherReason(decision.current))
            }

            is GitHooksDecision.Install -> {
                git(dir, "config", "--local", "core.hooksPath", GitHooks.DIRECTORY)
                    ?: throw GradleException("git refused to set core.hooksPath in $dir.")
                decision.replaced?.let { logger.warn("core.hooksPath was '$it': replaced, as -Pforce asked.") }
                logger.lifecycle("core.hooksPath now points at ${GitHooks.DIRECTORY}: the hooks run in every worktree of this clone.")
            }
        }
    }

    private fun git(dir: File, vararg arguments: String): String? {
        val output = ByteArrayOutputStream()
        val result =
            try {
                execOperations.exec {
                    commandLine("git", *arguments)
                    workingDir = dir
                    isIgnoreExitValue = true
                    standardOutput = output
                    errorOutput = ByteArrayOutputStream()
                }
            } catch (e: Exception) {
                throw GradleException("git could not be run: ${e.message}", e)
            }
        return if (result.exitValue == 0) output.toString().trim() else null
    }
}
