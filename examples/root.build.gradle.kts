// Root build.gradle.kts of an Android / KMP project.
//
// pl.droidsonroids.pitest depends on an older AGP (8.5.1). Declared only in a
// module's plugins {} block it loads that AGP in the module's classloader, and
// newer AGP DSL (e.g. compileSdk { version = release(37) }) stops compiling.
// Declaring it here, next to AGP, lets Gradle resolve one AGP for both.
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("com.android.library") version "8.13.2" apply false
    id("org.jetbrains.kotlin.multiplatform") version "2.3.0" apply false
    id("org.jetbrains.kotlin.android") version "2.3.0" apply false

    id("org.jetbrains.kotlinx.kover") version "0.9.4" apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false
    id("de.aaschmid.cpd") version "3.5" apply false
    id("pl.droidsonroids.pitest") version "0.3.0" apply false
}
