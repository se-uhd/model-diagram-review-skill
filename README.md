# model-diagram-review

Agent skills that support reviews by writing TLA+ and Alloy models from the code, testing the code against the models,
and generating statecharts and class diagrams from them. A JVM library runs TLC and the Alloy Analyzer and generates
the diagrams with PlantUML. The library and the skills come from
[code-slop-skill](https://github.com/se-uhd/code-slop-skill), which shipped them until 2026-12_rev5.

## Contents

- The catalog `plugins/model-diagram-review/rules/models.toml` with the rules `invariant`, `statechart`, and
  `model-based-testing`, in the catalog format of code-slop, and the sources of their rule IDs in `references.toml`.
- The skill `write-statecharts`, which models a flow in TLA+, checks its rules with TLC, and draws it as a statechart,
  and the skill `write-domain-model`, which models the stored classes in Alloy, checks the model against the code, and
  draws it as a class diagram.
- The library `model-diagram-review`, a jar that runs TLC and the Alloy Analyzer and draws statecharts and class
  diagrams with PlantUML, so that a JVM build follows the rules of the catalog (below).
- The [roadmap](docs/roadmap.md) with the diagrams that a later release adds.
- [docs/jvm.md](docs/jvm.md), which shows how the test of a JVM application finds the code for each part of a model.
- The script `scripts/install-skills.sh`, which installs the skills in a project without a plugin system (below).

## Install the plugin

Claude Code:

```text
/plugin marketplace add se-uhd/model-diagram-review-skill
/plugin install model-diagram-review
```

Codex accepts the same manifests:

```text
codex plugin marketplace add se-uhd/model-diagram-review-skill
codex plugin add model-diagram-review@model-diagram-review
```

The repository root is a pi package. Install it from a release tag, and invoke a skill with `/skill:write-statecharts`:

```text
pi install git:github.com/se-uhd/model-diagram-review-skill@<tag>
```

The skills read the paths of the models from `model-diagram-review.toml`, `.model-diagram-review.toml`, or
`config/model-diagram-review.toml`. The key of each path, such as `tla` or `statecharts`, is a plain key at the top
level of the file before any table, not a key of a table `[models]` as in `code-slop.toml` of code-slop-skill until
2026-12_rev5. Each skill lists its keys and their defaults. A table `[rules.<rule ID>]` with `enabled = false` and a
`reason` turns a rule of the catalog off with all its variations:

```toml
tla = "models/tla"
statecharts = "docs/statecharts"
alloy = "models/alloy"
class-diagrams = "docs/class-diagrams"

[rules.model-based-testing]
enabled = false
reason = "The project has no replay test or conformance test yet."
```

### Without a plugin system

A project without a plugin system, such as a course repository, gets the skills from the script
`scripts/install-skills.sh` of a checkout of this repository at a release tag:

```sh
scripts/install-skills.sh <project root> .claude/skills .agents/skills
```

Each skills folder is a path relative to the project root. Claude Code reads `.claude/skills/`, and Codex and pi read
`.agents/skills/`. A skills folder that is a symbolic link to another, such as `.agents/skills -> .claude/skills`,
makes the script end with exit code 2. Name only the real folder then: The clients that read the link see the same
copies, and the copies find the catalog through the link, because both folders lie at the same depth. The script
copies both skills into each skills folder and the catalog `models.toml` with `references.toml` into
`.model-diagram-review/rules/` of the project. In each copy, it rewrites the path of the catalog, so that the copy finds
the catalog of the project from its own folder and names it as such. A skill folder that is copied alone does not find
the catalog, because the skill reads it at `<skill-dir>/../../rules/models.toml` of the plugin. A second run replaces
the copies of the skills of the checkout and the catalog, so a run from the checkout of a newer release updates them. A
copy of a skill that a later release renames or removes stays in the skills folder until someone deletes it. The script
needs only a POSIX shell and awk.

Before it writes a file, the script ends with exit code 2 for a skills folder with `..` or an absolute path, for a
symbolic link on the way from the project root to a skills folder or to `.model-diagram-review/rules/`, and for a skills
folder or catalog folder that is, lies in, or holds the plugin folder of the checkout. A link on the way would let the
script delete and write files outside the project, and the path of the catalog in a copy would not resolve along the
real folders. A link at a copy itself is no problem, because the script replaces the link and leaves its target alone.

## Library

A Gradle build runs the commands of the library as tasks, and any other build runs them with `java -cp` (below). A
repository that uses the library keeps its models, the views of its charts, a `main` function that passes the views to
the library, and the tests that check the models against its code.
[ADR 001](docs/adr/001-library-from-a-release.md) records how a repository gets the library.

The build of a repository checks the rules as follows:

- `invariant`: `checkStatecharts` fails when an INVARIANT breaks or when a view has a sentence for a rule that the
  configuration does not check, and `checkClassDiagrams` fails when the Alloy Analyzer finds a counterexample to an
  assertion.
- `statechart`: `checkStatecharts` and `checkClassDiagrams` regenerate each diagram and fail when a committed one
  differs or has no model. Each command has its own directory of diagrams, and the view of a chart implements
  `ChartView`.
- `model-based-testing`: The replay test runs `Tlc.check` and replays each step of the `StateGraph`. `nextActions`,
  `functionNames`, and `annotatedActions` read both sides of the mapping. The conformance test reads the model with
  `AlloyModel` and compares its sigs, fields, and `bounds` with the code.

### Packages

- `de.seuhd.modeldiagramreview.statechart`:
  - `runStatecharts(args, views)` runs `write-statecharts` or `check-statecharts`, which check the model of each view
    with TLC and write its report, and then write or check the chart of the view;
  - `ChartView`, which holds the labels of a chart in the notation of UML, `TransitionLabel`, and `TlaValue` with `int`,
    `bool`, `string`, and `items`, which read the variables of a `ModelState`;
  - `Tlc`, `javaCommand()`, and `tla2tools()`, which run TLC in a separate JVM and return the state graph and the broken
    rules, and `nextActions`, `functionNames`, and `annotatedActions` for the mapping of a replay test.
- `de.seuhd.modeldiagramreview.alloy`:
  - `main` (`ClassDiagramKt`) runs `write-class-diagrams` or `check-class-diagrams`, which write or check the class
    diagram of each Alloy model in a directory;
  - `AlloyModel` reads a model with its class sigs, abstract class sigs, enum sigs, and `bounds`, and runs its commands.
- `de.seuhd.modeldiagramreview`: `renderSvg`, which fails when PlantUML cannot parse or draw a source, `isCurrent`,
  which compares a committed diagram by the source that its SVG embeds, and `unknownDiagrams`, which finds each diagram
  without a model.

A repository should pin TLC in its `mise.toml` with the `http:` backend and a checksum. `tla2tools()` takes the jar from
the environment variable `TLA2TOOLS`, from the directory where mise installed the version of `http:tla2tools` that the
nearest `mise.toml` pins, or from `mise where http:tla2tools`. The second way does not need mise on the `PATH`, so the
tasks also run in a build that IntelliJ starts.

### Commands and options

```text
write-statecharts <model directory> <chart directory> <work directory>
check-statecharts <model directory> <chart directory> <work directory> [--write-command=<command>]
write-class-diagrams <model directory> <diagram directory> [--value-sigs=<sig>,<sig>]
check-class-diagrams <model directory> <diagram directory> [--write-command=<command>] [--value-sigs=<sig>,<sig>]
```

- `--write-command` names the command that writes the diagrams, such as `mvn -q exec:java@diagrams`, which the advice
  after the diagrams that differ quotes. `--write-task=<task>` names a Gradle task instead, as in
  `--write-task=:models:writeStatecharts`. Without either option, the advice names the write command of the check,
  such as `write-statecharts` for `check-statecharts`. Only the check commands take the two options.
- `write-class-diagrams` and `check-class-diagrams` fail for a class sig without an instance in the scope of the
  derivation runs, and write no diagram, because the multiplicities at the source ends would be wrong. A field of the
  built-in sig `String` causes this, because the Alloy Analyzer has no string atom without a literal, so a text
  property must use a value sig.
- The title of a class diagram comes from the first block comment `/* ... */` of the model, and the caption names the
  file of the Alloy model.
- `--value-sigs` names the sigs that stand for values rather than classes. The default is `Text,Number,Bool,Instant`.
- Each command ends with exit code 1 when it reports a problem and 2 for arguments that it refuses, such as an unknown
  option or an unknown command. `--model-name-in` was removed, and a call that passes it fails with exit code 2 and
  names the option.
- Each command prints a row on stderr for each problem, `<path>: [<kind>] <message>`, and a row `[advice] <message>`
  after the rows of a kind that has advice. The statechart commands print the kinds `outdated-chart`, `broken-rule`
  at the `.tla` file, `sentence-for-unchecked-rule` at the `.cfg` file, and `chart-without-view`. The class diagram
  commands print `class-sig-without-instance` and `counterexample` at the `.als` file, `outdated-class-diagram`, and
  `class-diagram-without-model`. A refusal is a row without a path of the kind `usage-error`, `unknown-option`, or
  `missing-option-value`.

### Gradle

A repository declares the library with its version in its version catalog `gradle/libs.versions.toml`:

```toml
[versions]
model-diagram-review = "2026-12_rev1"

[libraries]
model-diagram-review = { module = "de.seuhd.modeldiagramreview:model-diagram-review", version.ref = "model-diagram-review" }
```

`settings.gradle.kts` declares the Ivy repository of the releases next to Maven Central. A repository with optional
models should declare it only when it includes the subproject, so that a build without the models resolves nothing
from the releases:

```kotlin
if (providers.gradleProperty("models").isPresent) {
    include("models")
    dependencyResolutionManagement {
        repositories {
            exclusiveContent {
                forRepository {
                    ivy {
                        name = "model-diagram-review releases"
                        url =
                            uri(
                                providers
                                    .gradleProperty("modelDiagramReviewReleases")
                                    .getOrElse("https://github.com/se-uhd/model-diagram-review-skill/releases/download")
                            )
                        patternLayout { artifact("[revision]/[artifact]-[revision](-[classifier]).[ext]") }
                        metadataSources { artifact() }
                    }
                }
                filter { includeGroup("de.seuhd.modeldiagramreview") }
            }
        }
    }
}
```

The pattern includes the classifier, so that a request of IntelliJ for the sources jar asks for
`model-diagram-review-<version>-sources.jar`, which the release does not have. Without the classifier, the request
would get the main jar under the name of the sources jar, which fails the dependency verification.

`gradle/verification-metadata.xml` must hold the SHA-256 checksum of the jar. A repository that verifies every
dependency adds a `component` for `de.seuhd.modeldiagramreview:model-diagram-review`. A repository that does not
verify its other dependencies may trust every other artifact and check only this one:

```xml
<configuration>
   <verify-metadata>false</verify-metadata>
   <verify-signatures>false</verify-signatures>
   <trusted-artifacts>
      <trust group="^(?!de[.]seuhd[.]modeldiagramreview$).*$" regex="true" reason="..."/>
   </trusted-artifacts>
</configuration>
```

The jar does not contain its dependencies, and the Ivy repository does not give Gradle a list of them (ADR 001). The
repository must therefore declare PlantUML, the Alloy Analyzer, and the Kotlin standard library itself. A Kotlin build
already has the standard library and needs Kotlin 2.4 or later. A Java build must declare
`org.jetbrains.kotlin:kotlin-stdlib` with at least the version of `kotlin` in `gradle/libs.versions.toml` of the
release. The jar runs on Java 25 or later.

PlantUML lays out a statechart with ELK, so a repository with statecharts also declares
`org.eclipse.elk:org.eclipse.elk.alg.layered` and `org.eclipse.xtext:org.eclipse.xtext.xbase.lib` with the versions of
the release (ADR 002). The second library is a dependency of ELK that its POM does not name.

In the build of the models, the statechart tasks `writeStatecharts` and `checkStatecharts` run the `main` function of
the repository, and the class diagram tasks `writeClassDiagrams` and `checkClassDiagrams` run the one of the library:

```kotlin
dependencies {
    implementation(libs.model.diagram.review)
    implementation(libs.plantuml.mit)
    implementation(libs.alloy)
    runtimeOnly(libs.elk.alg.layered)
    runtimeOnly(libs.xbase.lib)
    // in a Java build: implementation(libs.kotlin.stdlib)
}

fun JavaExec.runClassDiagramCommand(command: String) {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("de.seuhd.modeldiagramreview.alloy.ClassDiagramKt")
    jvmArgs("-Djava.awt.headless=true")
    args(command, alloyModels.asFile.path, classDiagramDir.asFile.path)
}

tasks.register<JavaExec>("writeClassDiagrams") { runClassDiagramCommand("write-class-diagrams") }
tasks.register<JavaExec>("checkClassDiagrams") {
    runClassDiagramCommand("check-class-diagrams")
    args("--write-task=:models:writeClassDiagrams")
}
```

The `main` function of the repository:

```kotlin
val VIEWS: Map<String, ChartView> = mapOf("Consumption" to ConsumptionView, "Correction" to CorrectionView)

fun main(args: Array<String>) {
    runStatecharts(args, VIEWS)
}
```

To test a build of the library before its release, run `gradle copyReleaseJars` in this repository and pass
`-PmodelDiagramReviewReleases=file:///<path>/model-diagram-review-skill/build/release` to the build of the repository.
Put the checksum of the local jar into `gradle/verification-metadata.xml` until the release, and then replace it with
the checksum of the release asset.

### Without Gradle

The classpath must hold the jars of the library, the Alloy Analyzer, PlantUML, and the Kotlin standard library, and for
a statechart also ELK with its dependencies and the view classes of the repository. `TLA2TOOLS` names the jar of TLC, so
the run does not need mise:

```sh
java -Djava.awt.headless=true -cp "$CLASSPATH" de.seuhd.modeldiagramreview.alloy.ClassDiagramKt \
    check-class-diagrams src/main/alloy docs/class-diagrams --write-command="<the command with write-class-diagrams>"
TLA2TOOLS=/path/to/tla2tools.jar java -cp "$CLASSPATH:target/classes" <the main class of the views> \
    check-statecharts src/main/tla docs/statecharts target/statecharts \
    --write-command="<the command with write-statecharts>"
```

## Build

The build needs only [mise](https://mise.jdx.dev):

```sh
mise -C .config/model-diagram-review install
gradle build
```

`gradle build` compiles with warnings as errors and runs ktlint, detekt, the tests with the TLC of
`.config/model-diagram-review/mise.toml`, the coverage check, and PIT, which fails below a mutation score or a test
strength of 90%. Before the build, CI checks the workflows and the Dependabot configuration with actionlint, shellcheck,
and zizmor, in the versions that `mise.toml` pins. The conventions are in [AGENTS.md](AGENTS.md).

The workflow `.github/workflows/run-qodana.yml` runs the inspections of IntelliJ IDEA with Qodana and the settings of
`qodana.yaml` on each pull request and on `main`, and it fails at the first problem. The scan needs no token. Qodana
reads the Gradle version from `gradle/wrapper/gradle-wrapper.properties`, which names the version of `mise.toml`.

## Versioning

The project uses CalVer: `YYYY-0M` for the first release of a month, then `YYYY-0M_rev1`, `YYYY-0M_rev2`, and so on.
Each release is a Git tag, and its asset is the jar `model-diagram-review` with its SHA-256 checksum.
[AGENTS.md](AGENTS.md#releases) lists the steps of a release.

## License

MIT, see [LICENSE](LICENSE).
