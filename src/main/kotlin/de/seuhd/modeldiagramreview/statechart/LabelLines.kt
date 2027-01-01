package de.seuhd.modeldiagramreview.statechart

private val BREAK = Regex(""" (?=[\p{L}\p{N}])""")

/**
 * Breaks the label texts [texts] of one chart into lines. A line is at most as wide as the longest
 * state name in [names] or, if that is more, as the widest line that remains when each text breaks into two lines.
 */
internal class LabelLines(
    texts: List<String>,
    names: List<String>
) {
    private val width = (names + texts.flatMap(::halves)).maxOfOrNull { it.length } ?: 0

    /** Returns the one or two lines of [text]. */
    fun of(text: String): List<String> = if (text.length <= width) listOf(text) else halves(text)
}

private fun halves(text: String): List<String> {
    val words = text.split(BREAK)
    return (words.size - 1 downTo 1)
        .map { listOf(words.take(it).joinToString(" "), words.drop(it).joinToString(" ")) }
        .minByOrNull { lines -> lines.maxOf { it.length } } ?: listOf(text)
}
