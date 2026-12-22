package de.seuhd.modeldiagramreview

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.catchThrowableOfType
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream

class ArgumentsTest {
    private val usage = "write-tool <in> <out> | check-tool <in> <out> [--task=<task>]"

    private fun parse(vararg args: String) =
        Arguments.parse(arrayOf(*args), 2, mapOf("write-tool" to emptySet(), "check-tool" to setOf("task")), usage)

    @Test
    fun `parse separates the command, the positional arguments, and the options`() {
        val arguments = parse("check-tool", "in", "--task=:docs:write", "out")

        assertThat(arguments.command).isEqualTo("check-tool")
        assertThat(arguments.positional).containsExactly("in", "out")
        assertThat(arguments.option("task", ":models:write")).isEqualTo(":docs:write")
    }

    @Test
    fun `option returns the default when the arguments do not set the option`() {
        assertThat(parse("check-tool", "in", "out").option("task", ":models:write")).isEqualTo(":models:write")
    }

    private fun refusal(vararg args: String): Pair<String?, String> {
        val refusal = catchThrowableOfType(UsageException::class.java) { parse(*args) }
        assertThat(refusal?.message).contains(usage)
        return placesAndKinds(listOfNotNull(refusal?.message)).single()
    }

    @Test
    fun `parse refuses a command that the map does not name, such as a mode of an earlier release`() {
        assertThat(refusal("check", "in", "out")).isEqualTo(null to "usage-error")
    }

    @Test
    fun `parse refuses a missing positional argument`() {
        assertThat(refusal("write-tool", "in")).isEqualTo(null to "usage-error")
    }

    @Test
    fun `parse refuses an unknown option, an option of another command, and an option without a value`() {
        assertThat(
            listOf(
                refusal("check-tool", "in", "out", "--color=red"),
                refusal("write-tool", "in", "out", "--task=:docs:write"),
                refusal("check-tool", "in", "out", "--task")
            )
        ).containsExactly(null to "unknown-option", null to "unknown-option", null to "missing-option-value")
    }

    @Test
    fun `formatRow puts the place before the kind, and appendAdvice adds a row of advice only after rows`() {
        val rows = listOf(formatRow("outdated-chart", "The chart differs.", "docs/A.svg"))

        assertThat(placesAndKinds(appendAdvice(rows, "Write the charts.")))
            .containsExactly("docs/A.svg" to "outdated-chart", null to "advice")
        assertThat(appendAdvice(emptyList(), "Write the charts.")).isEmpty()
    }

    @Test
    fun `writeInstruction names the command of an option, the Gradle task of an option, or else the write command`() {
        val options = mapOf("check-tool" to setOf(Arguments.WRITE_COMMAND, Arguments.WRITE_TASK))
        val instruction = { option: String? ->
            Arguments
                .parse(listOfNotNull("check-tool", option).toTypedArray(), 0, options, usage)
                .writeInstruction("write-tool")
        }

        assertThat(instruction("--write-command=make charts")).contains("`make charts`")
        assertThat(instruction("--write-task=:docs:charts")).contains("`gradle :docs:charts`")
        assertThat(instruction(null)).contains("write-tool").doesNotContain("gradle", "`")
    }

    @Test
    fun `exitCode gives 2 for refused arguments, 1 for problems, and 0 without them, and prints each message`() {
        val err = ByteArrayOutputStream()
        val print = PrintStream(err, true)

        val codes =
            listOf(
                exitCode(print) { parse("draw", "in", "out").positional },
                exitCode(print) { listOf("a problem", "another problem") },
                exitCode(print) { emptyList() }
            )

        assertThat(codes).containsExactly(2, 1, 0)
        val lines = err.toString().lines().filter { it.isNotEmpty() }
        assertThat(placesAndKinds(lines.take(1))).containsExactly(null to "usage-error")
        assertThat(lines.drop(1)).containsExactly("a problem", "another problem")
    }
}
