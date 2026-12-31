package de.seuhd.modeldiagramreview.statechart

internal const val NO_SENTENCE = "(no view has a sentence for this rule)"

/**
 * Writes the report of a model: the sizes of the state graph and of each chart, the steps that each view hides, and
 * whether each rule holds. It also lists the shortest path to each broken rule with the labels of the charts.
 *
 * @param name the name of the model
 * @param result the TLC result
 * @param charts the view and the chart of each chart name
 * @return the report as plain text
 */
fun report(
    name: String,
    result: CheckResult,
    charts: Map<String, Pair<ChartView, Chart>>
): String =
    buildString {
        val graph = result.graph
        val views = charts.values.map { it.first }
        val runs = result.rules.size + 1
        appendLine("Model $name: ${graph.states.size} states and ${graph.steps.size} steps, $runs runs of TLC.")
        for ((chartName, entry) in charts) {
            val chart = entry.second
            appendLine("Chart $chartName: ${chart.states.size} states and ${chart.arrows.size} transitions.")
            writeHidden("lead to another state", chart.hiddenChanges)
            writeHidden("stay in one state", chart.hidden)
        }
        appendLine()
        appendLine("Rules:")
        val broken = result.broken.map { it.name }.toSet()
        for (rule in result.rules + listOfNotNull(BrokenRule.DEADLOCK.takeIf { it in broken })) {
            val verdict = if (rule in broken) "breaks" else "holds "
            appendLine("  $verdict $rule: ${views.firstNotNullOfOrNull { it.rules[rule] } ?: NO_SENTENCE}")
        }
        for (rule in result.broken) {
            appendLine()
            appendLine("Shortest path to a state that breaks ${rule.name}:")
            rule.shortestPath.forEachIndexed { index, step ->
                val before = rule.shortestPath.getOrNull(index - 1)?.state
                val label =
                    before?.let {
                        views.firstNotNullOfOrNull { view ->
                            view.step(step.action.orEmpty(), it, step.state)
                        }
                    }
                val arrow = before?.let { "${label ?: step.action} -> " }
                appendLine("  ${index + 1}. ${arrow.orEmpty()}${views.first().state(step.state).joinToString(" / ")}")
            }
        }
    }

private fun StringBuilder.writeHidden(
    effect: String,
    actions: Set<String>
) {
    if (actions.isNotEmpty()) appendLine("  Hidden steps that $effect: ${actions.joinToString(", ")}")
}
