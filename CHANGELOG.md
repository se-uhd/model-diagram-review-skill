# Changelog

Notable changes to model-diagram-review. The project uses CalVer (`YYYY-0M`, then `YYYY-0M_revN` within a month), as
described in the README. Every release is also a Git tag.

## [Unreleased]

### Fixed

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
