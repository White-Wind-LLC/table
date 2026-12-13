package ua.wwind.table.convention

import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinMultiplatform
import com.vanniktech.maven.publish.SourcesJar

plugins {
    // Vanniktech Maven Publish plugin
    id("com.vanniktech.maven.publish")
}

val pomName: String = providers.gradleProperty("POM_NAME").get()
val pomDescription: String = providers.gradleProperty("POM_DESCRIPTION").get()
val pomInceptionYear: String = providers.gradleProperty("POM_INCEPTION_YEAR").get()
val pomUrl: String = providers.gradleProperty("POM_URL").get()

val pomLicenseName: String = providers.gradleProperty("POM_LICENSE_NAME").get()
val pomLicenseUrl: String = providers.gradleProperty("POM_LICENSE_URL").get()
val pomLicenseDist: String = providers.gradleProperty("POM_LICENSE_DIST").get()

val pomDeveloperId: String = providers.gradleProperty("POM_DEVELOPER_ID").get()
val pomDeveloperName: String = providers.gradleProperty("POM_DEVELOPER_NAME").get()
val pomDeveloperUrl: String = providers.gradleProperty("POM_DEVELOPER_URL").get()

val pomScmUrl: String = providers.gradleProperty("POM_SCM_URL").get()
val pomScmConnection: String = providers.gradleProperty("POM_SCM_CONNECTION").get()
val pomScmDevConnection: String = providers.gradleProperty("POM_SCM_DEV_CONNECTION").get()

val artifactId: String = project.name

mavenPublishing {
    // Targets Maven Central via Sonatype; host can be customized if needed
    publishToMavenCentral()
    signAllPublications()

    // Maven Central requires a -javadoc.jar but not its content. An empty one per publication keeps
    // releases small (Dokka jars were ~28 MB of the ~52 MB per release and count against the
    // namespace's monthly limit). KDoc in the IDE comes from -sources.jar; the API reference is
    // published on the docs site (deploy-docs.yml, `dokkaGenerateHtml`).
    // Empty androidVariantsToPublish matches what Vanniktech picks on its own for
    // com.android.kotlin.multiplatform.library, so the published variants stay as they were.
    configure(
        KotlinMultiplatform(
            javadocJar = JavadocJar.Empty(),
            sourcesJar = SourcesJar.Sources(),
            androidVariantsToPublish = emptyList(),
        ),
    )

    coordinates(
        project.group.toString(),
        artifactId,
        project.version.toString(),
    )

    pom {
        name.set(pomName)
        description.set(pomDescription)
        inceptionYear.set(pomInceptionYear)
        url.set(pomUrl)

        licenses {
            license {
                name.set(pomLicenseName)
                url.set(pomLicenseUrl)
                distribution.set(pomLicenseDist)
            }
        }

        developers {
            developer {
                id.set(pomDeveloperId)
                name.set(pomDeveloperName)
                url.set(pomDeveloperUrl)
            }
        }

        scm {
            url.set(pomScmUrl)
            connection.set(pomScmConnection)
            developerConnection.set(pomScmDevConnection)
        }
    }
}

// Build should fail if tests fail, like in your example
tasks.named("build").configure {
    dependsOn("check")
}
