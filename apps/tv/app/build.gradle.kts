import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "com.aura.tv"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.aura.tv"
        minSdk = 26
        targetSdk = 36
        // Surchargés par la CI de publication (-Paura.versionCode / -Paura.versionName, déduits du tag).
        versionCode = providers.gradleProperty("aura.versionCode").orNull?.toInt() ?: 200
        versionName = providers.gradleProperty("aura.versionName").orNull ?: "0.2.0"
    }

    // « demo » : catalogue de démonstration clairement identifié (développement uniquement).
    // « prod »  : aucun contenu fictif ; le catalogue viendra des sources de l'utilisateur (étape 3).
    // Mises à jour : dossier public HTTPS contenant update.json (prod) / update-demo.json (demo) et l'APK,
    // ex. https://github.com/<compte>/aura-releases/releases/latest/download — propriété « aura.updateBase ».
    val updateBase = providers.gradleProperty("aura.updateBase").orNull.orEmpty().trimEnd('/')
    fun updateUrl(file: String) = if (updateBase.isEmpty()) "\"\"" else "\"$updateBase/$file\""

    flavorDimensions += "content"
    productFlavors {
        create("demo") {
            dimension = "content"
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            buildConfigField("String", "UPDATE_MANIFEST_URL", updateUrl("update-demo.json"))
        }
        create("prod") {
            dimension = "content"
            buildConfigField("String", "UPDATE_MANIFEST_URL", updateUrl("update.json"))
        }
    }

    // Clé de publication : variables d'environnement (CI) ou fichier keystore.properties local,
    // tous deux hors dépôt Git. Sans clé, l'APK release est signé avec la clé de débogage
    // (installable pour tester, mais pas publiable) et un avertissement est affiché.
    val keystoreProps = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    fun signingValue(env: String, prop: String): String? =
        System.getenv(env)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(prop)?.takeIf { it.isNotBlank() }
    val releaseStore = signingValue("AURA_KEYSTORE_FILE", "storeFile")
    val hasReleaseKey = releaseStore != null && file(releaseStore).exists()

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(releaseStore!!)
                storePassword = signingValue("AURA_KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("AURA_KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("AURA_KEY_PASSWORD", "keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("AURA : aucune clé de publication (AURA_KEYSTORE_FILE ou keystore.properties) — APK release signé avec la clé de débogage, non publiable.")
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:sources"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.coil.network.okhttp)
    implementation(libs.okhttp)
    implementation(libs.media3.ui.compose)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    debugImplementation(libs.compose.ui.test.manifest)
}
