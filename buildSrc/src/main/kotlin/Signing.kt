package com.rabeehip.siphon.helper

import org.gradle.api.Project
import org.gradle.api.publish.PublishingExtension
import org.gradle.kotlin.dsl.get
import org.gradle.kotlin.dsl.getByType
import org.gradle.plugins.signing.SigningExtension

internal fun Project.configureSigning() {
    val shouldSign = project.hasProperty("signing.gnupg.keyName") ||
        project.hasProperty("signing.keyId") ||
        System.getenv("SIGNING_ENABLED")?.equals("true", ignoreCase = true) == true

    if (!shouldSign) return

    val publishing = extensions.getByType<PublishingExtension>()
    extensions.getByType<SigningExtension>().run {
        isRequired = false
        useGpgCmd()
        sign(publishing.publications["release"])
    }
}
