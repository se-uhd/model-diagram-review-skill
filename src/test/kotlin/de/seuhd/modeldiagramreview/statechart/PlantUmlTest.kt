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
        val off = state("light is off")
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
            "s0 --> s1 : press()",
            "c0 -up-> s0 : [level = 0]",
            "c0 -up-> s1 : [level < 5]",
            "c0 --> s2 : [else]",
            "s1 --> c0 : turn()",
            "s2 --> s2 : blink()"
        )
    }

    @Test
    fun `a trigger with one branch leads to a choice as well, because a branch holds after the trigger`() {
        val off = state("light is off")
        val on = state("light is on")

        val lines = lines(chart(listOf(off, on), listOf(arrow(on, off, "turn()", "level = 0"))))

        assertThat(lines).contains("state c0 <<choice>>", "s1 --> c0 : turn()", "c0 -up-> s0 : [level = 0]")
    }

    @Test
    fun `a guard stands below the trigger of its transition, also before a choice`() {
        val off = state("light is off")
        val on = state("light is on")
        val arrows =
            listOf(
                arrow(off, on, "press()", guard = "plugged in"),
                arrow(on, off, "turn()", "level = 0", guard = "plugged in"),
                arrow(on, on, "turn()", "else", guard = "plugged in")
            )

        val lines = lines(chart(listOf(off, on), arrows))

        assertThat(lines).contains(
            "s0 --> s1 : press()\\n[plugged in]",
            "s1 --> c0 : turn()\\n[plugged in]",
            "c0 -up-> s0 : [level = 0]",
            "c0 -up-> s1 : [else]"
        )
        assertThat(lines.filter { "<<choice>>" in it }).hasSize(1)
    }

    @Test
    fun `a text that is longer than each state name and wider than half of the longest text breaks into two lines`() {
        val off = state("light is off")
        val arrow = arrow(off, off, "when bulb is broken", guard = "light is on a timer and plugged in")

        assertThat(lines(chart(listOf(off), listOf(arrow))))
            .contains("s0 --> s0 : when bulb is broken\\n[light is on a timer\\nand plugged in]")
    }

    @Test
    fun `a state with several loops is so high that no loop runs through the label of another`() {
        val on = state("light is switched on")
        val dim = arrow(on, on, "dim the light by one level", guard = "level of the light is above 1")
        val off = arrow(on, on, "wait()")

        val one = toPlantUml(chart(listOf(on), listOf(dim)), emptyMap(), "Lamp")
        val two = toPlantUml(chart(listOf(on), listOf(dim, off)), emptyMap(), "Lamp")
        val three = toPlantUml(chart(listOf(on), listOf(dim, off, off)), emptyMap(), "Lamp")

        assertThat(one.lines()).contains("state \"light is switched on\" as s0")
        assertThat(two.lines()).contains("state \"\\n\\n\\nlight is switched on\\n\\n\\n\" as s0")
        assertThat(listOf(one, two, three).map { ChartDrawing(renderSvg(it)).linesThroughTexts }).containsOnly(0)
        assertThat(ChartDrawing(renderSvg(two.replace("\\n\\n\\n", ""))).linesThroughTexts).isPositive()
    }

    @Test
    fun `a backslash at the end of a line stays apart from the line break, which PlantUML would show as text`() {
        val disk = state("C:\\")
        val loop = arrow(disk, disk, "save()", guard = "a > 0 /\\ b > 0")

        val lines = lines(chart(listOf(disk), listOf(loop, loop)))

        assertThat(lines).contains(
            "state \"\\n\\nC:\\ \\n\\n\" as s0",
            "s0 --> s0 : save()\\n[a > 0 /\\ \\nb > 0]"
        )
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
    fun `toPlantUml replaces quotes, the bars in the legend, and each line break`() {
        val states = listOf(state("say \"hi\"", mark = Mark.BREAKS, rules = setOf("Polite")), state("a|b\nc"))
        val arrows = listOf(arrow(states[0], states[1], "x \"y\"\n|z"))

        val lines = lines(chart(states, arrows), mapOf("Polite" to "Say \"please\"\n| thanks"))

        assertThat(lines.single { it.startsWith("state \"say") }).startsWith("state \"say 'hi'\" as s0 ")
        assertThat(lines).contains(
            "state \"a|b c\" as s1",
            "s0 --> s1 : x 'y' |z",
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
