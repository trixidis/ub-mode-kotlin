// KMP module with an Android target (commonMain + androidMain), e.g. :shared.
// Validated on a real KMP app (Kotlin 2.3.0, AGP 8.13.2, compileSdk 37):
// see docs/validation.md. Gates: UB_MODULE=:shared UB_VARIANT=Debug scripts/gates
//
// Only the ub-mode-kotlin additions are shown; keep your kotlin {} / android {} blocks.
plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.kotlinx.kover")
    id("io.gitlab.arturbosch.detekt")
    id("de.aaschmid.cpd")
    id("pl.droidsonroids.pitest")   // version declared in the root build (see root.build.gradle.kts)
}

// --- Crapper -> Kover + scripts/crap -------------------------------------
// ./gradlew :shared:koverXmlReportDebug  ->  build/reports/kover/reportDebug.xml
kover {
    useJacoco("0.8.16")   // COMPLEXITY counter per method (Kover's own engine has none)
    reports {
        filters {
            excludes {
                annotatedBy("androidx.compose.ui.tooling.preview.Preview")
                packages("*.di")                  // Koin modules: wiring, not logic
                classes("*Database*Impl*", "*Queries*")   // SQLDelight generated code
            }
        }
    }
}

// --- CC cross-check -> Detekt --------------------------------------------
// The default `detekt` task of a KMP module does not know the KMP source sets.
val kmpSources = listOf("src/commonMain/kotlin", "src/androidMain/kotlin")
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootDir.resolve("config/detekt/detekt.yml"))
    source.setFrom(kmpSources)
}
tasks.register<io.gitlab.arturbosch.detekt.Detekt>("detektComplexity") {
    setSource(files(kmpSources))
    config.setFrom(rootDir.resolve("config/detekt/complexity-all.yml"))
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
    source = fileTree("src") { include("commonMain/**/*.kt", "androidMain/**/*.kt") }
    reports { xml.required.set(true); text.required.set(true) }
}

// --- Mutator -> Pitest + scripts/mutants ---------------------------------
// ./gradlew :shared:pitestDebug  ->  build/reports/pitest/debug/mutations.xml
// Runs the androidUnitTest + commonTest tests compiled for the debug variant.
pitest {
    pitestVersion.set("1.31.0")
    targetClasses.set(listOf("com.example.domain.*"))   // start with the pure domain
    threads.set(4)
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
    // With the KMP plugin the Android target's classes land in tmp/kotlin-classes/<variant>,
    // which the plugin does not look at: without this line Pitest finds no mutation at all.
    additionalMutableCodePaths.set(listOf(layout.buildDirectory.dir("tmp/kotlin-classes/debug").get().asFile))
    avoidCallsTo.set(listOf("kotlin.jvm.internal", "kotlin.ResultKt", "kotlinx.coroutines", "io.github.aakira.napier"))
    excludedClasses.set(listOf("*\$\$inlined\$*"))
    excludedMethods.set(listOf("hashCode", "equals", "toString", "component*", "copy", "copy\$default"))
}
