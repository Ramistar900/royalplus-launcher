pluginManagement {
    repositories {
        google()
        // Google-hosted Maven Central mirror reduces transient 429 throttling.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Keep the mirror ahead of Maven Central as a fallback source.
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") }
        mavenCentral()
    }
}

rootProject.name = "ROYALPlusLauncher"
include(":app")
include(":notification-addon")
include(":royal-adaptive-ui")
include(":royal-ui-sounds" )

include(":sinjar-tv-core")
project(":sinjar-tv-core").projectDir = file("sinjar-tv-core/sinjar-tv-core")
