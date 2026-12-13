pluginManagement {
    repositories {
        google()
        // Miroir officiel de Maven Central (Google Cloud Storage) : évite les limites de débit
        // par IP de Maven Central sur les gros artefacts (moteur natif Robolectric ~160 Mo).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Miroir officiel de Maven Central (Google Cloud Storage) : évite les limites de débit
        // par IP de Maven Central sur les gros artefacts (moteur natif Robolectric ~160 Mo).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "aura-tv"

include(":app")
include(":core:model")
include(":core:designsystem")
include(":core:sources")
