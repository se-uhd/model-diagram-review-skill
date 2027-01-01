# Changelog

Notable changes to model-diagram-review. The project uses CalVer (`YYYY-0M`, then `YYYY-0M_revN` within a month), as
described in the README. Every release is also a Git tag.

## [Unreleased]

### Changed

- The jar is compiled with Kotlin 2.5.0. A repository with a Kotlin build needs Kotlin 2.4 or later to compile against
  it.

## [2026-12_rev1] - 2027-01-01

### Changed

- A statechart uses the notation of UML (ADR 002). Its transitions have a trigger and a guard, a choice splits a trigger
  that leads to several states, and a step that stays in one state is a transition to itself.
- `ChartView.step` returns a `TransitionLabel` in place of a sentence. It has a trigger, a guard that UML tests before
  the transition, and a branch that UML tests after the trigger.
- The library arranges a statechart. It draws a guard below the trigger, breaks long labels into two lines, and keeps
  the easiest drawing to read of 500 orders of the arrows. A committed chart keeps its order until its model changes.
- A view must give the steps of one trigger that lead to several states different guards or branches, or the command
  fails.
- The property `model` of `ChartView` lets a model have several charts, such as one for each actor. It replaces
  `panels`, which drew each state once for each panel.
- PlantUML lays out a statechart with ELK. A repository must add `org.eclipse.elk.alg.layered` and
  `org.eclipse.xtext.xbase.lib` to the classpath of its models.
- A class diagram shows an enumeration with its keyword and without a letter in a circle. The name of a field stands
  with its multiplicity at the target end of the association.
- The report of a model lists each of its charts with the steps that the view hides, and the caption of a chart says
  when it does not show every transition.
- A model with several initial states starts with one choice, because UML allows one transition from the start.

### Fixed

- `renderSvg` fails when PlantUML cannot draw a diagram. Before, it returned an SVG with the error text of PlantUML,
  which the write commands then saved as the diagram.
- Claude Code can add the plugin, and pi can update it, where mise provides Git. Before, each Git call in the clone
  failed because of the pin of TLC in the `mise.toml`. The pin is now in `.config/model-diagram-review/mise.toml`.
- A build from a fresh clone can install TLC again. The TLA+ project replaced the jar of its release v1.8.0, so its
  checksum no longer matched the pin. The pin now names the copy of the jar in a release of code-slop-skill.

## [2026-12] - 2026-12-22

The first release of model-diagram-review holds the library, the two skills, and the catalog, which code-slop-skill
shipped until 2026-12_rev5.

### Added

- The library `model-diagram-review`, the skills `write-statecharts` and `write-domain-model`, the catalog `models.toml`
  with the rules `invariant`, `statechart`, and `model-based-testing`, and the guide `docs/jvm.md`.
- `gradle build` runs PIT over the library, also in CI and in the build of a release, and fails below a mutation score
  or a test strength of 90%.
- Dependabot proposes the new releases of the GitHub Actions and the Gradle dependencies once a week, each at least 7
  days after its publication.
- CI checks the workflows and the Dependabot configuration with actionlint, shellcheck, and zizmor before the build.
- Qodana runs the inspections of IntelliJ IDEA on each pull request and on `main`.
- `scripts/install-skills.sh <project root> <skills folder>...` installs both skills in a project without a plugin
  system, such as a course repository, with the catalog in `.model-diagram-review/rules/` and the path of the catalog
  in each copy rewritten. Before it writes a file, it refuses a symbolic link on the way to a skills folder or to the
  catalog, and a skills folder or catalog that is, lies in, or holds the plugin folder of the checkout.

### Changed

A repository that used the models of code-slop-skill 2026-12_rev5 has to make these changes:

- The jar is `de.seuhd.modeldiagramreview:model-diagram-review` from the releases of this repository instead of
  `de.seuhd.codeslop:code-slop-models`, and its packages start with `de.seuhd.modeldiagramreview` instead of
  `de.seuhd.codeslop.models`.
- The commands are `write-statecharts`, `check-statecharts`, `write-class-diagrams`, and `check-class-diagrams`, as the
  README lists them, and the option `--model-name-in` is gone.
- The skills `statechart` and `domain-model` are now `write-statecharts` and `write-domain-model`.
- The skills read the paths from plain keys at the top level of `model-diagram-review.toml` instead of the table
  `[models]` of `code-slop.toml`.
- The 12 rules of the catalog are now the variations of the rules `invariant`, `statechart`, and
  `model-based-testing`, so a table `[rules.<rule ID>]` names one of these rules and turns off all its variations.
