@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import com.codingfeline.buildkonfig.compiler.FieldSpec.Type.STRING
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.build.config)
}

// composeApp uses the `android.kotlin.multiplatform.library` plugin, so with the
// default `generateResClass = auto` Compose skips generating the `Res` class
// (it treats a KMP *library* module as not owning the public resource class).
// Force it to `always` so `Res` is generated for this app module.
compose.resources {
    generateResClass = always
    // Fixed so the generated Res package does not follow rootProject.name.
    packageOfResClass = "limusic.composeapp.generated.resources"
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xwhen-guards")
        freeCompilerArgs.add("-Xcontext-parameters")
        freeCompilerArgs.add("-Xmulti-dollar-interpolation")
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }
    android {
        namespace = "com.simohypers.limusic.composeapp"
        compileSdk = 37
        minSdk = 26
        withJava()
        withHostTest {}
        androidResources {
            enable = true
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
        // Whole-program phases are the memory peak of a Release link, and the standard GitHub
        // macOS runner cannot hold all of them. Two are safe to skip:
        //  - DevirtualizationAnalysis only computes and logs the constraint graph; the later
        //    Devirtualization pass builds the graph it actually needs.
        //  - RemoveRedundantCallsToStaticInitializersPhase builds a call graph that unfolds every
        //    call site (Int.MAX_VALUE), which is what ran the heap out at 8 GB after 14 minutes;
        //    skipping it only leaves redundant static-initializer calls in the binary.
        // The lean link (release CI only) keeps devirtualization, DCE and escape analysis.
        if (providers.gradleProperty("limusic.leanReleaseLink").isPresent) {
            target.binaries.all {
                freeCompilerArgs +=
                    "-Xdisable-phases=DevirtualizationAnalysis,RemoveRedundantCallsToStaticInitializersPhase"
            }
        }
    }

    sourceSets {
        dependencies {
            val composeBom = project.dependencies.platform(libs.compose.bom)
            val koinBom = project.dependencies.platform(libs.koin.bom)
            implementation(composeBom)
            implementation(koinBom)
        }
        androidMain.dependencies {
            implementation(libs.coil.network.okhttp)
            implementation(libs.ktor.client.cio)

            api(project.dependencies.platform(libs.koin.bom))
            api(libs.koin.android)
            implementation(libs.koin.androidx.compose)

            implementation(libs.jetbrains.ui.tooling.preview)
            implementation(libs.ui.tooling.preview)
            implementation(libs.constraintlayout.compose)

            api(libs.work.runtime.ktx)

            // Runtime
            api(libs.startup.runtime)

            api(projects.media3)
            api(projects.media3Ui)

            // Google Cast (gated: real SDK for full builds, no-op stub for FOSS builds)
            implementation(projects.castEmpty)

            // Listen Together QR codes: ZXing draws and reads them, CameraX feeds the scanner.
            // Not ML Kit or Google's code scanner, which are proprietary.
            implementation(libs.zxing.core)
            implementation(libs.camera.camera2)
            implementation(libs.camera.lifecycle)
            implementation(libs.camera.view)
        }
        commonMain.dependencies {
            implementation(libs.runtime)
            implementation(libs.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.components.resources)
            implementation(libs.jetbrains.ui.tooling.preview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)

            // Compose
            implementation(libs.compose.material3.adaptive)
            implementation(libs.compose.material.ripple)

            // Other module
            api(projects.common)
            api(projects.domain)
            implementation(projects.data)
            implementation(projects.discord)

            // `api` rather than `implementation` so :androidApp can hand it the credentials from
            // BuildKonfig at startup.
            api(projects.lastfm)

            // Navigation Compose
            implementation(libs.navigation.compose)

            // Kotlin Serialization
            implementation(libs.kotlinx.serialization.json)

            // Coil
            api(libs.coil.compose)
            api(libs.kmpalette.core)
            api(libs.kmpalette.network)
            implementation(libs.materialkolor)
            implementation(libs.ktor.client.core)
            implementation(libs.okio)

            // DataStore
            implementation(libs.datastore.preferences)

            // Lottie

            // Paging 3
            implementation(libs.androidx.paging.common)
            implementation(libs.paging.compose)


            // Koin
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            // Jetbrains Markdown

            // Blur Haze
            implementation(libs.haze)
            implementation(libs.haze.blur)
            implementation(libs.haze.material)

            api(libs.cmptoast)

            // Liquid glass
        }
        iosMain.dependencies {
            implementation(libs.coil.network.ktor3)
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

buildkonfig {
    packageName = "com.simohypers.limusic"
    exposeObjectWithName = "BuildKonfig"
    defaultConfigs {
        val versionName =
            libs.versions.version.name
                .get()
        buildConfigField(STRING, "versionName", versionName)
        // No crash reporting in this app; kept so configCrashlytics keeps its signature.
        buildConfigField(STRING, "sentryDsn", "")

        // Desktop Limusic's Last.fm API account, from the git-ignored local.properties. A build
        // without it hides Last.fm rather than offering a sign-in that can't work.
        val secrets = Properties().apply { rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }
        buildConfigField(STRING, "lastfmApiKey", secrets.getProperty("LASTFM_API_KEY") ?: "")
        buildConfigField(STRING, "lastfmSecret", secrets.getProperty("LASTFM_SECRET") ?: "")
        // A local test server for the updater (http://127.0.0.1:PORT over adb reverse). Debug builds only.
        buildConfigField(STRING, "updateBase", secrets.getProperty("limusic.updateBase") ?: "")
        // A local Limusic Lyrics server (http://localhost:PORT over adb reverse). Debug builds only.
        buildConfigField(STRING, "lyricsServer", secrets.getProperty("limusic.lyricsServer") ?: "")
    }
}

// Wire BuildKonfig output as input to AGP ArtProfile prepare tasks.
// Required by Gradle 9 strict task dependency validation. BuildKonfig 0.21.0
// migrated to AGP 9.2.1 + Gradle 9.4.1 but doesn't auto-wire
// generateBuildKonfig output to AGP's prepare*ArtProfile tasks.
// Refs: moko-resources#421.
afterEvaluate {
    tasks
        .matching { it.name.startsWith("prepare") && it.name.endsWith("ArtProfile") }
        .configureEach {
            dependsOn("generateBuildKonfig")
        }
}