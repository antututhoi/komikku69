pluginManagement {
    repositories {
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") } // test copy: Maven Central mirror (runner gets 429 from Central)
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("https://maven-central.storage-download.googleapis.com/maven2/") } // test copy: Maven Central mirror (runner gets 429 from Central)
        google()
        mavenCentral()
    }
}
rootProject.name = "69-Aquarium"
include(":app")
