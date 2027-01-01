package de.seuhd.modeldiagramreview.statechart

import de.seuhd.modeldiagramreview.UsageException
import de.seuhd.modeldiagramreview.placesAndKinds
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.io.path.writeText

/** Runs TLC from mise.toml, or from the environment variable TLA2TOOLS, on a counter that stops at 2. */
class StatechartsTest {
    private val spec =
        """
        ---- MODULE Counter ----
        EXTENDS Naturals
        VARIABLE count
        Init == count = 0
        Up == count < 2 /\ count' = count + 1
        Next == Up
        Small == count < 2
        ====
        """.trimIndent()

    private val view =
        object : ChartView {
            override val title = "Counter"
            override val rules = mapOf("Small" to "The count stays below 2.")

            override fun state(state: ModelState) = listOf("count ${state["count"].int}")

            override fun step(
                action: String,
                from: ModelState,
                to: ModelState
            ) = TransitionLabel("press$action()")
        }

    private fun models(dir: Path): Path {
        val models = dir.resolve("tla").createDirectories()
        models.resolve("Counter.tla").writeText(spec)
        models.resolve("Counter.cfg").writeText("INIT Init\nNEXT Next\nINVARIANT Small\n")
        return models
    }

    private fun run(
        dir: Path,
        command: String,
        vararg options: String,
        views: Map<String, ChartView> = mapOf("Counter" to view)
    ): List<String> {
        val paths = listOf("tla", "charts", "work").map { dir.resolve(it).toString() }
        return runStatechartCommand(arrayOf(command, *paths.toTypedArray(), *options), views) {
            Tlc(javaCommand(), tla2tools(System.getenv(), Path.of(".config/model-diagram-review").toAbsolutePath()))
        }
    }

    @Test
    fun `write-statecharts draws the chart of each model and reports the shortest path to each broken rule`(
        @TempDir dir: Path
    ) {
        models(dir)
        val printed = ByteArrayOutputStream()
        val out = System.out
        System.setOut(PrintStream(printed, true, Charsets.UTF_8))

        val problems =
            try {
                run(dir, "write-statecharts")
            } finally {
                System.setOut(out)
            }

        val chart = dir.resolve("charts/Counter.puml").readText()
        val report = dir.resolve("work/Counter/report.txt").readText()
        assertThat(problems).isEmpty()
        assertThat(printed.toString(Charsets.UTF_8)).startsWith(report)
        assertThat(chart).contains(
            "title Counter",
            "s0 --> s1 : pressUp()",
            "| count 2 | NoDeadlock\\nThe count stays below 2. |"
        )
        assertThat(dir.resolve("charts/Counter.svg").readText()).startsWith("<svg")
        assertThat(report.lines().first()).contains("Counter", "3 states", "2 steps", "2 runs")
        assertThat(report).contains(
            "  breaks Small: The count stays below 2.",
            "  breaks NoDeadlock: $NO_SENTENCE",
            "  3. pressUp() -> count 2"
        )
    }

    @Test
    fun `a model with two charts has one report, and check-statecharts reports each of its broken rules once`(
        @TempDir dir: Path
    ) {
        models(dir)
        val second =
            object : ChartView by view {
                override val model = "Counter"
                override val title = "Counter of an admin"
                override val rules = emptyMap<String, String>()
            }
        val views = mapOf("Counter" to view, "Admin" to second)

        run(dir, "write-statecharts", views = views)
        val problems = run(dir, "check-statecharts", views = views)

        assertThat(
            dir.resolve("charts/Admin.puml").readText()
        ).contains("title Counter of an admin", "Counter.tla", "The count stays below 2.")
        assertThat(dir.resolve("work/Counter/report.txt").readText()).contains("Chart Counter: ", "Chart Admin: ")
        assertThat(placesAndKinds(problems).map { it.second }).containsExactly("broken-rule", "broken-rule")
    }

    @Test
    fun `check-statecharts reports each broken rule and each chart that differs from its model`(
        @TempDir dir: Path
    ) {
        models(dir)
        run(dir, "write-statecharts")
        val chart = dir.resolve("charts/Counter.puml")
        chart.writeText(chart.readText().replace("Counter", "Old counter"))
        val report = dir.resolve("work/Counter/report.txt")

        val problems = run(dir, "check-statecharts", "--write-task=:doc:charts")

        val model = "${dir.resolve("tla/Counter.tla")}"
        assertThat(placesAndKinds(problems)).containsExactly(
            "$chart" to "outdated-chart",
            null to "advice",
            model to "broken-rule",
            model to "broken-rule"
        )
        assertThat(problems[1]).contains(":doc:charts")
        assertThat(problems[2]).contains("Small", "$report")
        assertThat(problems[3]).contains("NoDeadlock", "$report")
    }

    @Test
    fun `both commands keep the order of the arrows in a committed chart, which another platform can choose`(
        @TempDir dir: Path
    ) {
        models(dir)
        run(dir, "write-statecharts")
        val chart = dir.resolve("charts/Counter.puml")
        val reversed =
            chart
                .readLines()
                .filter { "-->" in it }
                .reversed()
                .iterator()
        val otherOrder = chart.readLines().joinToString("") { (if ("-->" in it) reversed.next() else it) + "\n" }
        chart.writeText(otherOrder)

        val stale = run(dir, "check-statecharts")
        run(dir, "write-statecharts")
        val current = run(dir, "check-statecharts")

        assertThat(placesAndKinds(stale)).contains("${dir.resolve("charts/Counter.svg")}" to "outdated-chart")
        assertThat(placesAndKinds(stale).map { it.first }).doesNotContain("$chart")
        assertThat(chart.readText()).isEqualTo(otherOrder)
        assertThat(placesAndKinds(current).map { it.second }).containsExactly("broken-rule", "broken-rule")
    }

    @Test
    fun `check-statecharts names the command of the option write-command, and without an option no build tool`(
        @TempDir dir: Path
    ) {
        models(dir)
        run(dir, "write-statecharts")
        val chart = dir.resolve("charts/Counter.puml")
        chart.writeText(chart.readText().replace("Counter", "Old counter"))

        val command = run(dir, "check-statecharts", "--write-command=mvn -q exec:java@charts").take(2)
        val plain = run(dir, "check-statecharts").take(2)

        assertThat(placesAndKinds(command)).containsExactly("$chart" to "outdated-chart", null to "advice")
        assertThat(placesAndKinds(plain)).containsExactly("$chart" to "outdated-chart", null to "advice")
        assertThat(command[1]).contains("`mvn -q exec:java@charts`")
        assertThat(plain[1]).contains("write-statecharts").doesNotContain("gradle", ":models:")
    }

    @Test
    fun `check-statecharts reports a sentence of the view for a rule that the configuration does not check`(
        @TempDir dir: Path
    ) {
        models(dir).resolve("Counter.cfg").writeText("INIT Init\nNEXT Next\nCHECK_DEADLOCK FALSE\n")
        run(dir, "write-statecharts")

        val problems = run(dir, "check-statecharts")

        assertThat(placesAndKinds(problems))
            .containsExactly("${dir.resolve("tla/Counter.cfg")}" to "sentence-for-unchecked-rule", null to "advice")
        assertThat(problems[0]).contains("Small")
    }

    @Test
    fun `check-statecharts reports a chart whose model has no view`(
        @TempDir dir: Path
    ) {
        models(dir).resolve("Counter.cfg").writeText("INIT Init\nNEXT Next\nINVARIANT Small\nCHECK_DEADLOCK FALSE\n")
        run(dir, "write-statecharts")
        val charts = dir.resolve("charts")
        val removed = charts.resolve("Removed.puml")
        charts.resolve("Counter.puml").copyTo(removed)

        val problems = run(dir, "check-statecharts")

        assertThat(placesAndKinds(problems).filterNot { it.second == "broken-rule" })
            .containsExactly("$removed" to "chart-without-view", null to "advice")
    }

    @Test
    fun `check-statecharts fails and names the log of TLC when TLC stops without checking the model`(
        @TempDir dir: Path
    ) {
        models(dir).resolve("Counter.tla").writeText(spec.replace("Up == count < 2", "Up == count <"))

        assertThatThrownBy { run(dir, "check-statecharts") }
            .isInstanceOf(IllegalStateException::class.java)
            .hasMessageContaining(dir.resolve("work/Counter/graph/tlc.out").toString())
    }

    @Test
    fun `a model without rules needs one run of TLC, and CHECK_DEADLOCK FALSE turns off the check for deadlocks`(
        @TempDir dir: Path
    ) {
        models(dir).resolve("Counter.cfg").writeText("INIT Init\nNEXT Next\nCHECK_DEADLOCK FALSE\n")

        run(dir, "write-statecharts")

        val report = dir.resolve("work/Counter/report.txt").readText()
        assertThat(report).startsWith("Model Counter: 3 states and 2 steps, 1 runs").doesNotContain("NoDeadlock")
    }

    @Test
    fun `the statechart commands refuse a mode of an earlier release and a check option on write, before TLC runs`(
        @TempDir dir: Path
    ) {
        models(dir)
        val paths = listOf("tla", "charts", "work").map { dir.resolve(it).toString() }.toTypedArray()

        val refused =
            listOf(
                arrayOf("write", *paths),
                arrayOf("statechart", "check", *paths),
                arrayOf("write-statecharts", *paths, "--write-task=:doc:charts")
            ).map { args ->
                runCatching { runStatechartCommand(args, mapOf("Counter" to view)) { error("TLC ran") } }
                    .exceptionOrNull()
            }

        assertThat(refused).allSatisfy { assertThat(it).hasMessageContaining("check-statecharts") }
        assertThat(
            refused.map { (it as UsageException).kind }
        ).containsExactly("usage-error", "usage-error", "unknown-option")
        assertThat(dir.resolve("charts")).doesNotExist()
    }

    @Test
    fun `runStatecharts writes the chart of each model and returns when write-statecharts reports no problem`(
        @TempDir dir: Path
    ) {
        models(dir)
        val paths = listOf("tla", "charts", "work").map { dir.resolve(it).toString() }

        runStatecharts(arrayOf("write-statecharts", *paths.toTypedArray()), mapOf("Counter" to view))

        assertThat(dir.resolve("charts/Counter.puml")).exists()
    }
}
