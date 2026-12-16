// Pure Kotlin/JVM module (e.g. the domain of an Android or KMP app, kept free of
// Android so it runs on the plain JVM). Every ub-mode "Make it Right" gate is wired
// here and runs with: ../../scripts/gates  (see README "Gates").
plugins {
    kotlin("jvm") version "2.3.0"
    id("org.jetbrains.kotlinx.kover") version "0.9.4"
    id("io.gitlab.arturbosch.detekt") version "1.23.8"
    id("de.aaschmid.cpd") version "3.5"
    id("info.solidsoft.pitest") version "1.19.0"
}

// Builds with the JDK that runs Gradle (17+); add a toolchain if you need to pin one.

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }

// --- Crapper -> Kover + scripts/crap -------------------------------------
kover {
    // The JaCoCo engine writes a COMPLEXITY counter per method; Kover's default
    // engine does not (scripts/crap then falls back to branches/2 + 1).
    useJacoco("0.8.16")
}

// --- CC cross-check -> Detekt --------------------------------------------
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootDir.resolve("../config/detekt/detekt.yml"))
}
tasks.register<io.gitlab.arturbosch.detekt.Detekt>("detektComplexity") {
    description = "Source-level CC of every function, for scripts/crap --detekt"
    setSource(files("src/main/kotlin"))
    config.setFrom(rootDir.resolve("../config/detekt/complexity-all.yml"))
    buildUponDefaultConfig = false
    ignoreFailures = true
    reports { xml.required.set(true); xml.outputLocation.set(layout.buildDirectory.file("reports/detekt/complexity.xml")) }
}

// --- Dryer -> CPD (exact copies) + scripts/dry (near duplicates) ---------
cpd {
    language = "kotlin"
    toolVersion = "7.30.0"
    minimumTokenCount = 50
}
tasks.named<de.aaschmid.gradle.plugins.cpd.Cpd>("cpdCheck") {
    source = fileTree("src/main/kotlin")
    reports { xml.required.set(true); text.required.set(true) }
}

// --- Mutator -> Pitest + scripts/mutants ---------------------------------
pitest {
    pitestVersion.set("1.31.0")
    junit5PluginVersion.set("1.2.3")
    targetClasses.set(listOf("sample.*"))
    threads.set(Runtime.getRuntime().availableProcessors())
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
    // Kotlin bytecode noise: null-check intrinsics, Result unboxing in coroutines.
    avoidCallsTo.set(listOf("kotlin.jvm.internal", "kotlin.ResultKt", "kotlinx.coroutines"))
    // Bodies of inline functions from other libraries, copied into our classes.
    excludedClasses.set(listOf("*\$\$inlined\$*"))
    excludedMethods.set(listOf("hashCode", "equals", "toString", "component*", "copy", "copy\$default"))
}
