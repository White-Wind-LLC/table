dependencyResolutionManagement {
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

// Named apart from the build-logic of a build that includes this one from source.
rootProject.name = "table-build-logic"
