package de.seuhd.modeldiagramreview.statechart

import de.seuhd.modeldiagramreview.renderSvg
import kotlin.random.Random

// ADR-002 In nine charts, a search with 3,000 orders found at most a smaller chart after the first 255.
private const val ORDERS = 500

private val END_OF_ARROW =
    Regex("""(<line x1="[^"]*" y1="([^"]*)" x2="[^"]*" y2="([^"]*)"[^>]*><polygon points=")([^"]*)""")

private val ARROW = Regex("""(\[\*]|start|[sc]\d+) (-->|-up->) .*""")

/**
 * Returns the statechart [source] with the order of its arrows that gives the drawing that is the easiest to read,
 * because ELK places the arrows by their order.
 */
internal fun arrangeArrows(source: String): String {
    val arrows = arrows(source)
    val random = Random(0)
    return List(ORDERS) { if (it == 0) arrows else arrows.shuffled(random) }
        .distinct()
        .map { withArrows(source, it) }
        .minBy { ChartDrawing(renderSvg(it)) }
}

/**
 * Draws the statechart [source] as SVG. ELK puts a loop on the left of its state, and PlantUML lets its arrowhead point
 * down along the border. This function turns the arrowhead around its tip, so that it points to the state.
 */
internal fun drawChart(source: String): String =
    renderSvg(source).replace(END_OF_ARROW) { match ->
        val [start, y1, y2, head] = match.destructured
        val points = head.split(",").map { it.toDouble() }.chunked(2)
        val [tipX, tipY] = points.first()
        // In the layout of ELK, every other arrow ends with a vertical line.
        if (y1 == y2) {
            start + points.joinToString(",") { [x, y] -> "${tipX + (y - tipY)},${tipY + (x - tipX)}" }
        } else {
            match.value
        }
    }

/**
 * Returns whether two sources give the same statechart apart from the order of its arrows. The best order depends on
 * the fonts of the platform, so a committed chart can have another order than this platform would choose.
 */
internal fun isSameChart(
    committed: String,
    source: String
): Boolean = withArrows(committed, arrows(committed).sorted()) == withArrows(source, arrows(source).sorted())

private fun arrows(source: String) = source.lines().filter(ARROW::matches)

private fun withArrows(
    source: String,
    arrows: List<String>
): String {
    val next = arrows.iterator()
    return source.lines().joinToString("\n") { if (ARROW.matches(it)) next.next() else it }
}
