package de.seuhd.modeldiagramreview.alloy

import de.seuhd.modeldiagramreview.Arguments
import de.seuhd.modeldiagramreview.appendAdvice
import de.seuhd.modeldiagramreview.exitCode
import de.seuhd.modeldiagramreview.findOutdatedDiagrams
import de.seuhd.modeldiagramreview.formatRow
import de.seuhd.modeldiagramreview.renderSvg
import de.seuhd.modeldiagramreview.unknownDiagrams
import de.seuhd.modeldiagramreview.writeDiagrams
import edu.mit.csail.sdg.ast.Command
import edu.mit.csail.sdg.ast.Sig
import java.nio.file.Path
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readText
import kotlin.system.exitProcess

private const val POSITIONAL = 2

private const val VALUE_SIGS = "value-sigs"

private const val WRITE = "write-class-diagrams"

private const val CHECK = "check-class-diagrams"

private const val USAGE =
    "$WRITE <model directory> <diagram directory> [--$VALUE_SIGS=<sig>,<sig>] | " +
        "$CHECK <model directory> <diagram directory> " +
        "[--${Arguments.WRITE_COMMAND}=<command> | --${Arguments.WRITE_TASK}=<task>] [--$VALUE_SIGS=<sig>,<sig>]"

private val COMMANDS =
    mapOf(WRITE to setOf(VALUE_SIGS), CHECK to setOf(Arguments.WRITE_COMMAND, Arguments.WRITE_TASK, VALUE_SIGS))

private const val CLASS_SIG_WITHOUT_INSTANCE = "class-sig-without-instance"

private const val COUNTEREXAMPLE = "counterexample"

private const val OUTDATED_CLASS_DIAGRAM = "outdated-class-diagram"

private const val CLASS_DIAGRAM_WITHOUT_MODEL = "class-diagram-without-model"

private const val NO_INSTANCE =
    "has no instance in the default scope of Alloy, so the command writes no diagram: The Alloy Analyzer cannot " +
        "derive the multiplicities of the arrows of the class."

private const val NO_INSTANCE_ADVICE =
    "A field of the built-in sig String gets a value only when the model contains a string literal. Give a text " +
        "property a value sig such as Text, or relax the fact that rules out every instance."

/**
 * The options of a class diagram.
 *
 * @property valueSigs the sigs that stand for values rather than classes
 */
data class ClassDiagramOptions(
    val valueSigs: Set<String> = AlloyModel.VALUE_SIGS
)

/**
 * Runs [runClassDiagramCommand] and ends the JVM with exit code 1 when it reports a problem and 2 for arguments that
 * it refuses. Both commands take `--value-sigs=<sig>,<sig>`, and `check-class-diagrams` also takes
 * `--write-command=<command>` or `--write-task=<task>`.
 *
 * @param args the arguments of [runClassDiagramCommand]
 */
fun main(args: Array<String>) {
    val code = exitCode(System.err) { runClassDiagramCommand(args) }
    if (code != 0) exitProcess(code)
}

/**
 * Writes or checks the class diagram of each Alloy model in a directory as PlantUML source and SVG. A class sig without
 * an instance fails both commands. `check-class-diagrams` returns a row of each assert with a counterexample, each
 * diagram that differs from its model, and each diagram without a model. [main] describes the options.
 *
 * @param args the command (`write-class-diagrams` or `check-class-diagrams`), the two directories, and the options
 * @return the rows of the problems and their advice, only for class sigs without an instance in `write-class-diagrams`
 */
fun runClassDiagramCommand(args: Array<String>): List<String> {
    val arguments = Arguments.parse(args, POSITIONAL, COMMANDS, USAGE)
    val [models, diagrams] = arguments.positional.map { Path.of(it) }
    val valueSigs = arguments.option(VALUE_SIGS, AlloyModel.VALUE_SIGS.joinToString(","))
    val options =
        ClassDiagramOptions(
            valueSigs
                .split(",")
                .map { it.trim() }
                .toSet()
        )
    val files = models.listDirectoryEntries("*.als").sorted()
    val results =
        files.associate { model ->
            model.nameWithoutExtension to classDiagram(model.nameWithoutExtension, model.readText(), options)
        }
    val uninstantiated =
        files.flatMap { model ->
            results.getValue(model.nameWithoutExtension).uninstantiated.map {
                formatRow(CLASS_SIG_WITHOUT_INSTANCE, "The class $it $NO_INSTANCE", model)
            }
        }
    return appendAdvice(
        uninstantiated,
        NO_INSTANCE_ADVICE
    ).ifEmpty { writeOrCheck(arguments, models, diagrams, results) }
}

private fun writeOrCheck(
    arguments: Arguments,
    models: Path,
    diagrams: Path,
    results: Map<String, ClassDiagram>
): List<String> {
    val files =
        results
            .flatMap { [name, result] ->
                listOf(
                    diagrams.resolve("$name.puml") to result.source,
                    diagrams.resolve("$name.svg") to EndLabelPlacement.place(renderSvg(result.source))
                )
            }.toMap()
    if (arguments.command == WRITE) {
        writeDiagrams(diagrams, files)
        return emptyList()
    }
    val stale =
        findOutdatedDiagrams(
            files
        ).map { formatRow(OUTDATED_CLASS_DIAGRAM, "The class diagram differs from its model.", it) }
    val broken =
        results.flatMap { [name, result] ->
            result.brokenAsserts.map {
                formatRow(
                    COUNTEREXAMPLE,
                    "The Alloy Analyzer found a counterexample to the assert $it.",
                    models.resolve("$name.als")
                )
            }
        }
    val unknown =
        unknownDiagrams(diagrams, files.keys).map {
            formatRow(CLASS_DIAGRAM_WITHOUT_MODEL, "The class diagram belongs to no Alloy model in $models.", it)
        }
    return buildList {
        addAll(
            appendAdvice(
                broken,
                "Run the `check` command of each assert in the Alloy Analyzer to see its counterexample."
            )
        )
        addAll(appendAdvice(stale, arguments.writeInstruction(WRITE)))
        addAll(appendAdvice(unknown, "Delete the class diagram, or restore its model."))
    }
}

private class ClassDiagram(
    val source: String,
    val brokenAsserts: List<String>,
    val uninstantiated: List<String>
)

/**
 * Returns the PlantUML class diagram of the Alloy model [name] with its facts and asserts. A class sig becomes a class,
 * an abstract sig with one sigs an enum, and another abstract sig an abstract class with an arrow from each sig that
 * extends it. A field to a value sig or an enum becomes an attribute, and one to a class sig an arrow.
 *
 * @param name the name of the model, such as `DomainModel`
 * @param text the source of the model
 * @param options where the diagram names the model file, and the value sigs
 * @throws IllegalStateException if a class sig has no instance, because the multiplicities then stay unknown
 */
fun toClassDiagram(
    name: String,
    text: String,
    options: ClassDiagramOptions = ClassDiagramOptions()
): String {
    val diagram = classDiagram(name, text, options)
    check(diagram.uninstantiated.isEmpty()) {
        diagram.uninstantiated.joinToString(" ") { "The class $it of the Alloy model $name.als $NO_INSTANCE" } +
            " $NO_INSTANCE_ADVICE"
    }
    return diagram.source
}

private fun classDiagram(
    name: String,
    text: String,
    options: ClassDiagramOptions
): ClassDiagram {
    val parsed = AlloyModel.parse(text, options.valueSigs)
    val classes = parsed.drawnClasses()
    val classNames = classes.map { it.name }.toSet()
    val variables = Variables(parsed)
    val references =
        classes.flatMap { sig ->
            sig.fields.filter { it.target in classNames }.map { Reference(sig.name, it.label, it.target, variables) }
        }
    val instances =
        classes.joinToString(
            ""
        ) { "\nrun ${INSTANCES}_${it.name} { some ${it.name} }\n" }
    val model = AlloyModel.parse(text + references.joinToString("") { it.commands() } + instances, options.valueSigs)
    val empty = classes.filterNot { model.execute("${INSTANCES}_${it.name}").satisfiable() }
    val uninstantiated = empty.map { it.name }
    val arrows = references.map { it.arrow(model) }
    val checks =
        model.world.allCommands
            .filter { it.check }
            .associateWith { model.execute(it).satisfiable() }
    val source =
        buildString {
            appendLine("@startuml")
            appendLine("!pragma layout smetana")
            appendLine("hide circle")
            appendLine("hide methods")
            appendLine("skinparam classAttributeIconSize 0")
            appendLine("title ${title(name, text)}")
            model.drawnClasses().forEach { appendClass(it, classNames) }
            model.enumSigs.forEach { sig ->
                appendLine("enum ${sig.name} <<enumeration>> {")
                model.children(sig.name).forEach { appendLine("  $it") }
                appendLine("}")
            }
            model.drawnClasses().forEach { sig ->
                val parent = (sig as? Sig.PrimSig)?.parent?.name
                if (parent in classNames) appendLine("$parent <|-- ${sig.name}")
            }
            arrows.forEach { appendLine(it) }
            appendRules(model, checks)
            appendLine("caption ${caption(name)}")
            appendLine("@enduml")
        }
    return ClassDiagram(source, checks.filterValues { it }.keys.map { it.label }, uninstantiated)
}

private const val INSTANCES = "Instances"

private fun AlloyModel.drawnClasses(): List<Sig> {
    val drawn = (classSigs + abstractClassSigs).toSet()
    return world.allReachableUserDefinedSigs.filter { it in drawn }
}

private fun caption(name: String): String =
    "The classes come from the Alloy model $name.als, and the Alloy Analyzer derived the " +
        "multiplicities\\nat the source ends of the arrows (default scope)."

private fun title(
    name: String,
    text: String
): String {
    val comment = Regex("""/\*(.*?)\*/""", RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)
    val subject =
        comment
            ?.lines()
            ?.joinToString(" ") { it.trim().removePrefix("*").trim() }
            ?.trim()
            ?.substringBefore(" (")
            ?.substringBefore(".")
            ?.removePrefix("The ")
            ?.replaceFirstChar { it.uppercase() }
    return if (subject.isNullOrBlank()) "Classes of $name" else subject
}

private fun StringBuilder.appendClass(
    sig: Sig,
    classNames: Set<String>
) {
    appendLine("${if (sig.isAbstract != null) "abstract class" else "class"} ${sig.name} {")
    sig.fields.filter { it.target !in classNames }.forEach { field ->
        val suffix =
            when (field.multiplicity) {
                "one" -> ""
                "seq" -> " [*] {seq}"
                else -> " [${uml(field.multiplicity)}]"
            }
        appendLine("  ${field.label} : ${field.target}$suffix")
    }
    appendLine("}")
}

private fun StringBuilder.appendRules(
    model: AlloyModel,
    checks: Map<Command, Boolean>
) {
    val facts = model.world.allFacts.map { it.a.removePrefix("this/") }
    if (facts.isEmpty() && checks.isEmpty()) return
    appendLine("legend right")
    appendLine("|= Rule |= Kind |= Result |")
    facts.forEach { appendLine("| $it | fact | assumed |") }
    checks.forEach { [check, counterexample] ->
        appendLine("| ${check.label} | assert | ${if (counterexample) "breaks" else "holds"} |")
    }
    appendLine("endlegend")
}

private fun uml(keyword: String): String =
    when (keyword) {
        "one" -> "1"
        "lone" -> "0..1"
        "some" -> "1..*"
        else -> "*"
    }

private class Variables(
    model: AlloyModel
) {
    private val taken =
        model.world.allReachableUserDefinedSigs
            .flatMap { sig -> listOf(sig.name) + sig.fields.map { it.label } }
            .toSet()
    private val suffix: String =
        generateSequence("") { "${it}_" }.first { candidate -> NAMES.none { "$it$candidate" in taken } }
    val target = "t$suffix"
    val source = "s$suffix"
    val first = "s1$suffix"
    val second = "s2$suffix"

    private companion object {
        private val NAMES = listOf("t", "s", "s1", "s2")
    }
}

private class Reference(
    private val source: String,
    private val field: String,
    private val target: String,
    private val variables: Variables
) {
    private val label = "Referrers_${source}_$field"

    fun commands(): String {
        val t = variables.target
        val [s, s1, s2] = listOf(variables.source, variables.first, variables.second)
        val none = "some $t: $target | no $s: $source | $t in $s.$field"
        val several = "some $t: $target | some disj $s1, $s2: $source | $t in $s1.$field and $t in $s2.$field"
        return "\nrun ${label}_none { $none }\n" +
            "run ${label}_several { $several }\n"
    }

    fun arrow(model: AlloyModel): String {
        val field =
            model
                .drawnClasses()
                .single { it.name == source }
                .fields
                .single { it.label == this.field }
        val none = model.execute("${label}_none").satisfiable()
        val several = model.execute("${label}_several").satisfiable()
        val referrers =
            when {
                none && several -> "*"
                none -> "0..1"
                several -> "1..*"
                else -> "1"
            }
        return "$source \"$referrers\" --> \"${this.field} ${uml(field.multiplicity)}\" $target"
    }
}
