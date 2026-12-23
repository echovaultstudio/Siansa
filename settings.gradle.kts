// Google's copy of Maven Central comes first: Maven Central refuses downloads at busy times (429 Too Many Requests),
// which stopped builds and a release (issue #749). Maven Central itself is asked only for what the copy doesn't have.
// (pluginManagement is read before anything else in this file, so the address is written out in both places.)
pluginManagement {
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralByGoogle" }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralByGoogle" }
        mavenCentral()
    }
}

rootProject.name = "siansa"
include(":app")
// Siansa for Android TV (issue #860): an app of its own, built from the phone app's code plus its TV screens.
include(":tv")
