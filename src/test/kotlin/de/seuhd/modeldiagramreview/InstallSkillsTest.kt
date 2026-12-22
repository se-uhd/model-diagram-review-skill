package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteExisting
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.relativeTo
import kotlin.io.path.writeText

/**
 * Runs `scripts/install-skills.sh` on a temporary project: each copy of a skill finds the catalog from its own folder
 * and keeps the words of the skill, a second run replaces the copies, and a skills folder outside the project fails.
 */
class InstallSkillsTest {
    private val root = Path.of(System.getProperty("user.dir"))
    private val plugin = root.resolve("plugins/model-diagram-review")

    @Test
    fun `each copy of a skill finds the catalog from its own folder and keeps the words of the skill`(
        @TempDir project: Path
    ) {
        val ended = install(project, FOLDERS)

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(copies(project)).hasSize(FOLDERS.size * SKILLS).allSatisfy { copy ->
            val source = plugin.resolve("skills/${copy.parent.name}/SKILL.md").readText()
            val text = copy.readText()
            val paths = SKILL_DIR_PATH.findAll(text).map { copy.parent.resolve(it.groupValues[1]).normalize() }
            assertThat(paths.toList()).isNotEmpty().allSatisfy { file ->
                assertThat(file).isRegularFile().startsWith(project)
                assertThat(file).hasSameTextualContentAs(plugin.resolve("rules").resolve(file.name))
            }
            assertThat(words(text)).isEqualTo(words(source))
            assertThat(text.lines() - source.lines().toSet()).allSatisfy {
                assertThat(it).hasSizeLessThanOrEqualTo(MAX_LINE)
            }
        }
    }

    @Test
    fun `a second run replaces the copies of the skills and of the catalog`(
        @TempDir project: Path
    ) {
        install(project, FOLDERS)
        val first = files(project)
        val copy = project.resolve(".claude/skills/write-statecharts")
        copy.resolve("SKILL.md").writeText("edited")
        copy.resolve("notes.md").writeText("a file of an earlier version")
        project.resolve(".model-diagram-review/rules/models.toml").deleteExisting()

        val ended = install(project, FOLDERS)

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(files(project)).isEqualTo(first)
    }

    @Test
    fun `a skills folder outside the project fails before the script writes a file`(
        @TempDir project: Path
    ) {
        val outside = listOf("../skills", "/tmp/skills", ".claude/../../skills")

        assertThat(outside.map { install(project, listOf(".claude/skills", it)).code }).containsOnly(USAGE_ERROR)
        assertThat(project.listDirectoryEntries()).isEmpty()
    }

    private fun install(
        project: Path,
        folders: List<String>
    ): Ended =
        ProcessBuilder(listOf("sh", "${root.resolve("scripts/install-skills.sh")}", "$project") + folders)
            .finish(HANG_SECONDS)

    private fun copies(project: Path): List<Path> =
        Files.walk(project).use { files -> files.filter { it.name == "SKILL.md" }.toList() }

    private fun files(project: Path): Map<String, String> =
        Files.walk(project).use { files ->
            files.filter { it.isRegularFile() }.toList().associate { "${it.relativeTo(project)}" to it.readText() }
        }

    private fun words(text: String): List<String> =
        text.replace(SKILL_DIR_PATH, "<catalog>").split(Regex("\\s+")).filter { it.isNotEmpty() }

    private companion object {
        const val SKILLS = 2
        const val MAX_LINE = 120
        const val USAGE_ERROR = 2
        val FOLDERS = listOf(".claude/skills", "course skills")
        val SKILL_DIR_PATH = Regex("""<skill-dir>/([^`\s]+)""")
    }
}
