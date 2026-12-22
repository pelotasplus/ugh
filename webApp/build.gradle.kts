import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// Local, git-ignored game data goes into the web distribution so the deployed
// site starts without asking. Never committed; a checkout without it still builds.
val gameDataDir = rootProject.layout.projectDirectory.dir("game-data")
val gameDataResourcesDir = layout.buildDirectory.dir("generated/gameDataResources")

val syncGameDataResources by tasks.registering(Sync::class) {
    from(gameDataDir) {
        include("ugh-unpacked.exe")
    }
    into(gameDataResourcesDir.map { it.dir("game-data") })
    onlyIf { gameDataDir.file("ugh-unpacked.exe").asFile.exists() }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("ugh")
        browser {
            commonWebpackConfig {
                outputFileName = "ugh.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain {
            resources.srcDir(gameDataResourcesDir)
            dependencies {
                implementation(projects.sharedUI)
                implementation(compose.runtime)
                implementation(compose.ui)
            }
        }
    }
}

tasks.named("wasmJsProcessResources") {
    dependsOn(syncGameDataResources)
}
