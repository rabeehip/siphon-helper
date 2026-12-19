rootProject.name = "siphon-helper"
include(":common", ":app", ":library", ":ffmpeg", ":aria2c")

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
