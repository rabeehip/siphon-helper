// Top-level build file where you can add configuration options common to all sub-projects/modules.
buildscript {
    val kotlin_version by extra("1.9.25")
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools.build:gradle:8.13.0")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:$kotlin_version")
    }
}

val versionMajor = 1
val versionMinor = 0
val versionPatch = 0
val versionBuild = 0
val versionCode = versionMajor * 100000 + versionMinor * 1000 + versionPatch * 100 + versionBuild
val versionName = "$versionMajor.$versionMinor.$versionPatch"

extra.apply {
    set("versionCode", versionCode)
    set("versionName", versionName)
    set("appCompatVer", "1.4.2")
    set("junitVer", "4.13.2")
    set("androidJunitVer", "1.1.3")
    set("espressoVer", "3.4.0")
    set("jacksonVer", "2.11.1")
    set("commonsIoVer", "2.5")
    set("commonsCompressVer", "1.12")
    set("coreKtxVer", "1.8.0")
}

allprojects {
    if (group == "unspecified" || group.toString().isBlank()) {
        group = "com.github.rabeehip"
    }
    version = versionName
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

tasks.register("packagePublishedArtifacts") {
    val librariesToPublish = listOf("common", "library", "aria2c", "ffmpeg")
    librariesToPublish.forEach {
        dependsOn(":$it:publishReleasePublicationToMavenRepository")
    }
    doLast {
        val stagingDir = project.layout.buildDirectory.dir("staging-deploy").get().asFile
        val archiveFile = project.layout.buildDirectory.file("archive-$versionName.zip").get().asFile
        exec {
            workingDir = stagingDir
            standardOutput = System.out
            errorOutput = System.err

            val groupPath = project.group.toString().replace('.', '/')
            val zipCommands = listOf(
                "zip",
                "-r",
                archiveFile.absolutePath,
            ) + librariesToPublish.map { "$groupPath/$it/$versionName" }

            commandLine(zipCommands)
        }
    }
}
