package de.seuhd.modeldiagramreview.statechart

import de.seuhd.modeldiagramreview.renderSvg
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test

class PlantUmlTest {
    private fun state(
        vararg path: String,
        mark: Mark = Mark.NONE,
        rules: Set<String> = emptySet()
    ) = ChartState(path.toList(), mark, rules)

    private fun chart(
        states: List<ChartState>,
        arrows: List<Arrow> = emptyList(),
        initial: List<ChartState> = states.take(1),
        hiddenChanges: Set<String> = emptySet()
    ) = Chart("Lamp", states, initial.map { it.path }, arrows, emptySet(), hiddenChanges)

    private fun arrow(
        from: ChartState,
        to: ChartState,
        trigger: String,
        branch: String? = null,
        guard: String? = null
    ) = Arrow(from.path, to.path, TransitionLabel(trigger, guard, branch))

    private fun lines(
        chart: Chart,
        rules: Map<String, String> = emptyMap()
    ) = toPlantUml(chart, rules, "Lamp").lines()

    @Test
    fun `a chart names its model in the caption and has no legend without a marked state`() {
        val lines = lines(chart(listOf(state("Off"))))

        assertThat(lines).contains("title Lamp", "state \"Off\" as s0", "[*] --> s0").doesNotContain("legend right")
        assertThat(lines.single { it.startsWith("caption ") }).endsWith(" Lamp.tla.")
    }

    @Test
    fun `a trigger with several branches leads to one choice in the composite state of its source`() {
        val off = state("off")
        val dim = state("on", "dim")
        val bright = state("on", "bright")
        val arrows =
            listOf(
                arrow(off, dim, "press()"),
                arrow(dim, off, "turn()", "level = 0"),
                arrow(dim, dim, "turn()", "level < 5"),
                arrow(dim, bright, "turn()", "else"),
                arrow(bright, bright, "blink()")
            )

        val lines = lines(chart(listOf(off, dim, bright), arrows))

        assertThat(
            lines
        ).containsSequence("  state \"dim\" as s1", "  state c0 <<choice>>", "  state \"bright\" as s2", "}")
        assertThat(lines.filter { "<<choice>>" in it }).hasSize(1)
        assertThat(lines).containsSequence(
            "[*] --> s0",
            "c0 -up-> s0 : [level = 0]",
            "c0 -up-> s1 : [level < 5]",
            "s2 --> s2 : blink()",
            "c0 --> s2 : [else]",
            "s1 --> c0 : turn()",
            "s0 --> s1 : press()"
        )
    }

    @Test
    fun `a trigger with one branch leads to a choice as well, because a branch holds after the trigger`() {
        val off = state("off")
        val on = state("on")

        val lines = lines(chart(listOf(off, on), listOf(arrow(on, off, "turn()", "level = 0"))))

        assertThat(lines).contains("state c0 <<choice>>", "s1 --> c0 : turn()", "c0 -up-> s0 : [level = 0]")
    }

    @Test
    fun `a guard stands in the label of its transition, and before a choice in the label of its trigger`() {
        val off = state("off")
        val on = state("on")
        val arrows =
            listOf(
                arrow(off, on, "press()", guard = "door is open"),
                arrow(on, off, "turn()", "level = 0", guard = "door is open"),
                arrow(on, on, "turn()", "else", guard = "door is open")
            )

        val lines = lines(chart(listOf(off, on), arrows))

        assertThat(lines).contains(
            "s0 --> s1 : press() [door is open]",
            "s1 --> c0 : turn() [door is open]",
            "c0 -up-> s0 : [level = 0]",
            "c0 -up-> s1 : [else]"
        )
        assertThat(lines.filter { "<<choice>>" in it }).hasSize(1)
    }

    @Test
    fun `a chart with several initial states has one arrow from the start, to a choice between them`() {
        val states = listOf(state("off"), state("on"))

        val lines = lines(chart(states, initial = states))

        assertThat(lines).contains("state start <<choice>>", "start --> s0", "start --> s1")
        assertThat(lines.filter { it.startsWith("[*]") }).containsExactly("[*] --> start")
    }

    @Test
    fun `the caption says when the chart leaves out a step that leads to another state`() {
        val complete = lines(chart(listOf(state("off")))).single { it.startsWith("caption ") }
        val incomplete =
            lines(
                chart(listOf(state("off")), hiddenChanges = setOf("Break"))
            ).single { it.startsWith("caption ") }

        assertThat(incomplete).startsWith("$complete\\n")
    }

    @Test
    fun `of two arrows between two states, the one that points down is on the left`() {
        val on = state("on")
        val off = state("off")
        val arrows = listOf(arrow(off, on, "press()"), arrow(on, off, "release()"))

        val svg = renderSvg(toPlantUml(chart(listOf(off, on), arrows), emptyMap(), "Lamp"))

        assertThat(left(svg, "press()")).isLessThan(left(svg, "release()"))
    }

    private fun left(
        svg: String,
        label: String
    ) = checkNotNull(Regex("""<text x="([\d.]+)"[^>]*>${Regex.escape(label)}<""").find(svg)).groupValues[1].toDouble()

    @Test
    fun `toPlantUml replaces the quotes and line breaks that PlantUML would misread, and the bars in the legend`() {
        val states = listOf(state("say \"hi\"", mark = Mark.BREAKS, rules = setOf("Polite")), state("a|b\nc"))
        val arrows = listOf(arrow(states[0], states[1], "x \"y\" | z"))

        val lines = lines(chart(states, arrows), mapOf("Polite" to "Say \"please\"\n| thanks"))

        assertThat(lines.single { it.startsWith("state \"say") }).startsWith("state \"say 'hi'\" as s0 ")
        assertThat(lines).contains(
            "state \"a|b c\" as s1",
            "s0 --> s1 : x 'y' | z",
            "| say 'hi' | Say 'please' / thanks |"
        )
    }

    @Test
    fun `a state that breaks a rule is red, one that may break it is orange, and the legend lists the rules of each`() {
        val states =
            listOf(
                state("A", mark = Mark.BREAKS, rules = setOf("First", "Second")),
                state("B", mark = Mark.MAY_BREAK, rules = setOf("First")),
                state("C")
            )

        val lines = lines(chart(states), mapOf("First" to "The first rule."))

        assertThat(lines).contains(
            "state \"A\" as s0 #FFECEE;line:E72E3B;line.bold;text:CD2834",
            "state \"B\" as s1 #FFF3E6;line:E8730C;line.bold;text:B85A06",
            "state \"C\" as s2",
            "| A | The first rule.\\nSecond |"
        )
        assertThat(lines.single { it.startsWith("| B |") }).contains("some").endsWith(" The first rule. |")
        assertThat(lines.filter { it.startsWith("| ") }).hasSize(2)
    }

    @Test
    fun `toPlantUml numbers the composite states in the order of the chart and nests their states`() {
        val states = listOf(state("P", "x"), state("P", "y"), state("Q", "R", "z"), state("w"))

        val source = toPlantUml(chart(states), emptyMap(), "Lamp")

        assertThat(source).contains(
            """
            state "P" as p0 {
              state "x" as s0
              state "y" as s1
            }
            state "Q" as p1 {
              state "R" as p2 {
                state "z" as s2
              }
            }
            state "w" as s3
            """.trimIndent()
        )
    }

    @Test
    fun `toPlantUml fails when a label names both a state and a composite state`() {
        val chart = chart(listOf(state("Busy"), state("Busy", "printing")))

        assertThatThrownBy { toPlantUml(chart, emptyMap(), "Lamp") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("[Busy]")
    }
}
