# Changelog

Notable changes to model-diagram-review. The project uses CalVer (`YYYY-0M`, then `YYYY-0M_revN` within a month), as
described in the README. Every release is also a Git tag.

## [Unreleased]

### Added

- `gradle build` runs PIT over the library, also in CI and in the build of a release, and fails below a mutation score
  or a test strength of 90%.
- Dependabot proposes the new releases of the GitHub Actions and the Gradle dependencies once a week, each at least 7
  days after its publication.
- CI checks the workflows and the Dependabot configuration with actionlint, shellcheck, and zizmor before the build.
- Qodana runs the inspections of IntelliJ IDEA on each pull request and on `main`, with a token from the repository
  secret `QODANA_TOKEN`.
- `scripts/install-skills.sh <project root> <skills folder>...` installs both skills in a project without a plugin
  system, such as a course repository, with the catalog in `.model-diagram-review/rules/` and the path of the catalog
  in each copy rewritten.
