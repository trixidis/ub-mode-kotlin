// Test Android app for ub-mode-kotlin: every gate of examples/android-module,
// on a com.android.application module with Compose.
//   ./gradlew :app:assembleDebug                       build the app
//   UB_MODULE=:app UB_VARIANT=Debug ../../scripts/gates   run the gates
//   scenarios/run                                       break each gate on purpose
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlinx.kover")
    id("io.gitlab.arturbosch.detekt")
    id("de.aaschmid.cpd")
    id("pl.droidsonroids.pitest")
}

android {
    namespace = "dev.ubmode.garage"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        applicationId = "dev.ubmode.garage"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.01.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

// The UI layer is a humble object: Composables and the Activity only render
// GarageUiState and forward intents. Their logic lives in presentation/ and
// domain/, which every gate covers. Screenshot or instrumented tests would be
// the way to gate the UI itself; they are out of scope for this sample.
val humbleUi = "dev.ubmode.garage.ui"

// --- Crapper -> Kover + scripts/crap -------------------------------------
kover {
    useJacoco("0.8.16")
    reports {
        filters {
            excludes {
                packages(humbleUi)
                classes("dev.ubmode.garage.BuildConfig", "dev.ubmode.garage.R", "dev.ubmode.garage.R\$*")
            }
        }
    }
}

// --- CC cross-check -> Detekt --------------------------------------------
detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootDir.resolve("../config/detekt/detekt.yml"), rootDir.resolve("config/detekt-compose.yml"))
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
pitest {
    pitestVersion.set("1.31.0")
    targetClasses.set(listOf("dev.ubmode.garage.domain.*", "dev.ubmode.garage.presentation.*"))
    threads.set(4)
    outputFormats.set(listOf("XML", "HTML"))
    timestampedReports.set(false)
    avoidCallsTo.set(listOf("kotlin.jvm.internal", "kotlin.ResultKt", "kotlinx.coroutines"))
    excludedClasses.set(listOf("*\$\$inlined\$*"))
    excludedMethods.set(listOf("hashCode", "equals", "toString", "component*", "copy", "copy\$default"))
}
