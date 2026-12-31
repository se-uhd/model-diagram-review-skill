package de.seuhd.modeldiagramreview.statechart

private const val BREAKS_STYLE = "#FFECEE;line:E72E3B;line.bold;text:CD2834"
private const val MAY_BREAK_STYLE = "#FFF3E6;line:E8730C;line.bold;text:B85A06"

/**
 * Writes [chart] as a PlantUML state diagram in the notation of UML. A trigger with a branch leads to a choice, and a
 * choice also splits the start when a model has several initial states.
 * The arrows that point up come first and each group starts at the last state, because ELK then draws an arrow that
 * points down to the left of an arrow that points up.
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
            chart.states.withIndex().associate { (index, state) ->
                state.path to
                    Vertex("s$index", index.toDouble())
            }
        val branches = chart.arrows.groupBy { it.from to it.label.beforeChoice }
        val choices =
            branches
                .filterValues { arrows ->
                    arrows.any { it.label.branch != null }
                }.keys
                .withIndex()
                .associate { (index, branch) ->
                    branch to Vertex("c$index", states.getValue(branch.first).rank + CHOICE_RANK)
                }
        writeStates(chart.states, emptyList(), "", Ids(states, choices, generateSequence(0) { it + 1 }.iterator()))
        writeStart(chart.initial.map { states.getValue(it).id })
        branches
            .flatMap { (branch, arrows) -> lines(states.getValue(branch.first), choices[branch], arrows, states) }
            .sortedWith(compareBy({ !it.up }, { -it.from.rank }))
            .forEach { appendLine("${it.from.id} ${if (it.up) "-up->" else "-->"} ${it.to.id} : ${text(it.label)}") }
        val source = "TLC derived the states and transitions from the TLA+ model $model.tla."
        appendLine("caption $source${if (chart.hiddenChanges.isEmpty()) "" else "\\n$INCOMPLETE"}")
        writeLegend(chart, rules)
        appendLine("@enduml")
    }

private const val CHOICE_RANK = 0.5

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
    val label: String
) {
    val up = to.rank < from.rank
}

private fun lines(
    source: Vertex,
    choice: Vertex?,
    arrows: List<Arrow>,
    states: Map<List<String>, Vertex>
): List<Line> {
    if (choice == null) return arrows.map { Line(source, states.getValue(it.to), it.label.toString()) }
    val branches = arrows.map { Line(choice, states.getValue(it.to), "[${it.label.branch}]") }
    return branches + Line(source, choice, arrows.first().label.beforeChoice)
}

private class Ids(
    val states: Map<List<String>, Vertex>,
    private val choices: Map<Pair<List<String>, String>, Vertex>,
    private val composites: Iterator<Int>
) {
    fun choicesOf(path: List<String>) = choices.filterKeys { it.first == path }.values.map { it.id }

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
            appendLine("${indent}state \"${text(name)}\" as ${ids.states.getValue(leaf.path).id}$style")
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
    for ((path, mark, broken) in marked) {
        val sentences = broken.joinToString("\\n") { cell(rules[it] ?: it) }
        val prefix = if (mark == Mark.MAY_BREAK) "in some cases: " else ""
        appendLine("| ${cell(path.joinToString(" / "))} | $prefix$sentences |")
    }
    appendLine("endlegend")
}

private fun text(value: String): String = oneLine(value.replace('"', '\''))

private fun cell(value: String): String = text(value).replace('|', '/')

private val LINE_BREAK = Regex("\r\n|\r|\n")

private fun oneLine(value: String): String = value.replace(LINE_BREAK, " ")
