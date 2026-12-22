import java.util.Properties
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKmpLibrary)
}

// Importer and game rules. Must NOT depend on Compose.
kotlin {
    // Must match :desktopApp, or the desktop run fails with UnsupportedClassVersionError.
    jvmToolchain(17)

    jvm()

    android {
        namespace = "dev.pelotasplus.ugh.logic"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
    }

    // No iosX64: CMP 1.11 does not publish for it, kept in step with :sharedUI.
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { it.binaries.framework { baseName = "SharedLogic"; isStatic = true } }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets {
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
    }
}

// Tests against the original: where the game and the reference export are.
// Both are optional and are task inputs, so a cached run without them is not reused.
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val gameDir: String = local.getProperty("ugh.game.dir") ?: rootProject.file("game-data").path
val originalDir: String = local.getProperty("ugh.original.dir") ?: rootProject.file("../Ugh (1992)(Playbyte)").path
val referenceDir: String = local.getProperty("ugh.reference.dir") ?: ""

tasks.withType<Test>().configureEach {
    for ((name, dir) in listOf("ugh.game.dir" to gameDir, "ugh.original.dir" to originalDir, "ugh.reference.dir" to referenceDir)) {
        systemProperty(name, dir)
        if (dir.isNotBlank()) inputs.files(dir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName(name)
    }
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = true
    }
}
