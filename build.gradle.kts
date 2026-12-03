// AGP 9.x já traz Kotlin integrado: não aplicamos org.jetbrains.kotlin.android.
// O KGP é fixado pelo catálogo para alinhar compilador, plugin Compose e serialização.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
