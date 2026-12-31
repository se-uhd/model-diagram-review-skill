# AGENTS.md

Maintainer guidance for model-diagram-review. The repository holds the plugin `plugins/model-diagram-review/` with the
skills `write-statecharts` and `write-domain-model` and the catalog `rules/models.toml`, the JVM library
`model-diagram-review` in `src/`, and the script `scripts/install-skills.sh`, which installs the skills in a project
without a plugin system. The README describes them, `docs/jvm.md` shows how an application connects its code to
its models, and `docs/adr/` holds the decisions.

## Build

- `mise -C .config/model-diagram-review install` installs the exact versions of Java and Gradle that `mise.toml` pins,
  and TLC, which `.config/model-diagram-review/mise.toml` pins. A version must never be a prefix such as `9.9`.
- The `mise.toml` at the root must hold only tools with a plain version. With a URL, a hook, or a variable in it, mise
  refuses the file until someone trusts it. Where mise provides Git, each Git call in such a clone then fails, and
  Claude Code and pi cannot update the plugin.
- `gradle build` compiles with warnings as errors and runs ktlint, detekt with type resolution, the tests, the coverage
  check, and PIT, the last two with the minimums of `gradle.properties`. Run it before every commit.
  `gradle ktlintFormat` applies the ktlint fixes, `-PtestForks=<n>` sets the number of test JVMs, and
  `-PpitThreads=<n>` the number of PIT threads.
- PIT fails below a mutation score or a test strength of 90%. For a mutant that survives, first delete the code that
  it shows to be redundant, and then add a test that kills it.
- The tests run TLC from `TLA2TOOLS` or from the pin in `.config/model-diagram-review/mise.toml`. `GuideTest` compiles
  the Kotlin examples of `docs/jvm.md` against the library, so an example there must compile. `PluginTest` checks the
  versions of the manifests and the skills, the names and descriptions of the skills, and the `checked-by` entries of
  the catalog. `InstallSkillsTest` runs `scripts/install-skills.sh` on a temporary project, so a new path that a skill
  reads in the plugin needs a rewrite in the script.
- Never run `gradle --stop`, and never end a process that you did not start, because all agents on a machine share
  the Gradle daemons in `~/.gradle`.
- After you change a dependency or a plugin, write `gradle/verification-metadata.xml` from an empty Gradle home with
  `GRADLE_USER_HOME=$(mktemp -d) gradle --write-verification-metadata sha256 build copyReleaseJars`, and run
  `gradle build --dependency-verification strict` from another empty Gradle home. Gradle never removes an entry, so
  delete each component that the second run did not download. CI runs the build with strict verification.
- Never lower a minimum of the coverage check or of PIT to make a build pass.
- After you change a workflow or `.github/dependabot.yml`, run `actionlint` and `zizmor --persona pedantic .github/`,
  as CI does. Pin each action to a full commit SHA with its release in a trailing `# vX.Y.Z` comment, and fix each
  finding or ignore it in place with a reason. `qodana.yaml` names the linter of the release of qodana-action that
  `run-qodana.yml` pins, so update both together.

## Conventions

- Commit messages must follow Conventional Commits, with the subject `type(scope): description` of at most 72
  characters, a blank line, and 1 to 5 bullets of at most 2 lines of at most 72 characters each. The trailers, such as
  `Co-Authored-By:`, come last.
- All prose, code comments, and commit messages must follow the writing rules in the general layer of ai-slop.
- Markdown lines have at most 120 characters, outside tables, code blocks, and link reference definitions.
- A rule in the catalog does not contain the name of a language, a framework, or a tool, except UML, the notation of
  every diagram (ADR 002). The skills and the library
  apply the rules with TLA+, Alloy, and PlantUML.
- The `name` in the front matter of a `SKILL.md` must be the name of its directory, and its `description` must have
  at most 1,024 characters, the limit of the Agent Skills format.
- KDoc may appear only on public declarations, with at most 6 lines on a type and 3 on any other declaration. A line
  comment states a reason that the code does not show, with `// ADR-NNN` for a decision of this repository or
  `// External: <url> <reason>` for a constraint from outside.
- The changelog must list every change under `[Unreleased]` until a release.

## Releases

Releases use CalVer: `YYYY-MM`, then `YYYY-MM_rev1`, and so on. Ask the maintainer before a release commit, a tag, or a
push.

1. On an up-to-date `main` with a clean working tree, run `gradle build`, which has to pass.
2. Set the version in `gradle.properties`, `.claude-plugin/marketplace.json`,
   `plugins/model-diagram-review/.claude-plugin/plugin.json`, and the `metadata.version` of each `SKILL.md`, which
   `PluginTest` compares. Rename `## [Unreleased]` in `CHANGELOG.md` to `## [<version>] - <date>` above a new empty
   `## [Unreleased]`.
3. Commit these files as `chore(release): <version>`, tag the commit with the version, and push `main` and the tag.
4. `.github/workflows/publish-release.yml` checks that the tag equals the version in `gradle.properties`, runs
   `gradle build` with strict dependency verification, attests the build provenance of the jar, and publishes the jar
   with its `.sha256` file and the section of the version in `CHANGELOG.md` as the release notes. It fails before the
   attestation when the version already has a release, because a published release never changes.
5. Compare the `.sha256` file of the release with the checksum of `gradle clean copyReleaseJars` on the release
   commit, and check the provenance with `gh attestation verify <jar> --repo se-uhd/model-diagram-review-skill`. The
   jar is reproducible, so a difference means that the build depends on the machine.
