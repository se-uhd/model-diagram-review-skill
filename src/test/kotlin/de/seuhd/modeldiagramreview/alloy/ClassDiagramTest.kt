package de.seuhd.modeldiagramreview.alloy

import de.seuhd.modeldiagramreview.UsageException
import de.seuhd.modeldiagramreview.exitCode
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
import kotlin.io.path.readText
import kotlin.io.path.writeText

class ClassDiagramTest {
    private val model =
        """
        abstract sig Text {}
        one sig ShortText extends Text {}
        abstract sig Kind {}
        one sig RED, GREEN extends Kind {}
        sig Owner { name: one Text, nickname: lone Text, kind: one Kind }
        sig Thing { owner: one Owner, friend: lone Thing }
        """.trimIndent()

    private fun lines(text: String) = toClassDiagram("Toy", text).lines()

    @Test
    fun `toClassDiagram writes a class with an attribute for each field of a value sig`() {
        assertThat(lines(model)).containsSubsequence("class Owner {", "  name : Text", "  nickname : Text [0..1]")
    }

    @Test
    fun `toClassDiagram writes an enum with a constant for each one sig of an abstract sig`() {
        assertThat(lines(model)).containsSubsequence("enum Kind {", "  RED", "  GREEN", "}")
    }

    @Test
    fun `the source end of an arrow has the number of objects that the facts let refer to one object`() {
        val oneThingPerOwner = "$model\nfact OneThingPerOwner { all o: Owner | one owner.o }"

        assertThat(lines(model)).contains("Thing \"*\" --> \"1\" Owner : owner")
        assertThat(lines(oneThingPerOwner)).contains("Thing \"1\" --> \"1\" Owner : owner")
    }

    @Test
    fun `the legend shows whether each assertion holds`() {
        val check = "\nassert NoSelfFriend { no t: Thing | t.friend = t }\ncheck NoSelfFriend"
        val fact = "\nfact NoSelf { no t: Thing | t.friend = t }"

        assertThat(lines(model + check)).contains("| NoSelfFriend | assert | breaks |")
        assertThat(
            lines(model + fact + check)
        ).contains("| NoSelf | fact | assumed |", "| NoSelfFriend | assert | holds |")
    }

    @Test
    fun `an abstract sig without one sigs is an abstract class, and a sig that extends a class points to it`() {
        val accounts = "$model\nabstract sig Account { holder: one Owner }\nsig Student, Staff extends Account {}"

        assertThat(lines(accounts)).contains(
            "abstract class Account {",
            "Account <|-- Student",
            "Account <|-- Staff",
            "Account \"*\" --> \"1\" Owner : holder"
        )
    }

    @Test
    fun `a field may have the name of a variable of the runs that derive the multiplicities`() {
        val names =
            "sig Person { t: one Card, s1: lone Card }\nsig Card {}\nfact { all c: Card | one p: Person | p.t = c }"

        assertThat(lines(names)).contains("Person \"1\" --> \"1\" Card : t", "Person \"*\" --> \"0..1\" Card : s1")
    }

    @Test
    fun `with the model name in the caption, the title is the start of the header comment`() {
        val source = toClassDiagram("Toy", "/* The toy model of things (draft). More text. */\n$model")

        assertThat(source.lines()).contains("title Toy model of things")
        assertThat(source.lines().single { it.startsWith("caption ") }).contains("Toy.als", "(default scope)")
    }

    @Test
    fun `the runs take the default scope of Alloy, so a class that needs 4 objects has no instance`() {
        assertThat(lines("$model\nfact { #Thing = 3 }")).contains("class Thing {")
        assertThatThrownBy { lines("$model\nfact { #Thing = 4 }") }.hasMessageContaining("Thing")
    }

    @Test
    fun `the title takes the start of the first block comment, and the caption names the file of the model`() {
        val source = toClassDiagram("Toy", "/* The toy model of things. */\n$model")

        assertThat(source.lines()).contains("title Toy model of things")
        assertThat(source.lines().single { it.startsWith("caption ") }).contains("Toy.als", "(default scope)")
    }

    @Test
    fun `without a header comment, the title names the classes of the model`() {
        assertThat(lines(model)).contains("title Classes of Toy")
    }

    @Test
    fun `a sig that the options do not name as a value sig becomes a class`() {
        val withInstant = "$model\nsig Instant {}\nsig Event { at: one Instant }"
        val textOnly = toClassDiagram("Toy", withInstant, ClassDiagramOptions(valueSigs = setOf("Text"))).lines()

        assertThat(lines(withInstant)).contains("  at : Instant").doesNotContain("class Instant {")
        assertThat(textOnly).contains("class Instant {", "Event \"*\" --> \"1\" Instant : at")
    }

    @Test
    fun `write-class-diagrams writes the source and the SVG of each model, which check-class-diagrams finds current`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText(model)
        val diagrams = dir.resolve("diagrams")

        val written = runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams"))

        assertThat(written).isEmpty()
        assertThat(diagrams.resolve("Toy.puml").readText()).contains("class Owner {")
        assertThat(diagrams.resolve("Toy.svg").readText()).startsWith("<svg")
        assertThat(runClassDiagramCommand(arrayOf("check-class-diagrams", "$models", "$diagrams"))).isEmpty()
    }

    @Test
    fun `check-class-diagrams names the task that writes a diagram that differs from its model`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText(model)
        val diagrams = dir.resolve("diagrams")
        runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams"))
        models.resolve("Toy.als").writeText("$model\nsig Extra {}")

        val stale =
            runClassDiagramCommand(
                arrayOf("check-class-diagrams", "$models", "$diagrams", "--write-task=:doc:diagrams")
            )

        assertThat(placesAndKinds(stale)).containsExactly(
            "${diagrams.resolve("Toy.puml")}" to "outdated-class-diagram",
            "${diagrams.resolve("Toy.svg")}" to "outdated-class-diagram",
            null to "advice"
        )
        assertThat(stale.last()).contains(":doc:diagrams")
    }

    @Test
    fun `check-class-diagrams names the command of the option write-command, and without an option no build tool`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText(model)
        val diagrams = dir.resolve("diagrams")
        runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams"))
        models.resolve("Toy.als").writeText("$model\nsig Extra {}")

        val command =
            runClassDiagramCommand(
                arrayOf("check-class-diagrams", "$models", "$diagrams", "--write-command=mvn -q exec:java@diagrams")
            )
        val plain = runClassDiagramCommand(arrayOf("check-class-diagrams", "$models", "$diagrams"))

        assertThat(placesAndKinds(command).map { it.second }).containsExactly(OUTDATED, OUTDATED, "advice")
        assertThat(placesAndKinds(plain).map { it.second }).containsExactly(OUTDATED, OUTDATED, "advice")
        assertThat(command.last()).contains("`mvn -q exec:java@diagrams`")
        assertThat(plain.last()).contains("write-class-diagrams").doesNotContain("gradle", ":models:")
    }

    @Test
    fun `fails for a class without an instance, as a field of the built-in String gives, and writes no diagram`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Library.als").writeText(
            "sig Book { isbn: one String, title: one String }\nsig Loan { book: one Book }\n"
        )
        val diagrams = dir.resolve("diagrams")

        val written = runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams"))

        val library = "${models.resolve("Library.als")}"
        assertThat(placesAndKinds(written)).containsExactly(
            library to "class-sig-without-instance",
            library to "class-sig-without-instance",
            null to "advice"
        )
        assertThat(written[0]).contains("Book")
        assertThat(written.last()).contains("String", "Text")
        assertThat(diagrams.resolve("Library.puml")).doesNotExist()
        assertThatThrownBy { toClassDiagram("Library", models.resolve("Library.als").readText()) }
            .hasMessageContaining("Book")
    }

    @Test
    fun `check-class-diagrams fails for each assertion with a counterexample, and the write command only marks it`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        val check = "\nassert NoSelfFriend { no t: Thing | t.friend = t }\ncheck NoSelfFriend"
        models.resolve("Toy.als").writeText(model + check)
        val diagrams = dir.resolve("diagrams")

        val written = runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams"))
        val problems = runClassDiagramCommand(arrayOf("check-class-diagrams", "$models", "$diagrams"))

        assertThat(written).isEmpty()
        assertThat(diagrams.resolve("Toy.puml").readText()).contains("| NoSelfFriend | assert | breaks |")
        assertThat(placesAndKinds(problems))
            .containsExactly("${models.resolve("Toy.als")}" to "counterexample", null to "advice")
        assertThat(problems[0]).contains("NoSelfFriend")
    }

    @Test
    fun `check-class-diagrams reports each diagram whose model is gone`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText(model)
        val diagrams = dir.resolve("diagrams")
        runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams"))
        diagrams.resolve("Toy.puml").copyTo(diagrams.resolve("Old.puml"))
        diagrams.resolve("Toy.svg").copyTo(diagrams.resolve("Old.svg"))

        val problems = runClassDiagramCommand(arrayOf("check-class-diagrams", "$models", "$diagrams"))

        assertThat(placesAndKinds(problems)).containsExactly(
            "${diagrams.resolve("Old.puml")}" to "class-diagram-without-model",
            "${diagrams.resolve("Old.svg")}" to "class-diagram-without-model",
            null to "advice"
        )
    }

    @Test
    fun `check-class-diagrams reads the value sigs from its options`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText("$model\nsig Instant {}\nsig Event { at: one Instant }")
        val diagrams = dir.resolve("diagrams")
        val options = arrayOf("--value-sigs=Text")

        runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams", *options))

        assertThat(diagrams.resolve("Toy.puml").readText()).contains("class Instant {")
        assertThat(runClassDiagramCommand(arrayOf("check-class-diagrams", "$models", "$diagrams", *options))).isEmpty()
        val withoutOptions = runClassDiagramCommand(arrayOf("check-class-diagrams", "$models", "$diagrams"))
        assertThat(placesAndKinds(withoutOptions).map { it.second }).containsExactly(OUTDATED, OUTDATED, "advice")
    }

    @Test
    fun `runClassDiagramCommand refuses an option of an earlier release, such as --model-name-in, as unknown`() {
        val args = arrayOf("check-class-diagrams", "models", "diagrams", "--model-name-in=title")

        assertThatThrownBy { runClassDiagramCommand(args) }
            .isInstanceOfSatisfying(UsageException::class.java) { assertThat(it.kind).isEqualTo("unknown-option") }
            .hasMessageContainingAll("--model-name-in=title", "check-class-diagrams <model directory>")
    }

    @Test
    fun `the class diagram commands end with exit code 2 for a mode of an earlier release and a check option on write`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText(model)
        val diagrams = dir.resolve("diagrams")
        val err = ByteArrayOutputStream()
        val print = PrintStream(err, true)

        val codes =
            listOf(
                arrayOf("check", "$models", "$diagrams"),
                arrayOf("class-diagram", "check", "$models", "$diagrams"),
                arrayOf("write-class-diagrams", "$models", "$diagrams", "--write-task=:doc:diagrams")
            ).map { args -> exitCode(print) { runClassDiagramCommand(args) } }

        assertThat(codes).containsExactly(2, 2, 2)
        assertThat(placesAndKinds(err.toString().lines().filter { it.isNotEmpty() }))
            .containsExactly(null to "usage-error", null to "usage-error", null to "unknown-option")
        assertThat(diagrams).doesNotExist()
    }

    @Test
    fun `check-class-diagrams ends with exit code 2 for an option of an earlier release`() {
        val err = ByteArrayOutputStream()
        val args = arrayOf("check-class-diagrams", "models", "diagrams", "--model-name-in=caption")

        val code = exitCode(PrintStream(err, true)) { runClassDiagramCommand(args) }

        assertThat(code).isEqualTo(2)
        assertThat(placesAndKinds(err.toString().lines().filter { it.isNotEmpty() }))
            .containsExactly(null to "unknown-option")
        assertThat(err.toString()).contains("--model-name-in=caption", "check-class-diagrams <model directory>")
    }

    @Test
    fun `an attribute shows the multiplicity of its field, and a sequence is ordered`() {
        val owner = "$model\nsig Holder { tags: set Text, names: some Text, history: seq Text }"

        assertThat(lines(owner)).containsSubsequence(
            "class Holder {",
            "  tags : Text [*]",
            "  names : Text [1..*]",
            "  history : Text [*] {seq}",
            "}"
        )
    }

    @Test
    fun `the facts decide whether an object has no, one, or several referrers at the source end of an arrow`() {
        val boxes = "sig Box { owners: set Owner, parts: some Part }\nsig Part {}"
        val everyOwner = "fact EveryOwnerHasABox { all o: Owner | some owners.o }"
        val unshared = "fact PartsAreNotShared { all p: Part | lone parts.p }"
        val parts = "$model\n$boxes\n$everyOwner\n$unshared"

        assertThat(lines(parts)).contains(
            "Box \"1..*\" --> \"*\" Owner : owners",
            "Box \"0..1\" --> \"1..*\" Part : parts"
        )
    }

    @Test
    fun `the legend lists the facts of a model without assertions, and a model without both has no legend`() {
        val fact = "$model\nfact NoSelf { no t: Thing | t.friend = t }"

        assertThat(lines(fact)).containsSubsequence("legend right", "| NoSelf | fact | assumed |", "endlegend")
        assertThat(lines(model)).doesNotContain("legend right", "endlegend")
    }

    @Test
    fun `the title starts with a capital letter, and an empty header comment gives the default title`() {
        assertThat(lines("/* toy model. */\n$model")).contains("title Toy model")
        assertThat(lines("/* */\n$model")).contains("title Classes of Toy")
    }

    @Test
    fun `the option value-sigs ignores empty entries`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Bank.als").writeText("sig Money {}\nsig Account { balance: one Money }")
        val diagrams = dir.resolve("diagrams")

        runClassDiagramCommand(arrayOf("write-class-diagrams", "$models", "$diagrams", "--value-sigs=Money,,"))

        val diagram = diagrams.resolve("Bank.puml").readText().lines()
        assertThat(diagram).contains("  balance : Money").doesNotContain("class Money {")
    }

    @Test
    fun `main writes the diagrams and returns when each is current`(
        @TempDir dir: Path
    ) {
        val models = dir.resolve("alloy").createDirectories()
        models.resolve("Toy.als").writeText(model)
        val diagrams = dir.resolve("diagrams")

        main(arrayOf("write-class-diagrams", "$models", "$diagrams"))
        main(arrayOf("check-class-diagrams", "$models", "$diagrams"))

        assertThat(diagrams.resolve("Toy.puml").readText()).contains("class Owner {")
    }

    private companion object {
        private const val OUTDATED = "outdated-class-diagram"
    }
}
