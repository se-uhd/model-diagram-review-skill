import dev.detekt.gradle.Detekt
import org.jlleitschuh.gradle.ktlint.tasks.BaseKtLintCheckTask

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    jacoco
}

repositories {
    mavenCentral()
}

kotlin {
    jvmToolchain(
        libs.versions.java
            .get()
            .toInt()
    )
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

// ADR-001 the jar contains no dependency, so a repository declares PlantUML, the Alloy Analyzer, and kotlin-stdlib
dependencies {
    compileOnly(libs.plantuml.mit)
    compileOnly(libs.alloy.core)

    testImplementation(libs.plantuml.mit)
    testImplementation(libs.alloy.core)
    testImplementation(libs.kotlin.compiler.embeddable)
    testImplementation(libs.kotlin.reflect)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.assertj.core)
    testRuntimeOnly(libs.junit.platform.launcher)
    testRuntimeOnly(libs.slf4j.nop)
}

ktlint {
    version.set(libs.versions.ktlint.tool)
}

// The ktlint report names each file by its absolute path, so the cache key includes the checkout path.
tasks.withType<BaseKtLintCheckTask>().configureEach {
    inputs.property("checkout", layout.projectDirectory.asFile.absolutePath)
}

// ktlint and detekt run on the Kotlin compilers that they were built with, not on the Kotlin of the build.
configurations.matching { it.name.startsWith("ktlint") }.configureEach {
    val version =
        libs.versions.ktlint.kotlin
            .get()
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") useVersion(version)
    }
}
configurations.matching { it.name.startsWith("detekt") }.configureEach {
    val version =
        libs.versions.detekt.kotlin
            .get()
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin") useVersion(version)
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.from(file("config/detekt/detekt.yml"))
}

// All rules apply to the tests too.
tasks.named<Detekt>("detekt") {
    setSource(files("src/main/kotlin", "src/test/kotlin", "build.gradle.kts", "settings.gradle.kts"))
}

// The rules of type-resolution.yml run with type resolution, also in check.
val typeResolved = tasks.withType<Detekt>().matching { it.name in setOf("detektMain", "detektTest") }
typeResolved.configureEach {
    config.setFrom(file("config/detekt/type-resolution.yml"))
    buildUponDefaultConfig.set(false)
}
tasks.named("check") { dependsOn(typeResolved) }

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

val guide = file("docs/jvm.md")

tasks.test {
    useJUnitPlatform()
    // -PtestForks=<n> sets the number of test JVMs, by default one per two processors.
    maxParallelForks =
        providers
            .gradleProperty("testForks")
            .map { it.toInt() }
            .orElse((Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1))
            .get()
    // External: https://openjdk.org/jeps/498 JDK 25 warns when the Kotlin compiler of GuideTest calls
    // sun.misc.Unsafe, and a forked test JVM does not inherit the flags of the Gradle daemon.
    jvmArgs("-Djava.awt.headless=true", "--sun-misc-unsafe-memory-access=allow", "--enable-native-access=ALL-UNNAMED")
    inputs.file(file("mise.toml"))
    inputs.file(guide)
    systemProperty("guide", guide.absolutePath)
    // PluginTest reads the version, the manifests, the skills, and the catalog.
    inputs.files("gradle.properties", ".claude-plugin/marketplace.json").withPropertyName("pluginFiles")
    inputs.dir("plugins").withPropertyName("plugin")
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

// The coverage check with the minimums in gradle.properties, and a covered line in every function.
tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.test)
    val lines = providers.gradleProperty("coverageLines").get().toBigDecimal()
    val branches = providers.gradleProperty("coverageBranches").get().toBigDecimal()
    violationRules {
        rule {
            limit {
                counter = "LINE"
                minimum = lines
            }
            limit {
                counter = "BRANCH"
                minimum = branches
            }
        }
        rule {
            element = "METHOD"
            // The methods that Kotlin adds for lambdas and default arguments, which a call with all arguments skips.
            excludes = listOf("*lambda*", $$"*$default(*", "*DefaultConstructorMarker*")
            limit {
                counter = "LINE"
                value = "COVEREDCOUNT"
                minimum = "1".toBigDecimal()
            }
        }
    }
}
tasks.check { dependsOn(tasks.jacocoTestCoverageVerification) }

tasks.jar {
    manifest {
        attributes("Implementation-Version" to project.version)
    }
}

// Reproducible jars, so that building a commit gives the checksum of its release.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

// ADR-001 a repository can test a build before its release by using build/release as its Ivy repository
tasks.register<Copy>("copyReleaseJars") {
    group = "distribution"
    description = "Copies the jar to build/release/<version>/, the path of the asset of a GitHub release."
    from(tasks.jar)
    into(layout.buildDirectory.dir("release/${project.version}"))
}
