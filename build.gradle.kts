import dev.detekt.gradle.Detekt

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.detekt)
    alias(libs.plugins.pitest)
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
    testRuntimeOnly(libs.elk.alg.layered)
    testRuntimeOnly(libs.xbase.lib)
}

// External: https://openjdk.org/jeps/498 JDK 25 warns when ktlint calls sun.misc.Unsafe. ktlint runs as a program,
// because its Gradle plugin has no setting for Java options: https://github.com/JLLeitschuh/ktlint-gradle/issues/944
val ktlint = configurations.create("ktlint") { isCanBeConsumed = false }
dependencies {
    ktlint(libs.ktlint.cli) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.SHADOWED)) }
    }
}

fun JavaExec.runKtlint(vararg options: String) {
    classpath = ktlint
    mainClass.set("io.github.ktlint.core.Main")
    jvmArgs("--add-opens=java.base/java.lang=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
    args("--relative", *options, "src/*/kotlin/**/*.kt", "*.kts")
    inputs.files(fileTree("src") { include("*/kotlin/**/*.kt", "**/.editorconfig") })
    inputs.files(fileTree(".") { include("*.kts", ".editorconfig") })
}

val ktlintCheck =
    tasks.register<JavaExec>("ktlintCheck") {
        group = "verification"
        description = "Fails when a Kotlin file or a Gradle script breaks a rule of ktlint."
        val report = layout.buildDirectory.file("reports/ktlint.txt")
        outputs.file(report)
        mustRunAfter("ktlintFormat")
        runKtlint("--reporter=plain", "--reporter=plain,output=${report.get().asFile.path}")
    }
tasks.check { dependsOn(ktlintCheck) }
tasks.register<JavaExec>("ktlintFormat") {
    group = "formatting"
    description = "Applies the fixes of ktlint to the Kotlin files and the Gradle scripts."
    runKtlint("--format")
}

// detekt runs on the Kotlin compiler that it was built with, not on the Kotlin of the build.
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
    inputs.file(file(".config/model-diagram-review/mise.toml"))
    inputs.file(guide)
    systemProperty("guide", guide.absolutePath)
    // PluginTest reads the version, the manifests, the skills, and the catalog, and InstallSkillsTest runs
    // scripts/install-skills.sh.
    inputs.files("gradle.properties", ".claude-plugin/marketplace.json").withPropertyName("pluginFiles")
    inputs.dir("plugins").withPropertyName("plugin")
    inputs.dir("scripts").withPropertyName("scripts")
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

// PIT mutates every class of the library in each build and fails below the minimums in gradle.properties. It leaves
// out GuideTest, which compiles the guide with the classpath and the system property of the test task.
pitest {
    pitestVersion.set(libs.versions.pitest.tool)
    junit5PluginVersion.set(libs.versions.pitest.junit5)
    targetClasses.set(listOf("de.seuhd.modeldiagramreview.*"))
    targetTests.set(listOf("de.seuhd.modeldiagramreview.*"))
    excludedTestClasses.set(listOf("de.seuhd.modeldiagramreview.GuideTest"))
    jvmArgs.set(listOf("-Djava.awt.headless=true"))
    // A test may take 3 times its normal time plus 4 seconds before its mutant counts as timed out.
    timeoutConstInMillis.set(4000)
    timeoutFactor.set("3".toBigDecimal())
    outputFormats.set(listOf("HTML", "XML"))
    timestampedReports.set(false)
    avoidCallsTo.set(setOf("kotlin.jvm.internal"))
    // -PpitThreads=<n> sets the number of threads, by default one per processor.
    threads.set(
        providers
            .gradleProperty("pitThreads")
            .map { it.toInt() }
            .orElse(Runtime.getRuntime().availableProcessors())
    )
    mutationThreshold.set(providers.gradleProperty("mutationThreshold").map { it.toInt() })
    testStrengthThreshold.set(providers.gradleProperty("testStrengthThreshold").map { it.toInt() })
}

// The tests run TLC from the pin in .config/model-diagram-review/mise.toml, PluginTest reads the version, the
// manifests, and the skills, and InstallSkillsTest runs scripts/install-skills.sh.
tasks.pitest {
    inputs.file(file(".config/model-diagram-review/mise.toml"))
    inputs.files("gradle.properties", ".claude-plugin/marketplace.json").withPropertyName("pluginFiles")
    inputs.dir("plugins").withPropertyName("plugin")
    inputs.dir("scripts").withPropertyName("scripts")
}
tasks.check { dependsOn(tasks.pitest) }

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
