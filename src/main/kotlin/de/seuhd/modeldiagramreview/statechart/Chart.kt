package de.seuhd.modeldiagramreview.statechart

/**
 * The statechart of a TLA+ model, with the labels of its [ChartView].
 *
 * @property title the title of the chart
 * @property states the states, in the order of a breadth-first search from the initial states
 * @property initial the paths of the initial states
 * @property arrows the transitions, also from a state to itself
 * @property hidden the actions of the steps that the view hides and that stay in one state
 * @property hiddenChanges the actions of the steps that the view hides and that lead to another state
 */
class Chart(
    val title: String,
    val states: List<ChartState>,
    val initial: List<List<String>>,
    val arrows: List<Arrow>,
    val hidden: Set<String>,
    val hiddenChanges: Set<String>
)

/**
 * Builds the chart of [graph] with the labels of [view] and marks the states that break a rule.
 *
 * @param view the labels of the states and the steps
 * @param graph the state graph of the model
 * @param broken the broken rules
 * @return the chart
 * @throws IllegalArgumentException if a trigger leads to several states without a different guard or branch for each
 */
fun buildChart(
    view: ChartView,
    graph: StateGraph,
    broken: List<BrokenRule>
): Chart {
    val pathOf = graph.states.mapValues { [_, state] -> view.state(state) }
    val unordered = linkedSetOf<Arrow>()
    val hidden = sortedSetOf<String>()
    val hiddenChanges = sortedSetOf<String>()
    for ((from, to, action) in graph.steps) {
        val label = view.step(action, graph.states.getValue(from), graph.states.getValue(to))
        val source = pathOf.getValue(from)
        val target = pathOf.getValue(to)
        when {
            label != null -> unordered += Arrow(source, target, label)
            source == target -> hidden += action
            else -> hiddenChanges += action
        }
    }
    requireGuards(unordered)
    val initial = graph.initial.map { pathOf.getValue(it) }.distinct()
    val edges = unordered.map { (from, to) -> Pair(from, to) }.distinct()
    val order = searchOrder(initial, edges, pathOf.values.distinct())
    val arrows =
        unordered.sortedWith(compareBy({ order.indexOf(it.from) }, { order.indexOf(it.to) }, { it.label.toString() }))
    return Chart(
        view.title,
        order.map { chartState(it, graph, pathOf, broken) },
        initial,
        arrows,
        hidden,
        hiddenChanges
    )
}

private fun requireGuards(arrows: Collection<Arrow>) {
    for ([source, transitions] in arrows.groupBy { (val from, val label) -> from to label.trigger }) {
        val branches = transitions.groupBy({ it.label.guard }, { it.label.branch })
        require(areDistinct(branches.keys.toList()) && branches.values.all(::areDistinct)) {
            val targets = transitions.joinToString { (val to, val label) -> "$label to $to" }
            "The trigger ${source.second} leads from the state ${source.first} to several states, which requires a " +
                "different guard or branch for each: $targets."
        }
    }
}

private fun areDistinct(conditions: List<String?>) =
    conditions.size == 1 || (null !in conditions && conditions.distinct().size == conditions.size)

private fun chartState(
    path: List<String>,
    graph: StateGraph,
    pathOf: Map<String, List<String>>,
    broken: List<BrokenRule>
): ChartState {
    val states = pathOf.filterValues { it == path }.keys.map { graph.states.getValue(it) }
    val rulesOf = states.associateWith { state -> broken.filter { state in it.states }.map { it.name } }
    val breaking = states.count { rulesOf.getValue(it).isNotEmpty() }
    val mark =
        when (breaking) {
            0 -> Mark.NONE
            states.size -> Mark.BREAKS
            else -> Mark.MAY_BREAK
        }
    return ChartState(path, mark, rulesOf.values.flatten().toSortedSet())
}

private fun searchOrder(
    initial: List<List<String>>,
    edges: List<Pair<List<String>, List<String>>>,
    all: List<List<String>>
): List<List<String>> {
    val order = initial.toMutableList()
    var next = 0
    while (next < order.size) {
        val current = order[next++]
        edges.filter { [from, to] -> from == current && to !in order }.forEach { order += it.second }
    }
    return order + all.filter { it !in order }.sortedBy { it.joinToString("/") }
}
