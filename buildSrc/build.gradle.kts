plugins {
    `kotlin-dsl`
    id("signing")
    id("maven-publish")
}

repositories {
    mavenCentral()
    google()
}

dependencies {
    implementation("com.android.tools.build:gradle:8.13.2")
    implementation(gradleApi())
    implementation(localGroovy())
}

gradlePlugin {
    plugins {
        create("PublishPlugin") {
            id = "com.rabeehip.siphon.helper"
            implementationClass = "com.rabeehip.siphon.helper.PublishPlugin"
        }
    }
}

kotlin {
    jvmToolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}