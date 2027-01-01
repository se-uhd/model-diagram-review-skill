package de.seuhd.modeldiagramreview.statechart

import de.seuhd.modeldiagramreview.Arguments
import de.seuhd.modeldiagramreview.appendAdvice
import de.seuhd.modeldiagramreview.exitCode
import de.seuhd.modeldiagramreview.findOutdatedDiagrams
import de.seuhd.modeldiagramreview.formatRow
import de.seuhd.modeldiagramreview.unknownDiagrams
import de.seuhd.modeldiagramreview.writeDiagrams
import java.nio.file.Path
import kotlin.io.path.isRegularFile
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.system.exitProcess

private const val POSITIONAL = 3

private const val WRITE = "write-statecharts"

private const val CHECK = "check-statecharts"

private const val USAGE =
    "$WRITE <model directory> <chart directory> <work directory> | $CHECK <model directory> <chart directory> " +
        "<work directory> [--${Arguments.WRITE_COMMAND}=<command> | --${Arguments.WRITE_TASK}=<task>]"

private val COMMANDS = mapOf(WRITE to emptySet(), CHECK to setOf(Arguments.WRITE_COMMAND, Arguments.WRITE_TASK))

private const val OUTDATED_CHART = "outdated-chart"

private const val BROKEN_RULE = "broken-rule"

private const val SENTENCE_FOR_UNCHECKED_RULE = "sentence-for-unchecked-rule"

private const val CHART_WITHOUT_VIEW = "chart-without-view"

private class Settings(
    val write: Boolean,
    val models: Path,
    val charts: Path,
    val work: Path,
    val advice: String
)

private class Problems(
    val outdated: List<String>,
    val broken: List<String>,
    val unchecked: List<String>
)

/**
 * Runs [runStatechartCommand] with TLC from [tla2tools] and ends the JVM with exit code 1 when it reports a problem
 * and 2 for arguments that it refuses. The `main` function of a repository calls it with the views of its models.
 *
 * @param args the arguments of [runStatechartCommand]
 * @param views the view of each chart, by chart name
 */
fun runStatecharts(
    args: Array<String>,
    views: Map<String, ChartView>
) {
    val code = exitCode(System.err) { runStatechartCommand(args, views) { Tlc(javaCommand(), tla2tools()) } }
    if (code != 0) exitProcess(code)
}

/**
 * Checks the TLA+ model of each view with TLC and writes its report. `write-statecharts` writes each chart as PlantUML
 * source and SVG. `check-statecharts` returns a row of each chart that differs from its model, each broken rule, each
 * view sentence for a rule that the TLC configuration does not check, and each chart without a view.
 *
 * @param args the command, the model, chart, and work directories, and `--write-command` or `--write-task`
 * @param views the view of each chart, by chart name
 * @param tlc creates the TLC runner once [Arguments.parse] has accepted the arguments
 * @return the rows of the problems, the rows of each kind followed by a row of advice, or an empty list
 */
fun runStatechartCommand(
    args: Array<String>,
    views: Map<String, ChartView>,
    tlc: () -> Tlc
): List<String> {
    val arguments = Arguments.parse(args, POSITIONAL, COMMANDS, USAGE)
    val [models, charts, work] = arguments.positional.map { Path.of(it) }
    val settings = Settings(arguments.command == WRITE, models, charts, work, arguments.writeInstruction(WRITE))
    val runner = tlc()
    val problems =
        views.entries
            .groupBy({ it.value.model ?: it.key }, { it.toPair() })
            .mapNotNull { [model, entries] -> process(model, entries.toMap(), settings, runner) }
    if (settings.write) return emptyList()
    val known = views.keys.flatMap { listOf(charts.resolve("$it.puml"), charts.resolve("$it.svg")) }
    val withoutView =
        unknownDiagrams(
            charts,
            known
        ).map { formatRow(CHART_WITHOUT_VIEW, "The chart belongs to no model with a view.", it) }
    return buildList {
        addAll(appendAdvice(problems.flatMap { it.outdated }, settings.advice))
        addAll(problems.flatMap { it.broken })
        addAll(
            appendAdvice(
                problems.flatMap { it.unchecked },
                "Restore the INVARIANT, or delete the sentence when the stakeholder no longer needs the rule."
            )
        )
        addAll(appendAdvice(withoutView, "Delete the chart, or add a view for its model."))
    }
}

private fun process(
    name: String,
    views: Map<String, ChartView>,
    settings: Settings,
    tlc: Tlc
): Problems? {
    val work = settings.work.resolve(name)
    work.toFile().deleteRecursively()
    val model = settings.models.resolve("$name.tla")
    val config = settings.models.resolve("$name.cfg")
    val result = tlc.check(model, config, work)
    val charts = views.mapValues { [_, view] -> view to buildChart(view, result.graph, result.broken) }
    val reportFile = work.resolve("report.txt")
    reportFile.writeText(report(name, result, charts))
    println(reportFile.readText())
    val sentences = buildMap { views.values.forEach { view -> view.rules.forEach(::putIfAbsent) } }
    val files =
        charts
            .flatMap { [chartName, entry] ->
                val file = settings.charts.resolve("$chartName.puml")
                val source = drawnSource(file, toPlantUml(entry.second, sentences, name))
                listOf(
                    file to source,
                    settings.charts.resolve("$chartName.svg") to drawChart(source)
                )
            }.toMap()
    if (settings.write) {
        writeDiagrams(settings.charts, files)
        return null
    }
    val stale = findOutdatedDiagrams(files)
    val unchecked = sentences.keys.filter { it !in result.rules && it != BrokenRule.DEADLOCK }
    return Problems(
        stale.map { formatRow(OUTDATED_CHART, "The chart differs from the model $name.", it) },
        result.broken.map {
            formatRow(
                BROKEN_RULE,
                "The model $name breaks the rule ${it.name}. See $reportFile.",
                model
            )
        },
        unchecked.map {
            formatRow(
                SENTENCE_FOR_UNCHECKED_RULE,
                "A view of the model $name has a sentence for the rule $it, which this configuration does not check.",
                config
            )
        }
    )
}

private fun drawnSource(
    file: Path,
    source: String
): String {
    val committed = if (file.isRegularFile()) file.readText() else ""
    return if (isSameChart(committed, source)) committed else arrangeArrows(source)
}

/** Returns the `java` command of the running JVM, which also runs TLC. */
fun javaCommand(): String =
    ProcessHandle
        .current()
        .info()
        .command()
        .orElse("java")

/**
 * Returns the path of tla2tools.jar from the environment variable `TLA2TOOLS`, from the mise install of the version of
 * `http:tla2tools` that the nearest mise.toml pins, or from `mise where http:tla2tools`. The second way works without
 * mise on the `PATH`, as in a build that an IDE starts.
 */
fun tla2tools(): Path = tla2tools(System.getenv(), Path.of("").toAbsolutePath())

internal fun tla2tools(
    environment: Map<String, String>,
    directory: Path,
    mise: String = "mise"
): Path =
    environment["TLA2TOOLS"]?.let { Path.of(it) }
        ?: installedTla2tools(environment, directory)
        ?: miseWhereTla2tools(mise)

internal fun miseWhereTla2tools(mise: String = "mise"): Path {
    val help = "Run `mise install` in the repository, or set TLA2TOOLS to the path of tla2tools.jar."
    val command = ProcessBuilder(mise, "where", "http:tla2tools").redirectError(ProcessBuilder.Redirect.INHERIT)
    val failure = "Cannot run mise to find tla2tools.jar."
    val process = runCatching { command.start() }.getOrElse { error("$failure $help ($it)") }
    val directory =
        process.inputStream
            .bufferedReader()
            .readLines()
            .lastOrNull { it.isNotBlank() }
            ?.trim()
    check(process.waitFor() == 0) { "Cannot find tla2tools.jar. $help" }
    return Path.of(checkNotNull(directory) { "mise printed no directory for tla2tools.jar. $help" }, "tla2tools.jar")
}

private val MISE_FILES = listOf("mise.toml", ".mise.toml")

private val TLA2TOOLS_PIN = Regex("""^\s*["']http:tla2tools["']\s*=\s*(?:\{.*?\bversion\s*=\s*)?["']([^"']+)["']""")

private fun installedTla2tools(
    environment: Map<String, String>,
    directory: Path
): Path? {
    val version =
        generateSequence(directory) { it.parent }
            .flatMap { dir -> MISE_FILES.asSequence().map { dir.resolve(it) } }
            .filter { it.isRegularFile() }
            .firstNotNullOfOrNull { file -> file.readLines().firstNotNullOfOrNull { TLA2TOOLS_PIN.find(it) } }
            ?.groupValues
            ?.get(1) ?: return null
    return miseDataDirectories(environment)
        .map { it.resolve("installs/http-tla2tools/$version/tla2tools.jar") }
        .firstOrNull { it.isRegularFile() }
}

// External: https://mise.jdx.dev/directories.html The mise data directory, which holds the installed tools.
private fun miseDataDirectories(environment: Map<String, String>): List<Path> {
    val home = environment["HOME"] ?: System.getProperty("user.home")
    return listOfNotNull(
        environment["MISE_DATA_DIR"]?.let { Path.of(it) },
        environment["XDG_DATA_HOME"]?.let { Path.of(it, "mise") },
        environment["LOCALAPPDATA"]?.let { Path.of(it, "mise") },
        Path.of(home, ".local", "share", "mise")
    )
}
