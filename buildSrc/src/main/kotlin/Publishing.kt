package com.rabeehip.siphon.helper

import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.api.publish.maven.MavenPom
import org.gradle.api.publish.maven.MavenPublication
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.get


internal fun Project.configurePublish(id: String) {

    configure<PublishingExtension> {
        publications {
            val releasePublication = create<MavenPublication>("release") {
                val resolvedGroup = project.group.toString()
                    .takeIf { it.isNotBlank() && it != "unspecified" }
                    ?: "io.github.rabeehip.siphon-helper"
                groupId = resolvedGroup
                artifactId = id
                version = project.version.toString()

                pom {
                    commonPomConfiguration()
                }
            }
            project.components.matching { it.name == "release" }.configureEach {
                releasePublication.from(this)
            }
        }

        repositories {
            maven {
                url = uri(rootProject.layout.buildDirectory.dir("staging-deploy").get().asFile.absolutePath)
            }
        }
    }
}


internal fun MavenPom.commonPomConfiguration() {
    name.set("siphon-helper")
    description.set("Siphon Helper — Android runtime wrapper for yt-dlp, Python, FFmpeg, and aria2c")
    url.set("https://github.com/rabeehip/siphon-helper")
    inceptionYear.set("2026")
    licenses {
        license {
            name.set("GPL-3.0 license")
            url.set("https://www.gnu.org/licenses/gpl-3.0.en.html")
        }
    }
    developers {
        developer {
            id.set("rabeehip")
            name.set("R.")
        }
    }
    scm {
        connection.set("scm:git:https://github.com/rabeehip/siphon-helper.git")
        url.set("https://github.com/rabeehip/siphon-helper")
    }
}
