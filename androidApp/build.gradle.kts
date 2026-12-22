plugins {
    // AGP 9 has built-in Kotlin; do not apply org.jetbrains.kotlin.android.
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "dev.pelotasplus.ugh"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "dev.pelotasplus.ugh"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    // Debug builds carry the git-ignored game-data/, so they start without asking. Release builds never do.
    sourceSets.getByName("debug").assets.directories.add(rootProject.file("game-data").path)

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(projects.sharedUI)
    implementation(libs.androidx.activity.compose)
    implementation(libs.play.services.nearby)
    // Nearby brings one from 2018, which is too old for asking permissions.
    implementation(libs.androidx.fragment)
}
