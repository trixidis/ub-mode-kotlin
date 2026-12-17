// Same plugin block as examples/root.build.gradle.kts: pl.droidsonroids.pitest
// must be resolved next to AGP, not only in the module.
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.3.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.0" apply false

    id("org.jetbrains.kotlinx.kover") version "0.9.4" apply false
    id("io.gitlab.arturbosch.detekt") version "1.23.8" apply false
    id("de.aaschmid.cpd") version "3.5" apply false
    id("pl.droidsonroids.pitest") version "0.3.0" apply false
}
