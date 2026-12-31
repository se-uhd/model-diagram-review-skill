package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.net.URLClassLoader
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText

class DiagramsTest {
    private val source = "@startuml\nstate Idle\n@enduml\n"

    @Test
    fun `renderSvg embeds the PlantUML source in the SVG`() {
        val svg = renderSvg(source)

        assertThat(svg).startsWith("<svg").contains("<?plantuml-src ").contains(">Idle<")
    }

    @Test
    fun `renderSvg fails with the line and the error of PlantUML when PlantUML cannot read the source`() {
        val titleOnTwoLines = "@startuml\ntitle A\n(B)\nstate Idle\n@enduml\n"

        assertThatThrownBy { renderSvg(titleOnTwoLines) }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("line 4")
            .hasMessageContaining("Syntax Error")
    }

    @Test
    fun `renderSvg fails and names the missing library for a statechart without ELK on the classpath`() {
        val classpath = System.getProperty("java.class.path").split(File.pathSeparator).filterNot { "elk" in it }
        val urls = classpath.map { File(it).toURI().toURL() }.toTypedArray()

        URLClassLoader(urls, ClassLoader.getPlatformClassLoader()).use { loader ->
            val diagrams = loader.loadClass("de.seuhd.modeldiagramreview.DiagramsKt")
            val render = diagrams.getMethod("renderSvg", String::class.java)

            assertThatThrownBy { render.invoke(null, source.replace("state", "!pragma layout elk\nstate")) }
                .cause()
                .isInstanceOf(IllegalStateException::class.java)
                .hasMessageContaining("org.eclipse.elk.alg.layered")
        }
    }

    @Test
    fun `isCurrent compares an SVG only by the source that it embeds`(
        @TempDir dir: Path
    ) {
        val file = dir.resolve("Idle.svg")
        val svg = renderSvg(source)
        file.writeText(svg.replace(">Idle<", ">Idle on another platform<"))

        assertThat(isCurrent(file, svg)).isTrue()
        assertThat(isCurrent(file, renderSvg(source.replace("Idle", "Busy")))).isFalse()
    }

    @Test
    fun `isCurrent compares a PlantUML source by its text, and a missing file is never current`(
        @TempDir dir: Path
    ) {
        val file = dir.resolve("Idle.puml")

        assertThat(isCurrent(file, source)).isFalse()
        file.writeText(source)
        assertThat(isCurrent(file, source)).isTrue()
        assertThat(isCurrent(file, "$source\n")).isFalse()
    }

    @Test
    fun `isCurrent fails and names the SVG for an SVG without an embedded source`(
        @TempDir dir: Path
    ) {
        val file = dir.resolve("Plain.svg")
        file.writeText("<svg/>")

        assertThatThrownBy { isCurrent(file, "<svg/>") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining("SVG")
    }

    @Test
    fun `writeDiagrams writes each file into a new directory, and findOutdatedDiagrams returns those that differ`(
        @TempDir dir: Path
    ) {
        val diagrams = dir.resolve("diagrams")
        val same = diagrams.resolve("Same.puml")
        val changed = diagrams.resolve("Changed.puml")

        writeDiagrams(diagrams, mapOf(same to source, changed to source))
        val stale = findOutdatedDiagrams(mapOf(same to source, changed to "$source'"))

        assertThat(same.readText()).isEqualTo(source)
        assertThat(changed.readText()).isEqualTo(source)
        assertThat(stale).containsExactly(changed)
    }
}
