package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * Runs `scripts/install-skills.sh` from a copy of the checkout, so that a run that reaches the plugin folder changes
 * only the copy, and so that the skills can have CRLF line ends, as in a checkout with core.autocrlf=true. The test of
 * the letter case runs only where the temporary folder is case-insensitive, such as on macOS by default.
 */
class InstallSkillsCheckoutTest {
    private val root = Path.of(System.getProperty("user.dir"))

    @Test
    fun `a skills folder or catalog that is, lies in, or holds the plugin folder fails before any write`(
        @TempDir dir: Path
    ) {
        val checkout = checkout(dir.resolve("checkout"))
        val project = dir.resolve("project")
        val inCatalog = checkout(project.resolve(".model-diagram-review/rules/checkout"))
        val before = filesBelow(dir)

        val codes =
            listOf(
                installSkills(checkout.resolve(SCRIPT), checkout, listOf("plugins/model-diagram-review/skills")),
                installSkills(checkout.resolve(SCRIPT), checkout, listOf(".")),
                installSkills(inCatalog.resolve(SCRIPT), project, listOf(".claude/skills"))
            ).map { it.code }

        assertThat(codes).containsExactly(INSTALL_USAGE_ERROR, INSTALL_USAGE_ERROR, INSTALL_USAGE_ERROR)
        assertThat(filesBelow(dir)).isEqualTo(before)
    }

    @Test
    fun `a path that names the plugin folder in another letter case fails before any write`(
        @TempDir dir: Path
    ) {
        dir.resolve("probe").createFile()
        assumeTrue(dir.resolve("PROBE").exists(), "The temporary folder is case-sensitive.")
        val checkout = checkout(dir.resolve("checkout"))
        val script = checkout.resolve(SCRIPT)
        val before = filesBelow(dir)

        val codes =
            listOf(
                installSkills(script, checkout, listOf("Plugins/model-diagram-review/skills")),
                installSkills(script, dir.resolve("CHECKOUT"), listOf("plugins/model-diagram-review/skills"))
            ).map { it.code }

        assertThat(codes).containsExactly(INSTALL_USAGE_ERROR, INSTALL_USAGE_ERROR)
        assertThat(filesBelow(dir)).isEqualTo(before)
    }

    @Test
    fun `a checkout with CRLF line ends gives the same copies as one with LF line ends`(
        @TempDir dir: Path
    ) {
        val checkout = checkout(dir.resolve("checkout"))
        checkout.resolve("plugins/model-diagram-review/skills").listDirectoryEntries().forEach { skill ->
            val file = skill.resolve("SKILL.md")
            file.writeText(file.readText().replace("\n", "\r\n"))
        }
        val crlf = dir.resolve("crlf").createDirectories()
        val lf = dir.resolve("lf").createDirectories()

        val ended = installSkills(checkout.resolve(SCRIPT), crlf, listOf(".claude/skills"))
        installSkills(root.resolve(SCRIPT), lf, listOf(".claude/skills"))

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(filesBelow(crlf)).isNotEmpty().isEqualTo(filesBelow(lf))
    }

    private fun checkout(dir: Path): Path {
        root.resolve(SCRIPT).toFile().copyTo(dir.resolve(SCRIPT).toFile())
        root.resolve("plugins").toFile().copyRecursively(dir.resolve("plugins").toFile())
        return dir
    }

    private companion object {
        const val SCRIPT = "scripts/install-skills.sh"
    }
}
