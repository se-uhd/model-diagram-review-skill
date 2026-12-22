package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.isSymbolicLink
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText

/**
 * Runs `scripts/install-skills.sh` on a temporary project: each copy of a skill finds the catalog of the project from
 * its own folder and keeps the other words of the skill, and a second run replaces the copies. A skills folder outside
 * the project and a symbolic link on the way to a skills folder or to the catalog fail before the script writes a file.
 */
class InstallSkillsTest {
    private val root = Path.of(System.getProperty("user.dir"))
    private val plugin = root.resolve("plugins/model-diagram-review")
    private val script = root.resolve("scripts/install-skills.sh")

    @Test
    fun `each copy of a skill names the catalog of the project at a path that resolves from its own folder`(
        @TempDir project: Path
    ) {
        val ended = installSkills(script, project, FOLDERS)

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(copies(project)).hasSize(FOLDERS.size * SKILLS).allSatisfy { copy ->
            val source = plugin.resolve("skills/${copy.parent.name}/SKILL.md").readText()
            val text = copy.readText()
            val paths = SKILL_DIR_PATH.findAll(text).map { copy.parent.resolve(it.groupValues[1]).normalize() }
            assertThat(paths.toList()).isNotEmpty().allSatisfy { file ->
                assertThat(file).isRegularFile().startsWith(project)
                assertThat(file).hasSameTextualContentAs(plugin.resolve("rules").resolve(file.name))
            }
            assertThat(text).doesNotContain("of the plugin")
            assertThat(words(text)).isEqualTo(words(source.replace(OF_THE_PLUGIN, "$1 of the project")))
            assertThat(text.lines() - source.lines().toSet()).allSatisfy {
                assertThat(it).hasSizeLessThanOrEqualTo(MAX_LINE)
            }
        }
    }

    @Test
    fun `a second run replaces the copies of the skills and of the catalog`(
        @TempDir project: Path
    ) {
        installSkills(script, project, FOLDERS)
        val first = filesBelow(project)
        val copy = project.resolve(".claude/skills/write-statecharts")
        copy.resolve("SKILL.md").writeText("edited")
        copy.resolve("notes.md").writeText("a file of an earlier version")
        project.resolve(".model-diagram-review/rules/models.toml").deleteExisting()

        val ended = installSkills(script, project, FOLDERS)

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(filesBelow(project)).isEqualTo(first)
    }

    @Test
    fun `a skills folder outside the project fails before the script writes a file`(
        @TempDir project: Path
    ) {
        val outside = listOf("../skills", "/tmp/skills", ".claude/../../skills")

        assertThat(outside.map { installSkills(script, project, listOf(".claude/skills", it)).code })
            .containsOnly(INSTALL_USAGE_ERROR)
        assertThat(project.listDirectoryEntries()).isEmpty()
    }

    @Test
    fun `a link on the way to a skills folder fails, and the files behind the link stay unchanged`(
        @TempDir dir: Path
    ) {
        val skill = dir.resolve("outside/home-claude/skills/write-statecharts").createDirectories()
        skill.resolve("SKILL.md").writeText("a skill of the user")
        skill.resolve("notes.md").writeText("a file of another tool")
        val outward = dir.resolve("outward").createDirectories()
        Files.createSymbolicLink(outward.resolve(".claude"), dir.resolve("outside/home-claude"))
        val inward = dir.resolve("inward").also { it.resolve(".claude/skills").createDirectories() }
        Files.createSymbolicLink(inward.resolve("skills"), Path.of(".claude/skills"))
        val before = filesBelow(dir)

        val codes =
            listOf(
                installSkills(script, outward, listOf(".claude/skills")),
                installSkills(script, inward, listOf("skills"))
            ).map { it.code }

        assertThat(codes).containsExactly(INSTALL_USAGE_ERROR, INSTALL_USAGE_ERROR)
        assertThat(filesBelow(dir)).isEqualTo(before)
    }

    @Test
    fun `a link on the way to the catalog fails, and the files behind the link stay unchanged`(
        @TempDir dir: Path
    ) {
        val shared = dir.resolve("outside/shared/rules").createDirectories()
        shared.resolve("keep.toml").writeText("a file of another tool")
        val project = dir.resolve("project").createDirectories()
        Files.createSymbolicLink(project.resolve(".model-diagram-review"), dir.resolve("outside/shared"))
        val before = filesBelow(dir)

        val ended = installSkills(script, project, listOf(".claude/skills"))

        assertThat(ended.code).isEqualTo(INSTALL_USAGE_ERROR)
        assertThat(filesBelow(dir)).isEqualTo(before)
    }

    @Test
    fun `a link at a copy of a skill gives way to a folder, and the files behind the link stay unchanged`(
        @TempDir dir: Path
    ) {
        val elsewhere = dir.resolve("elsewhere/write-statecharts").createDirectories()
        elsewhere.resolve("SKILL.md").writeText("a skill of the user")
        val skills = dir.resolve("project/.claude/skills").createDirectories()
        Files.createSymbolicLink(skills.resolve("write-statecharts"), elsewhere)

        val ended = installSkills(script, dir.resolve("project"), listOf(".claude/skills"))

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(elsewhere.resolve("SKILL.md").readText()).isEqualTo("a skill of the user")
        assertThat(skills.resolve("write-statecharts").isSymbolicLink()).isFalse()
        assertThat(skills.resolve("write-statecharts/SKILL.md").readText()).contains(".model-diagram-review/rules/")
    }

    @Test
    fun `an exported CDPATH leaves the project root where the argument names it`(
        @TempDir dir: Path
    ) {
        val decoy = dir.resolve("base/course").createDirectories()
        val project = dir.resolve("course").createDirectories()

        val ended =
            installSkills(script, Path.of("course"), listOf(".claude/skills")) {
                directory(dir.toFile())
                environment()["CDPATH"] = "${dir.resolve("base")}"
            }

        assertThat(ended.code).describedAs(ended.error).isZero()
        assertThat(project.resolve(".model-diagram-review/rules/models.toml")).isRegularFile()
        assertThat(decoy.listDirectoryEntries()).isEmpty()
    }

    private fun copies(project: Path): List<Path> =
        Files.walk(project).use { files -> files.filter { it.name == "SKILL.md" }.toList() }

    private fun words(text: String): List<String> =
        text.replace(SKILL_DIR_PATH, "<catalog>").split(Regex("\\s+")).filter { it.isNotEmpty() }

    private companion object {
        const val SKILLS = 2
        const val MAX_LINE = 120
        val FOLDERS = listOf(".claude/skills", "course skills")
        val SKILL_DIR_PATH = Regex("""<skill-dir>/([^`\s]+)""")
        val OF_THE_PLUGIN = Regex("""(<skill-dir>/[^`\s]+`)\s+of\s+the\s+plugin\s+model-diagram-review""")
    }
}
