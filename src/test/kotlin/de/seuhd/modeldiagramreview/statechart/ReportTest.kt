package de.seuhd.modeldiagramreview.statechart

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class ReportTest {
    private val view =
        object : ChartView {
            override val title = "Counter"
            override val rules = mapOf("Small" to "The count stays small.", "Even" to "The count stays even.")

            override fun state(state: ModelState) = listOf(if (state["count"].int == 0L) "Zero" else "Positive")

            override fun step(
                action: String,
                from: ModelState,
                to: ModelState
            ) = if (action == "Reset") null else TransitionLabel("press$action()")
        }

    private fun state(count: Long) = ModelState(mapOf("count" to TlaValue.IntValue(count)))

    private val graph =
        StateGraph(
            states = mapOf("a" to state(0), "b" to state(1), "c" to state(2)),
            initial = setOf("a"),
            steps = listOf(Step("a", "b", "Up"), Step("b", "c", "Up"), Step("c", "b", "Down"), Step("c", "a", "Reset"))
        )

    @Test
    fun `report gives the verdict of each rule and the shortest path to each broken rule in the words of the chart`() {
        val small = BrokenRule("Small", setOf(state(2)), listOf(TraceStep(null, state(0)), TraceStep("Up", state(1))))
        val even = BrokenRule("Even", setOf(state(0)), listOf(TraceStep(null, state(2)), TraceStep("Reset", state(0))))
        val deadlock = BrokenRule(BrokenRule.DEADLOCK, setOf(state(1)), emptyList())
        val result = CheckResult(graph, listOf("Small", "Even"), listOf(small, even, deadlock))

        val lines =
            report(
                "Counter",
                result,
                mapOf("Counter" to (view to buildChart(view, graph, result.broken)))
            ).lines()

        assertThat(lines.first()).startsWith("Model Counter: 3 states and 4 steps, 3 runs")
        assertThat(lines).containsSubsequence(
            "  breaks Small: The count stays small.",
            "  breaks Even: The count stays even.",
            "  1. Zero",
            "  2. pressUp() -> Positive",
            "  1. Positive",
            "  2. Reset -> Zero"
        )
        assertThat(lines).anyMatch { it.startsWith("  breaks NoDeadlock: ") }
    }

    @Test
    fun `report gives the hidden steps of each chart, and labels a path with the view that draws the step`() {
        val path = listOf(TraceStep(null, state(2)), TraceStep("Reset", state(0)))
        val result = CheckResult(graph, listOf("Small", "Odd"), listOf(BrokenRule("Small", setOf(state(0)), path)))
        val resets =
            object : ChartView by view {
                override val rules = mapOf("Odd" to "The count stays odd.")

                override fun step(
                    action: String,
                    from: ModelState,
                    to: ModelState
                ) = TransitionLabel("reset()", "lid\nis open", "count = 0").takeIf { action == "Reset" }
            }
        val charts =
            listOf("Counter" to view, "Reset" to resets).associate {
                it.first to
                    (it.second to buildChart(it.second, graph, emptyList()))
            }

        val lines = report("Counter", result, charts).lines()

        assertThat(lines).containsSubsequence(
            "Chart Counter: 2 states and 3 transitions.",
            "  Hidden steps that lead to another state: Reset",
            "Chart Reset: 2 states and 1 transitions.",
            "  Hidden steps that lead to another state: Up",
            "  Hidden steps that stay in one state: Down, Up",
            "  breaks Small: The count stays small.",
            "  holds  Odd: The count stays odd.",
            "  2. reset() [lid is open] [count = 0] -> Zero"
        )
    }

    @Test
    fun `report of a chart that draws every step lists no hidden steps`() {
        val steps = listOf(Step("a", "b", "Up"), Step("b", "a", "Down"))
        val upAndDown = StateGraph(mapOf("a" to state(0), "b" to state(1)), setOf("a"), steps)
        val result = CheckResult(upAndDown, listOf("Even"), emptyList())

        val lines =
            report(
                "UpAndDown",
                result,
                mapOf("UpAndDown" to (view to buildChart(view, upAndDown, result.broken)))
            ).lines()

        assertThat(lines.first()).startsWith("Model UpAndDown: 2 states and 2 steps, 2 runs")
        assertThat(lines).containsSequence("Chart UpAndDown: 2 states and 2 transitions.", "", "Rules:")
        assertThat(lines.last { it.isNotEmpty() }).isEqualTo("  holds  Even: The count stays even.")
    }
}
