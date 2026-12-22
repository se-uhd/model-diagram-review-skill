package de.seuhd.modeldiagramreview

import java.io.PrintStream

/**
 * The command-line arguments of a library command: the name of the command, the positional arguments after it, and the
 * options in the form `--name=value`.
 *
 * @property command the name of the command, such as `check-statecharts`
 * @property positional the arguments after the name of the command that do not start with `--`
 * @property options the value of each option, by its name without `--`
 */
class Arguments(
    val command: String,
    val positional: List<String>,
    private val options: Map<String, String>
) {
    /**
     * Returns the value of the option [name], or [default] when the arguments do not set it.
     *
     * @param name the name of the option without `--`
     * @param default the value when the option is missing
     */
    fun option(
        name: String,
        default: String
    ): String = options[name] ?: default

    /**
     * Returns the instruction after a message about a diagram that differs: run the command of `--write-command`, the
     * Gradle task of `--write-task`, or, without either option, the command [write] with the same directories.
     */
    fun writeInstruction(write: String): String =
        options[WRITE_COMMAND]?.let { "Run `$it` and commit it." }
            ?: options[WRITE_TASK]?.let { "Run `gradle $it` and commit it." }
            ?: "Run the command $write with the same directories, and commit it."

    companion object {
        /** The option for the command that writes the diagrams, such as `mvn -q exec:java@diagrams`. */
        const val WRITE_COMMAND = "write-command"

        /** The option for the Gradle task that writes the diagrams, such as `:models:writeStatecharts`. */
        const val WRITE_TASK = "write-task"

        /**
         * Parses [args] and fails with a [UsageException] that holds [usage] when the first argument names no command
         * of [commands], when the number of positional arguments is not [positional], or when an option is not one of
         * the options of the command, also an option of an earlier release.
         *
         * @param args the arguments of `main`, starting with the name of the command
         * @param positional the number of positional arguments after the name of the command
         * @param commands the names of the options that each command accepts, by the name of the command
         * @param usage the usage lines of the commands, each of which starts with the name of the command
         */
        fun parse(
            args: Array<String>,
            positional: Int,
            commands: Map<String, Set<String>>,
            usage: String
        ): Arguments {
            val known = commands[args.firstOrNull()] ?: throw UsageException(USAGE_ERROR, "Usage: $usage")
            val (flags, values) = args.drop(1).partition { it.startsWith("--") }
            val options = flags.associate { flag -> option(flag, known, usage) }
            if (values.size != positional) throw UsageException(USAGE_ERROR, "Usage: $usage")
            return Arguments(args[0], values, options)
        }

        private fun option(
            flag: String,
            known: Set<String>,
            usage: String
        ): Pair<String, String> {
            val name = flag.removePrefix("--").substringBefore("=")
            if (name !in known) throw UsageException(UNKNOWN_OPTION, "Unknown option $flag. Usage: $usage")
            if ("=" !in flag) {
                throw UsageException(MISSING_OPTION_VALUE, "$flag needs a value, as in $flag=<value>. Usage: $usage")
            }
            return name to flag.substringAfter("=")
        }

        private const val USAGE_ERROR = "usage-error"
        private const val UNKNOWN_OPTION = "unknown-option"
        private const val MISSING_OPTION_VALUE = "missing-option-value"
    }
}

/** Arguments that a library command refuses, such as an unknown option, with the row of the [kind] of the refusal. */
class UsageException(
    val kind: String,
    message: String
) : IllegalArgumentException(formatRow(kind, message))

/**
 * Returns the output row `<place>: [<kind>] <message>`, or `[<kind>] <message>` without a [place], as in
 * `docs/statecharts/Order.svg: [outdated-chart] The chart differs from the model Order.`
 */
fun formatRow(
    kind: String,
    message: String,
    place: Any? = null
): String = if (place == null) "[$kind] $message" else "$place: [$kind] $message"

/**
 * Returns [rows], which are all of one kind, followed by the row of the kind `advice` with [advice], or an empty list
 * when [rows] is empty.
 */
fun appendAdvice(
    rows: List<String>,
    advice: String
): List<String> = if (rows.isEmpty()) rows else rows + formatRow(ADVICE, advice)

private const val ADVICE = "advice"

/**
 * Runs [command] and returns its exit code: 2 for a [UsageException], 1 when [command] returns rows of problems, and 0
 * otherwise. The row of the exception or the rows of the problems go to [err].
 */
fun exitCode(
    err: PrintStream,
    command: () -> List<String>
): Int =
    try {
        val problems = command()
        if (problems.isEmpty()) {
            0
        } else {
            err.println(problems.joinToString("\n"))
            1
        }
    } catch (e: UsageException) {
        err.println(e.message)
        2
    }
