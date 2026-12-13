import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Connecteurs de sources (M3U + XMLTV, Xtream Codes, Jellyfin, Emby) : Kotlin pur, testable sur JVM.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    api(project(":core:model"))
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}

// Mémoire d'un téléviseur d'entrée de gamme : le test de charge (100 000 titres) doit passer avec 256 Mo.
tasks.test {
    maxHeapSize = "256m"
    testLogging { showStandardStreams = true }
}

// Mesure « comme sur la TV » : ./gradlew :core:sources:test -Pbench (interpréteur seul, comme une
// app fraîchement installée avant compilation par Android).
tasks.test {
    if (project.hasProperty("bench")) {
        jvmArgs("-Xint")
        systemProperty("aura.bench", "1")
        filter { includeTestsMatching("*CatalogBuildBench*") }
    }
}
