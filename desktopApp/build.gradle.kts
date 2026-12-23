import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    // No version: AGP 9's built-in Kotlin already puts KGP on the classpath.
    id("org.jetbrains.kotlin.jvm")
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(projects.sharedUI)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)
    testImplementation(libs.kotlin.test)
}

compose.desktop {
    application {
        mainClass = "dev.pelotasplus.ugh.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Ugh"
            packageVersion = "1.0.0"
            macOS { iconFile = file("icons/ugh.icns") }
            windows { iconFile = file("icons/ugh.ico") }
            linux { iconFile = file("src/main/resources/icon.png") }
        }
    }
}

// Resolve the default data folders against the project root when launched via Gradle.
tasks.withType<JavaExec>().configureEach { workingDir = rootProject.projectDir }
