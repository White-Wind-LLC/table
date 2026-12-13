plugins {
    id("ua.wwind.table.convention.kmp.library")
    id("ua.wwind.table.convention.kmp.target.all")
    id("ua.wwind.table.convention.compose")
    id("ua.wwind.table.convention.publishing")
    id("ua.wwind.table.convention.logging")
    id("ua.wwind.table.convention.test")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // DrawableResource is the public type of TableIcons, so consumers need it on their classpath.
            api(libs.compose.components.resources)
            implementation(libs.reorderable)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.compose.ui.test)
        }
        jvmTest.dependencies {
            implementation(libs.compose.desktop.jvm)
        }
    }
}

compose.resources {
    packageOfResClass = "ua.wwind.table.generated.resources"
    publicResClass = false
    generateResClass = always
}
