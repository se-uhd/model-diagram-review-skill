# How do consumers get the library?

## Decision Metadata

### Status

Accepted

### Date

2026-12-22

### Involved

* Sebastian Baltes (decision)
* Claude Code (analysis and implementation)

## Context

Coffee Kitty and campus-coffee-consumption each had a copy of about 1,800 lines of Kotlin in their subproject `models`,
which ran TLC, parsed its output, drew the statecharts, read the Alloy models, and drew the class diagrams. Five of the
nineteen shared files differed by 3 to 35 lines. On 2026-11-27, code-slop-skill took the library over as the jar
`code-slop-models` of its releases (its ADR 008). On 2026-12-22, the library and its two skills moved to this
repository, so that code-slop-skill keeps only the checks and reviews of tests, comments, and documents. In Coffee
Kitty, the models are optional (`-Pmodels`, ADR 012 of Coffee Kitty), so that a student needs neither TLA+ nor Alloy,
and `gradle build` without `-Pmodels` must not download anything new.

## Considered Options

* Keep a copy in each repository.
* Publish the library to Maven Central or through JitPack.
* Attach the jar to each GitHub release, and resolve it through an Ivy repository that points at the download URL of
  the release.

## Decision(s)

The third option, as in code-slop-skill, because it does not need an account or another service, and Gradle checks the
jar against a checksum that the repository commits.

* The jar `model-diagram-review-<version>.jar` does not bundle a dependency. A repository declares PlantUML, the Alloy
  Analyzer, and the Kotlin standard library itself, with the versions in its own version catalog, because an Ivy
  repository that serves only the jar does not give Gradle dependency metadata. The Kotlin standard library must have at
  least the `kotlin` version in `gradle/libs.versions.toml` of the release. A Kotlin build declares it already, and a
  Java build adds `org.jetbrains.kotlin:kotlin-stdlib`.
* A repository declares the Ivy repository with the pattern `[revision]/[artifact]-[revision](-[classifier]).[ext]`
  below `https://github.com/se-uhd/model-diagram-review-skill/releases/download`, as exclusive content for the group
  `de.seuhd.modeldiagramreview`, so that Gradle does not look up another dependency there. With the classifier in the
  pattern, a request for the sources jar does not get the main jar under another name.
* `gradle/verification-metadata.xml` of the repository holds the SHA-256 checksum of the jar. A repository without
  dependency verification trusts every other artifact in that file and checks only this one.
* The version catalog of the repository pins the version of the library, because the library has releases of its own
  and no longer shares the version of code-slop.
* A repository with optional models declares the Ivy repository only when it includes the subproject, so that a build
  without the models resolves nothing from the releases.
* The library writes one output for both repositories. Where the two copies differed in an output, such as the title
  and the caption of the class diagram, each repository takes the output of the library. Each repository keeps its
  views, its `main` function that passes the views to `runStatecharts`, its TLA+ and Alloy models, and its conformance
  tests.
* `gradle copyReleaseJars` writes the jar to `build/release` in the layout of a release. In a repository,
  `-PmodelDiagramReviewReleases=<URL>` points the Ivy repository there, to test a build before the release.

## Consequences

* A new release of the library needs a new version and a new checksum in each repository, in the same commit.
* A repository and the library must agree on the versions of PlantUML and the Alloy Analyzer. The library compiles
  against the versions in its version catalog.
* The group `de.seuhd.modeldiagramreview` and the package `de.seuhd.modeldiagramreview` replace `de.seuhd.codeslop` and
  `de.seuhd.codeslop.models`, because the exclusive content of one group can come from only one Ivy repository, and a
  repository resolves `code-slop-detekt` from the releases of code-slop-skill. A repository therefore changes its Ivy
  repository, its imports, and the main class of its class diagram tasks once.
