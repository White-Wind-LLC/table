@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import ua.wwind.table.convention.util.configureSampleBrowser

plugins {
    id("ua.wwind.table.convention.kmp.target.android")
    id("ua.wwind.table.convention.kmp.desktop-app")
    id("ua.wwind.table.convention.compose")
    id("ua.wwind.table.convention.coroutines")
}

val jsOutputModuleName: String = providers.gradleProperty("jsOutputModuleName").get()
val jsOutputFileName: String = providers.gradleProperty("jsOutputFileName").get()

val iosFrameworkBaseName: String = providers.gradleProperty("iosFrameworkBaseName").get()

kotlin {
    jvm()

    js {
        outputModuleName = jsOutputModuleName
        browser { configureSampleBrowser(jsOutputFileName) }
        // Also disable Kotlin/JS compiler source maps to prevent inlined data source maps
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            sourceMap.set(false)
        }
        binaries.executable()
    }

    wasmJs {
        outputModuleName = jsOutputModuleName
        browser { configureSampleBrowser(jsOutputFileName) }
        // Also disable Kotlin/JS compiler source maps to prevent inlined data source maps
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            sourceMap.set(false)
        }
        binaries.executable()
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach {
        it.binaries.framework {
            baseName = iosFrameworkBaseName
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":table-core"))
            implementation(project(":table-format"))
            implementation(project(":table-paging"))
            implementation(libs.paging.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
            implementation(libs.kermit)
            implementation(libs.liquid)
            implementation(libs.fastscroller.core)
            implementation(libs.compose.components.resources)
        }

        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.assertk)
            implementation(libs.coroutines.test)
            implementation(libs.turbine.turbine)
            implementation(libs.compose.ui.test)
        }

        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
        }

        jvmMain.dependencies {
            implementation(libs.compose.desktop.jvm)
            implementation(libs.kotlinx.coroutines.swing)
        }

        jsMain.dependencies {
            implementation(libs.compose.html.core)
        }

        iosMain.dependencies {
        }
    }
}

compose.resources {
    packageOfResClass = "ua.wwind.table.sample.generated.resources"
    publicResClass = false
    generateResClass = always
}

// `-PreadmeScreenshotsDir=<absolute path>` makes ReadmeScreenshotsTest write the README images there.
providers.gradleProperty("readmeScreenshotsDir").orNull?.let { dir ->
    tasks.named<Test>("jvmTest") {
        systemProperty("readme.screenshots.dir", dir)
        // The images are the point of such a run, so it never counts as up to date.
        outputs.upToDateWhen { false }
    }
}
