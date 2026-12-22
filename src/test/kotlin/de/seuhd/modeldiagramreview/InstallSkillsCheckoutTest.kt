package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/**
 * Runs `scripts/install-skills.sh` from a copy of the checkout, so that a run that reaches the plugin folder changes
 * only the copy.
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

    private fun checkout(dir: Path): Path {
        root.resolve(SCRIPT).toFile().copyTo(dir.resolve(SCRIPT).toFile())
        root.resolve("plugins").toFile().copyRecursively(dir.resolve("plugins").toFile())
        return dir
    }

    private companion object {
        const val SCRIPT = "scripts/install-skills.sh"
    }
}
