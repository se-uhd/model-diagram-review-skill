package de.seuhd.modeldiagramreview.statechart

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ChartDrawingTest {
    private fun line(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int
    ) = """<line x1="$x1" y1="$y1" x2="$x2" y2="$y2" style="stroke:#181818;stroke-width:1;"/>"""

    private fun tip(
        x: Int,
        y: Int
    ) = """<polygon points="$x,$y,0,0,0,0" fill="#181818" style="stroke:#181818;stroke-width:1;"/>"""

    private fun text(
        x: Int,
        y: Int,
        size: Int = 13
    ) = """<text x="$x" y="$y" fill="#000" font-size="$size" textLength="40">text</text>"""

    private fun draw(vararg parts: String) =
        ChartDrawing("""<svg viewBox="0 0 300 200">${parts.joinToString("")}</svg>""")

    @Test
    fun `an arrow through a label of another arrow or through the name of a state counts as an arrow through a text`() {
        val name = text(80, 55, size = 14)
        val first = line(100, 0, 100, 100) + tip(100, 100)
        val second = line(200, 0, 200, 100) + tip(200, 100) + text(80, 80)

        assertThat(draw(name, first, second).linesThroughTexts).isEqualTo(2)
        assertThat(draw(text(110, 55, size = 14), first).linesThroughTexts).isZero()
    }

    @Test
    fun `the label belongs on the left of an arrow that points down and on the right of one that points up`() {
        val left = text(50, 55)
        val right = text(110, 55)
        val line = line(100, 0, 100, 100)

        assertThat(draw(line, tip(100, 100), left).labelsOnWrongSide).isZero()
        assertThat(draw(line, tip(100, 100), right).labelsOnWrongSide).isOne()
        assertThat(draw(line, tip(100, 0), left).labelsOnWrongSide).isOne()
        assertThat(draw(line, tip(100, 0), right).labelsOnWrongSide).isZero()
    }

    @Test
    fun `the side of a label is measured at the line beside it, over all lines of the label`() {
        val arrow = line(100, 0, 100, 20) + line(100, 20, 200, 20) + line(200, 20, 200, 100) + tip(200, 100)

        assertThat(draw(arrow, text(150, 55), text(150, 70)).labelsOnWrongSide).isZero()
        assertThat(draw(arrow, text(210, 55), text(210, 70)).labelsOnWrongSide).isOne()
    }

    @Test
    fun `a label between two lines of its arrow belongs to the nearer one`() {
        val arrow = line(100, 100, 100, 0) + line(100, 0, 200, 0) + line(200, 0, 200, 100) + tip(200, 100)

        assertThat(draw(arrow, text(155, 55)).labelsOnWrongSide).isZero()
        assertThat(draw(arrow, text(105, 55)).labelsOnWrongSide).isOne()
    }

    @Test
    fun `a label with a single character has a side, although PlantUML does not write its width`() {
        val label = """<text x="110" y="55" fill="#000" font-size="13">x</text>"""

        assertThat(draw(line(100, 0, 100, 100), tip(100, 100), label).labelsOnWrongSide).isOne()
    }

    @Test
    fun `an arrow without a label and one that ends at the side of a state have no label on the wrong side`() {
        val loop = line(100, 40, 80, 40) + line(80, 40, 80, 60) + line(80, 60, 100, 60) + tip(100, 60)

        assertThat(draw(line(200, 0, 200, 100), tip(200, 100), loop, text(85, 55)).labelsOnWrongSide).isZero()
    }

    @Test
    fun `two arrows overlap along a shared line, cross in a point, and do neither where they only touch`() {
        val down = line(100, 0, 100, 100) + tip(100, 100)
        val along = line(100, 50, 100, 150) + tip(100, 150)
        val across = line(50, 50, 150, 50) + tip(150, 50)
        val starting = line(100, 50, 150, 50) + tip(150, 50)
        val ending = line(50, 50, 100, 50) + tip(100, 50)

        assertThat(draw(down, along)).returns(1) { it.overlaps }.returns(0) { it.crossings }
        assertThat(draw(down, across)).returns(0) { it.overlaps }.returns(1) { it.crossings }
        assertThat(draw(across, down)).returns(0) { it.overlaps }.returns(1) { it.crossings }
        for (touching in listOf(draw(down, starting), draw(starting, down), draw(down, ending), draw(ending, down))) {
            assertThat(touching).returns(0) { it.overlaps }.returns(0) { it.crossings }
        }
    }

    @Test
    fun `bends count the corners, and the extent adds the length of the arrows to the width and the height`() {
        val drawing = draw(line(0, 0, 0, 30), line(0, 30, 40, 30), tip(40, 30), line(50, 0, 50, 100), tip(50, 100))

        assertThat(drawing.bends).isOne()
        assertThat(drawing.extent).isEqualTo(30.0 + 40 + 100 + 300 + 200)
    }

    @Test
    fun `an earlier criterion decides before a later one`() {
        val throughText = draw(line(100, 0, 100, 10), tip(100, 10), text(80, 10, size = 14))
        val overlap = draw(line(100, 0, 100, 20), tip(100, 20), line(100, 10, 100, 30), tip(100, 30))
        val wrongSide = draw(line(100, 0, 100, 50), tip(100, 50), text(110, 30))
        val crossing = draw(line(100, 0, 100, 60), tip(100, 60), line(50, 30, 150, 30), tip(150, 30))
        val bend = draw(line(100, 0, 100, 100), line(100, 100, 200, 100), tip(200, 100))
        val long = draw(line(100, 0, 100, 190), line(100, 190, 200, 190), tip(200, 190))
        val straight = draw(line(100, 0, 100, 400), tip(100, 400))

        assertThat(listOf(long, overlap, bend, throughText, straight, crossing, wrongSide).sorted())
            .containsExactly(straight, bend, long, crossing, wrongSide, overlap, throughText)
    }
}
