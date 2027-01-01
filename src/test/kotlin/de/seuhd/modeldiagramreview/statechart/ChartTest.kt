package de.seuhd.modeldiagramreview.statechart

import de.seuhd.modeldiagramreview.renderSvg
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class ChartTest {
    private val view =
        object : ChartView {
            override val title = "Counter"
            override val rules = mapOf("Small" to "The count stays small.")

            override fun state(state: ModelState) =
                if (state["count"].int == 0L) listOf("Zero") else listOf("Positive", "count ${state["count"].int}")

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
            steps =
                listOf(
                    Step("a", "b", "Up"),
                    Step("b", "c", "Up"),
                    Step("c", "b", "Down"),
                    Step("c", "a", "Reset")
                )
        )

    @Test
    fun `buildChart hides the steps that the view hides`() {
        val chart = buildChart(view, graph, emptyList())

        assertThat(chart.hidden).isEmpty()
        assertThat(chart.hiddenChanges).containsExactly("Reset")
    }

    @Test
    fun `buildChart keeps the hidden steps that stay in one state apart from those that lead to another`() {
        val onlyUp =
            object : ChartView by coarse {
                override fun step(
                    action: String,
                    from: ModelState,
                    to: ModelState
                ) = view.step(action, from, to).takeIf { action == "Up" }
            }

        val chart = buildChart(onlyUp, graph, emptyList())

        assertThat(chart.hidden).containsExactly("Down")
        assertThat(chart.hiddenChanges).containsExactly("Reset")
    }

    @Test
    fun `buildChart marks a state whose model states all break a rule`() {
        val broken = BrokenRule("Small", setOf(state(2)), listOf(TraceStep(null, state(2))))

        val chart = buildChart(view, graph, listOf(broken))

        assertThat(chart.states.single { it.path.last() == "count 2" }.mark).isEqualTo(Mark.BREAKS)
    }

    @Test
    fun `toPlantUml draws an arrow back to an earlier state upwards`() {
        val source = toPlantUml(buildChart(view, graph, emptyList()), view.rules, "Toy")

        assertThat(source).contains("s2 -up-> s1 : pressDown()", "s1 --> s2 : pressUp()")
    }

    @Test
    fun `toPlantUml names the TLA+ model in the caption`() {
        val source = toPlantUml(buildChart(view, graph, emptyList()), view.rules, "Toy")

        assertThat(source.lines().single { it.startsWith("caption ") }).contains("Toy.tla")
    }

    @Test
    fun `toPlantUml writes a title with a line break on one line, so that PlantUML can render the chart`() {
        val titled =
            object : ChartView by view {
                override val title = "Coffee count of a user\r\n(FR-3)"
            }

        val source = toPlantUml(buildChart(titled, graph, emptyList()), view.rules, "Toy")

        assertThat(source.lines()).contains("title Coffee count of a user (FR-3)")
        assertThat(renderSvg(source)).contains(">Coffee count of a user (FR-3)<")
    }

    @Test
    fun `toPlantUml nests the states of a parent in a composite state`() {
        val source = toPlantUml(buildChart(view, graph, emptyList()), view.rules, "Toy")

        val composite = "state \"Positive\" as p0 {\n  state \"count 1\" as s1\n  state \"count 2\" as s2\n}"
        assertThat(source).contains(composite)
    }

    @Test
    fun `buildChart draws a step that stays in one chart state as a transition from the state to itself`() {
        val chart = buildChart(coarse, graph, emptyList())

        assertThat(chart.arrows).containsExactly(
            Arrow(listOf("Zero"), listOf("Positive"), TransitionLabel("pressUp()")),
            Arrow(listOf("Positive"), listOf("Positive"), TransitionLabel("pressDown()")),
            Arrow(listOf("Positive"), listOf("Positive"), TransitionLabel("pressUp()"))
        )
    }

    @Test
    fun `buildChart keeps the transitions of a trigger apart by their branches`() {
        val chart =
            buildChart(
                labeled {
                    TransitionLabel(
                        "press()",
                        branch =
                            if (it ==
                                2L
                            ) {
                                "count = 2"
                            } else {
                                "else"
                            }
                    )
                },
                branching,
                emptyList()
            )

        assertThat(chart.arrows).containsExactly(
            Arrow(path(0), path(1), TransitionLabel("press()", branch = "else")),
            Arrow(path(0), path(2), TransitionLabel("press()", branch = "count = 2"))
        )
    }

    @Test
    fun `buildChart accepts a trigger with a different guard for each of several states`() {
        val chart =
            buildChart(labeled { TransitionLabel("press()", guard = "next count = $it") }, branching, emptyList())

        assertThat(chart.arrows.map { (val to, val label) -> Pair(to, label.toString()) }).containsExactly(
            path(1) to "press() [next count = 1]",
            path(2) to "press() [next count = 2]"
        )
    }

    @Test
    fun `buildChart fails when the labels of a trigger do not tell its target states apart`() {
        val ambiguous =
            listOf<(Long) -> TransitionLabel>(
                { TransitionLabel("press()") },
                { TransitionLabel("press()", branch = "count > 0") },
                { TransitionLabel("press()", guard = "door is open") },
                { TransitionLabel("press()", branch = "count = 2".takeIf { _ -> it == 2L }) },
                { TransitionLabel("press()", guard = "door is open".takeIf { _ -> it == 2L }) }
            )

        for (label in ambiguous) {
            assertThatThrownBy { buildChart(labeled(label), branching, emptyList()) }
                .isInstanceOf(IllegalArgumentException::class.java)
                .hasMessageContaining("press()")
                .hasMessageContaining("Zero")
        }
    }

    private val branching =
        StateGraph(
            states = mapOf("a" to state(0), "b" to state(1), "c" to state(2)),
            initial = setOf("a"),
            steps = listOf(Step("a", "b", "Press"), Step("a", "c", "Press"))
        )

    private fun labeled(label: (Long) -> TransitionLabel): ChartView =
        object : ChartView by view {
            override fun step(
                action: String,
                from: ModelState,
                to: ModelState
            ) = label(to["count"].int)
        }

    @Test
    fun `buildChart marks a state that some of its model states break, and one that all of them break`() {
        val small = BrokenRule("Small", setOf(state(2)), listOf(TraceStep(null, state(2))))
        val tiny = BrokenRule("Tiny", setOf(state(1)), listOf(TraceStep(null, state(1))))

        val some = buildChart(coarse, graph, listOf(small)).states
        val all = buildChart(coarse, graph, listOf(tiny, small)).states

        assertThat(some.map { (path, mark, rules) -> Triple(path, mark, rules) }).containsExactly(
            Triple(listOf("Zero"), Mark.NONE, emptySet()),
            Triple(listOf("Positive"), Mark.MAY_BREAK, setOf("Small"))
        )
        assertThat(all.map { (val mark, val rules) -> mark to rules.toList() }).containsExactly(
            Mark.NONE to emptyList(),
            Mark.BREAKS to listOf("Small", "Tiny")
        )
    }

    @Test
    fun `buildChart orders the states breadth-first from the start and the arrows by their ends`() {
        val graph =
            StateGraph(
                states = listOf(0L, 1L, 2L, 3L, 5L, 4L).associate { "$it" to state(it) },
                initial = setOf("0"),
                steps =
                    listOf(
                        Step("3", "1", "Down"),
                        Step("0", "2", "Up"),
                        Step("0", "3", "Jump"),
                        Step("2", "1", "Down"),
                        Step("3", "2", "Down"),
                        Step("0", "2", "Skip")
                    )
            )

        val withGuards =
            object : ChartView by view {
                override fun step(
                    action: String,
                    from: ModelState,
                    to: ModelState
                ) = view.step(action, from, to)?.let {
                    if (from["count"].int ==
                        3L
                    ) {
                        it.copy(branch = if (to["count"].int > 1) "count > 1" else "else")
                    } else {
                        it
                    }
                }
            }

        val chart = buildChart(withGuards, graph, emptyList())

        assertThat(chart.states.map { it.path.last() })
            .containsExactly("Zero", "count 2", "count 3", "count 1", "count 4", "count 5")
        assertThat(chart.arrows).containsExactly(
            Arrow(path(0), path(2), TransitionLabel("pressSkip()")),
            Arrow(path(0), path(2), TransitionLabel("pressUp()")),
            Arrow(path(0), path(3), TransitionLabel("pressJump()")),
            Arrow(path(2), path(1), TransitionLabel("pressDown()")),
            Arrow(path(3), path(2), TransitionLabel("pressDown()", branch = "count > 1")),
            Arrow(path(3), path(1), TransitionLabel("pressDown()", branch = "else"))
        )
    }

    private fun path(count: Long) = view.state(state(count))

    private val coarse =
        object : ChartView by view {
            override fun state(state: ModelState) = listOf(if (state["count"].int == 0L) "Zero" else "Positive")
        }
}
