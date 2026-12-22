package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText

/**
 * The plugin agrees with the build: the manifests and the skills carry the version of `gradle.properties`, each skill
 * is named after its folder, and each `checked-by` entry of the catalog names a class or a function of the library.
 */
class PluginTest {
    private val root = Path.of(System.getProperty("user.dir"))
    private val plugin = root.resolve("plugins/model-diagram-review")

    @Test
    fun `the manifests and the skills carry the version of the build`() {
        val version = BUILD_VERSION.find(root.resolve("gradle.properties").readText())?.groupValues?.get(1)
        val manifests =
            listOf(".claude-plugin/marketplace.json", "plugins/model-diagram-review/.claude-plugin/plugin.json").map {
                MANIFEST_VERSION.find(root.resolve(it).readText())?.groupValues?.get(1)
            }
        val skills = skills().map { SKILL_VERSION.find(it.readText())?.groupValues?.get(1) }

        assertThat(version).isNotBlank()
        assertThat(manifests + skills).hasSize(MANIFESTS + SKILLS).containsOnly(version)
    }

    @Test
    fun `each skill is named after its folder and has a description of at most 1024 characters`() {
        assertThat(skills()).hasSize(SKILLS).allSatisfy { skill ->
            val text = skill.readText()
            assertThat(NAME.find(text)?.groupValues?.get(1)).isEqualTo(skill.parent.name)
            assertThat(DESCRIPTION.find(text)?.groupValues?.get(1))
                .isNotBlank()
                .hasSizeLessThanOrEqualTo(MAX_DESCRIPTION)
        }
    }

    @Test
    fun `each checked-by entry of the catalog names a class or a function of the library`() {
        val catalog = plugin.resolve("rules/models.toml").readText()
        val entries = CHECKED_BY.findAll(catalog).flatMap { ENTRY.findAll(it.groupValues[1]) }.map { it.groupValues[1] }
        val declarations =
            Files.walk(root.resolve("src/main/kotlin")).use { files ->
                files.filter { it.isRegularFile() }.toList().flatMap { file ->
                    DECLARATION.findAll(file.readText()).map { it.groupValues[1] }.toList()
                }
            }

        assertThat(entries.toList()).isNotEmpty().allSatisfy { assertThat(declarations).contains(it) }
    }

    private fun skills(): List<Path> =
        plugin
            .resolve("skills")
            .listDirectoryEntries()
            .map { it.resolve("SKILL.md") }
            .sorted()

    private companion object {
        const val MANIFESTS = 2
        const val SKILLS = 2
        const val MAX_DESCRIPTION = 1024
        val BUILD_VERSION = Regex("(?m)^version=(.+)$")
        val MANIFEST_VERSION = Regex(""""version":\s*"([^"]+)"""")
        val SKILL_VERSION = Regex("""(?m)^ {2}version: "([^"]+)"$""")
        val NAME = Regex("(?m)^name: (.+)$")
        val DESCRIPTION = Regex("""(?m)^description: "(.*)"$""")
        val CHECKED_BY = Regex("""(?m)^checked-by = \[(.*)]$""")
        val ENTRY = Regex(""""([^"]+)"""")
        val DECLARATION =
            Regex("""^(?:[a-z]+ )*(?:fun(?: <[^>]+>)?|class|object) ([A-Za-z]\w*)""", RegexOption.MULTILINE)
    }
}
