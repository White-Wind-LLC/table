package ua.wwind.table.convention.kmp.target

import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework

plugins {
    kotlin("multiplatform")
}

kotlin {
    // No iosX64: Compose Multiplatform 1.13 no longer publishes it.
    val iosTargets = listOf(iosArm64(), iosSimulatorArm64())

    val xcFramework = XCFramework()

    iosTargets.forEach { target ->
        target.binaries.framework {
            baseName =
                project.name
                    .replaceFirstChar { char -> if (char.isLowerCase()) char.titlecase() else char.toString() }
                    .replace("-", "_")
            isStatic = true

            // Package into XCFramework (recommended for iOS)
            xcFramework.add(this)
        }
    }
}

// Disable legacy fat framework tasks to prevent accidental execution
// (e.g., `linkDebugFrameworkIosFat`) which can fail if some slices are not present.
tasks.matching { it.name.contains("IosFat") }.configureEach {
    enabled = false
}
