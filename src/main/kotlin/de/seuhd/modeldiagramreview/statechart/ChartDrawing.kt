package de.seuhd.modeldiagramreview.statechart

import java.awt.geom.Line2D
import java.awt.geom.Point2D
import java.awt.geom.Rectangle2D
import kotlin.math.abs

private const val NUMBER = """(-?[\d.]+)"""

private val SIZE = Regex("""viewBox="0 0 $NUMBER $NUMBER"""")

private val ARROW_LINE =
    Regex("""<line x1="$NUMBER" y1="$NUMBER" x2="$NUMBER" y2="$NUMBER" style="stroke:#181818;stroke-width:1;""")

private val ARROWHEAD = Regex("""<polygon points="$NUMBER,$NUMBER,[^"]*" fill="#181818"""")

/** PlantUML does not write the width of a text with a single character. */
private val TEXT = Regex("""<text x="$NUMBER" y="$NUMBER" fill="[^"]*" font-size="$NUMBER"(?: textLength="$NUMBER")?""")

/** PlantUML draws the label of an arrow in this font size and each other text of a statechart in a larger one. */
private const val LABEL_FONT_SIZE = 13.0

private val READABILITY =
    compareBy<ChartDrawing>(
        { it.linesThroughTexts },
        { it.overlaps },
        { it.labelsOnWrongSide },
        { it.crossings },
        { it.bends },
        { it.extent }
    )

/**
 * Measures how easy the chart [svg] is to read, which PlantUML drew with ELK. The smaller of two drawings is the easier
 * one. The criteria are, in this order, arrows through texts, arrows that overlap, labels on the wrong side of their
 * arrow, crossings, bends, and the length of all arrows together with the width and the height of the chart.
 */
internal class ChartDrawing(
    svg: String
) : Comparable<ChartDrawing> {
    private val arrows = mutableListOf<DrawnArrow>()
    private val texts = mutableListOf<Rectangle2D>()

    init {
        val lines = mutableListOf<Line2D>()
        // PlantUML writes the lines of an arrow, then its arrowhead, and then the lines of its label.
        for (element in svg.split("<").map { "<$it" }) {
            numbers(ARROW_LINE, element)?.let { [x1, y1, x2, y2] -> lines += Line2D.Double(x1, y1, x2, y2) }
            numbers(ARROWHEAD, element)?.let { [x, y] ->
                arrows += DrawnArrow(Point2D.Double(x, y), lines.toList())
                lines.clear()
            }
            numbers(TEXT, element)?.let { [x, y, size, width] ->
                texts += Rectangle2D.Double(x, y - size, width, size)
                if (size == LABEL_FONT_SIZE) arrows.lastOrNull()?.label?.add(texts.last())
            }
        }
    }

    val linesThroughTexts =
        arrows.sumOf { arrow -> arrow.lines.sumOf { line -> texts.count { it.intersectsLine(line) } } }

    val labelsOnWrongSide = arrows.count { it.hasLabelOnWrongSide() }

    val overlaps = countPairs(::overlap)

    val crossings = countPairs(::cross)

    val bends = arrows.sumOf { it.lines.size - 1 }

    val extent =
        arrows.sumOf { arrow -> arrow.lines.sumOf { it.p1.distance(it.p2) } } + numbers(SIZE, svg).orEmpty().sum()

    private fun countPairs(meet: (Line2D, Line2D) -> Boolean) =
        arrows.withIndex().sumOf { [index, arrow] ->
            arrows.drop(index + 1).sumOf { other -> arrow.lines.sumOf { a -> other.lines.count { b -> meet(a, b) } } }
        }

    override fun compareTo(other: ChartDrawing): Int = READABILITY.compare(this, other)
}

private class DrawnArrow(
    tip: Point2D,
    val lines: List<Line2D>
) {
    val label = mutableListOf<Rectangle2D>()

    private val last = lines.minBy { it.ptSegDist(tip) }.bounds2D
    private val pointsDown = last.centerY < tip.y
    private val pointsUp = last.centerY > tip.y

    /** Returns whether the label is on the right of an arrow that points down or on the left of one that points up. */
    fun hasLabelOnWrongSide(): Boolean {
        val box = label.reduceOrNull { a, b -> a.createUnion(b) } ?: return false
        val line =
            lines
                .filter { it.x1 == it.x2 && box.centerY in it.bounds2D.minY..it.bounds2D.maxY }
                .minByOrNull { abs(it.x1 - box.centerX) }
        return line != null && if (box.centerX < line.x1) pointsUp else pointsDown
    }
}

/** ELK draws only horizontal and vertical lines, so two lines that cross share a point and two that overlap a line. */
private fun overlap(
    a: Line2D,
    b: Line2D
): Boolean {
    val shared = a.bounds2D.createIntersection(b.bounds2D)
    return minOf(shared.width, shared.height) == 0.0 && maxOf(shared.width, shared.height) > 0
}

private fun cross(
    a: Line2D,
    b: Line2D
) = a.relativeCCW(b.p1) * a.relativeCCW(b.p2) < 0 && b.relativeCCW(a.p1) * b.relativeCCW(a.p2) < 0

private fun numbers(
    pattern: Regex,
    text: String
): List<Double>? =
    pattern
        .find(text)
        ?.groupValues
        ?.drop(1)
        ?.map { it.toDoubleOrNull() ?: 0.0 }
