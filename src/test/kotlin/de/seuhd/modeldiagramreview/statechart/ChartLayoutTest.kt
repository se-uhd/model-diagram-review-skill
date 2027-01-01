package de.seuhd.modeldiagramreview.statechart

import de.seuhd.modeldiagramreview.renderSvg
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.awt.geom.Point2D

class ChartLayoutTest {
    private val source =
        """
        @startuml
        !pragma layout elk
        hide empty description
        title Lamp s0 --> s1
        state "off" as s0
        state "on" as s1
        [*] --> s0
        s0 --> s1 : press()
        s1 -up-> s0 : release()
        caption Lamp
        @enduml
        """.trimIndent()

    private fun withOrder(vararg arrows: String) =
        source
            .lines()
            .let { listOf(it.take(6), arrows.toList(), it.takeLast(2)) }
            .flatten()
            .joinToString("\n")

    @Test
    fun `arrangeArrows puts the arrow that points down and its label on the left of the one that points up`() {
        val arranged = arrangeArrows(source)

        assertThat(ChartDrawing(renderSvg(source)).labelsOnWrongSide).isEqualTo(2)
        assertThat(ChartDrawing(renderSvg(arranged)).labelsOnWrongSide).isZero()
        assertThat(arranged.lines().filterNot { it in source.lines() }).isEmpty()
        assertThat(arranged.lines().take(6) + arranged.lines().takeLast(2))
            .isEqualTo(source.lines().take(6) + source.lines().takeLast(2))
    }

    @Test
    fun `arrangeArrows gives the same order in each run`() {
        assertThat(arrangeArrows(source)).isEqualTo(arrangeArrows(source))
    }

    @Test
    fun `isSameChart accepts another order of the arrows and no other difference`() {
        val [start, press, release] = source.lines().subList(6, 9)

        assertThat(isSameChart(withOrder(release, start, press), source)).isTrue()
        assertThat(isSameChart(withOrder(release, start), source)).isFalse()
        assertThat(isSameChart(withOrder(release, start, "$press twice"), source)).isFalse()
        assertThat(isSameChart(source.replace("off", "dark"), source)).isFalse()
        assertThat(isSameChart(source.replace("$release\n", "") + "\n$release", source)).isFalse()
    }

    @Test
    fun `drawChart turns the arrowhead of a loop to its state and leaves each other arrowhead as it is`() {
        val loop = source.replace("s0 --> s1 : press()", "s0 --> s1 : press()\ns0 --> s0 : wait()")

        val before = arrowheads(renderSvg(loop))
        val after = arrowheads(drawChart(loop))

        val turned = before.zip(after).filter { [old, new] -> old != new }
        assertThat(before).hasSize(4)
        assertThat(turned).hasSize(1)
        val [old, new] = turned.single()
        assertThat(new.first()).isEqualTo(old.first()).isEqualTo(new.last())
        assertThat(
            old
                .map { it.y }
                .distinct()
                .sorted()
                .map { it - old.first().y }
        ).containsExactly(-9.0, -5.0, 0.0)
        assertThat(
            new
                .map { it.x }
                .distinct()
                .sorted()
                .map { it - new.first().x }
        ).containsExactly(-9.0, -5.0, 0.0)
        assertThat(arrowheads(drawChart(source))).isEqualTo(arrowheads(renderSvg(source)))
    }

    private fun arrowheads(svg: String): List<List<Point2D.Double>> =
        Regex("""<polygon points="([^"]*)" fill="#181818"""")
            .findAll(svg)
            .map { head ->
                head.groupValues[1]
                    .split(",")
                    .map { it.toDouble() }
                    .chunked(2)
                    .map { [x, y] -> Point2D.Double(x, y) }
            }.toList()
}
