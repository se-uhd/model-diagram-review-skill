package de.seuhd.modeldiagramreview.statechart

import kotlin.math.ceil

private const val BREAKS_STYLE = "#FFECEE;line:E72E3B;line.bold;text:CD2834"
private const val MAY_BREAK_STYLE = "#FFF3E6;line:E8730C;line.bold;text:B85A06"

/**
 * Writes [chart] as a PlantUML state diagram in the notation of UML. A trigger with a branch leads to a choice, and a
 * choice also splits the start when a model has several initial states.
 *
 * @param chart the chart
 * @param rules the sentence for each rule from [ChartView.rules], by the name of the rule
 * @param model the name of the TLA+ model, such as `Counter`, which the caption names as the source of the chart
 * @return the PlantUML source
 */
fun toPlantUml(
    chart: Chart,
    rules: Map<String, String>,
    model: String
): String =
    buildString {
        appendLine("@startuml")
        appendLine("!pragma layout elk")
        appendLine("hide empty description")
        appendLine("title ${oneLine(chart.title)}")
        val states =
            chart.states.withIndex().associate { [index, state] ->
                state.path to
                    Vertex("s$index", index.toDouble())
            }
        val branches = chart.arrows.groupBy { (val from, val label) -> from to label.beforeChoice }
        val choices =
            branches
                .filterValues { arrows ->
                    arrows.any { it.label.branch != null }
                }.keys
                .withIndex()
                .associate { [index, branch] ->
                    branch to Vertex("c$index", states.getValue(branch.first).rank + CHOICE_RANK)
                }
        val unbroken =
            branches.flatMap { [branch, arrows] ->
                lines(states.getValue(branch.first), choices[branch], arrows, states)
            }
        val labelLines = LabelLines(unbroken.flatMap { it.label }, chart.states.flatMap { it.path })
        val arrows = unbroken.map { Line(it.from, it.to, it.label.flatMap(labelLines::of)) }
        writeStates(
            chart.states,
            emptyList(),
            "",
            Ids(
                states,
                choices,
                loopHeights(arrows),
                generateSequence(0) {
                    it +
                        1
                }.iterator()
            )
        )
        writeStart(chart.initial.map { states.getValue(it).id })
        for (arrow in arrows) {
            val head = "${arrow.from.id} ${if (arrow.up) "-up->" else "-->"} ${arrow.to.id}"
            appendLine("$head : ${arrow.label.joinToString("\\n", transform = ::endLine)}")
        }
        val source = "TLC derived the states and transitions from the TLA+ model $model.tla."
        appendLine("caption $source${if (chart.hiddenChanges.isEmpty()) "" else "\\n$INCOMPLETE"}")
        writeLegend(chart, rules)
        appendLine("@enduml")
    }

private const val CHOICE_RANK = 0.5

private const val GAPS_OF_SECOND_LOOP = 3.0

private const val INCOMPLETE = "The chart does not show every transition between these states."

private fun StringBuilder.writeStart(initial: List<String>) {
    if (initial.size == 1) {
        appendLine("[*] --> ${initial.single()}")
        return
    }
    appendLine("state start <<choice>>")
    appendLine("[*] --> start")
    initial.forEach { appendLine("start --> $it") }
}

private class Vertex(
    val id: String,
    val rank: Double
)

private class Line(
    val from: Vertex,
    val to: Vertex,
    val label: List<String>
) {
    val up = to.rank < from.rank
}

private fun lines(
    source: Vertex,
    choice: Vertex?,
    arrows: List<Arrow>,
    states: Map<List<String>, Vertex>
): List<Line> {
    if (choice == null) {
        return arrows.map { (val to, val label) ->
            Line(source, states.getValue(to), label.beforeChoice.map(::text))
        }
    }
    val branches =
        arrows.map { (val to, val label) -> Line(choice, states.getValue(to), listOf(text("[${label.branch}]"))) }
    return branches +
        Line(
            source,
            choice,
            arrows
                .first()
                .label.beforeChoice
                .map(::text)
        )
}

/**
 * Returns the height of each state with several loops, in lines, for which no loop runs through the label of the loop
 * inside it. ELK spaces the 2n ends of n loops evenly, so the second loop spans 3 of the 2n + 1 gaps.
 */
private fun loopHeights(arrows: List<Line>): Map<String, Int> =
    arrows
        .filter { it.from == it.to }
        .groupBy { it.from.id }
        .filterValues { it.size > 1 }
        .mapValues { [_, loops] ->
            ceil(loops.maxOf { it.label.size } * (2 * loops.size + 1) / GAPS_OF_SECOND_LOOP).toInt()
        }

private class Ids(
    val states: Map<List<String>, Vertex>,
    private val choices: Map<Pair<List<String>, List<String>>, Vertex>,
    private val heights: Map<String, Int>,
    private val composites: Iterator<Int>
) {
    fun choicesOf(path: List<String>) = choices.filterKeys { it.first == path }.values.map { it.id }

    /** Returns the [name] of the state [id] between the empty lines that give the state its height. */
    fun padded(
        id: String,
        name: String
    ): String {
        val lines = "\\n".repeat((heights[id] ?: 0) / 2)
        return if (lines.isEmpty()) name else "$lines${endLine(name)}$lines"
    }

    fun nextComposite() = "p${composites.next()}"
}

private fun StringBuilder.writeStates(
    states: List<ChartState>,
    prefix: List<String>,
    indent: String,
    ids: Ids
) {
    val below = states.filter { it.path.size > prefix.size && it.path.subList(0, prefix.size) == prefix }
    for (name in below.map { it.path[prefix.size] }.distinct()) {
        val leaf = below.find { it.path == prefix + name }
        if (leaf != null) {
            require(below.none { it.path.size > prefix.size + 1 && it.path[prefix.size] == name }) {
                "The label ${leaf.path} names both a state and a composite state."
            }
            val styles = mapOf(Mark.BREAKS to " $BREAKS_STYLE", Mark.MAY_BREAK to " $MAY_BREAK_STYLE")
            val style = styles[leaf.mark].orEmpty()
            val id = ids.states.getValue(leaf.path).id
            appendLine("${indent}state \"${ids.padded(id, text(name))}\" as $id$style")
            ids.choicesOf(leaf.path).forEach { appendLine("${indent}state $it <<choice>>") }
        } else {
            appendLine("${indent}state \"${text(name)}\" as ${ids.nextComposite()} {")
            writeStates(below, prefix + name, "$indent  ", ids)
            appendLine("$indent}")
        }
    }
}

private fun StringBuilder.writeLegend(
    chart: Chart,
    rules: Map<String, String>
) {
    val marked = chart.states.filter { it.mark != Mark.NONE }
    if (marked.isEmpty()) return
    appendLine("legend right")
    appendLine("|= State |= Breaks the rule |")
    for ((val path, val mark, val broken = rules) in marked) {
        val sentences = broken.joinToString("\\n") { cell(rules[it] ?: it) }
        val prefix = if (mark == Mark.MAY_BREAK) "in some cases: " else ""
        appendLine("| ${cell(path.joinToString(" / "))} | $prefix$sentences |")
    }
    appendLine("endlegend")
}

private fun text(value: String): String = oneLine(value.replace('"', '\''))

private fun cell(value: String): String = text(value).replace('|', '/')

/** Keeps a backslash at the end of [line] apart from the line break of PlantUML, which it would turn into text. */
private fun endLine(line: String): String = if (line.endsWith("\\")) "$line " else line

private val LINE_BREAK = Regex("\r\n|\r|\n")

internal fun oneLine(value: String): String = value.replace(LINE_BREAK, " ")
