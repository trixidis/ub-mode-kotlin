// Classic Android library module (com.android.library + org.jetbrains.kotlin.android).
// Gates: UB_MODULE=:feature UB_VARIANT=Debug scripts/gates
//
// Only the ub-mode-kotlin additions are shown; keep your android {} block.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlinx.kover")
    id("io.gitlab.arturbosch.detekt")
    id("de.aaschmid.cpd")
    id("pl.droidsonroids.pitest")   // version declared in the root build (see root.build.gradle.kts)
}

android {
    // API 37+: use the minor-level DSL. With `compileSdk = 37` pl.droidsonroids.pitest 0.3.0
    // looks for platforms/android-37/android.jar, but the SDK installs platforms/android-37.0.
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    testOptions {
        unitTests.isReturnDefaultValues = true   // android.jar stubs return defaults instead of throwing
    }
}

// --- Crapper -> Kover + scripts/crap -------------------------------------
// ./gradlew :feature:koverXmlReportDebug  ->  build/reports/kover/reportDebug.xml
kover {
    useJacoco("0.8.16")
    reports {
        filters {
            excludes {
                annotatedBy("androidx.compose.ui.tooling.preview.Preview")
                classes("*.BuildConfig", "*.R", "*.R\$*", "*_Factory*", "*_HiltModules*", "Hilt_*")
            }
        }
    }
}

// --- CC cross-check -> Detekt --------------------------------------------
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootDir.resolve("config/detekt/detekt.yml"))
}
tasks.register<io.gitlab.arturbosch.detekt.Detekt>("detektComplexity") {
    setSource(files("src/main/kotlin", "src/main/java"))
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
    source = fileTree("src/main") { include("**/*.kt") }
    reports { xml.required.set(true); text.required.set(true) }
}

// --- Mutator -> Pitest + scripts/mutants ---------------------------------
// ./gradlew :feature:pitestDebug  ->  build/reports/pitest/debug/mutations.xml
pitest {
    pitestVersion.set("1.31.0")
    // junit5PluginVersion.set("1.2.3")   // only if the unit tests use JUnit 5
    targetClasses.set(listOf("com.example.feature.*"))
    threads.set(4)
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
    avoidCallsTo.set(listOf("kotlin.jvm.internal", "kotlin.ResultKt", "kotlinx.coroutines", "timber.log"))
    excludedClasses.set(listOf("*\$\$inlined\$*", "*ComposableSingletons*", "*.BuildConfig", "*.R", "*.R\$*"))
    excludedMethods.set(listOf("hashCode", "equals", "toString", "component*", "copy", "copy\$default"))
}
