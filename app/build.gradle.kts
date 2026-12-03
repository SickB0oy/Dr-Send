plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Fournis par GitHub Actions (-PversionCode=… -PversionName=…). Valeurs locales sinon.
val appVersionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
val appVersionName = (findProperty("versionName") as String?) ?: "0.1-local"

// Adresse du version.json : la dernière release GitHub du dépôt qui compile.
val githubRepo: String? = System.getenv("GITHUB_REPOSITORY")
val updateUrl = (findProperty("updateUrl") as String?)
    ?: githubRepo?.let { "https://github.com/$it/releases/latest/download/version.json" }
    ?: "https://example.com/gardefou/version.json"

// Clé de signature, fournie par les secrets GitHub (voir README).
val signingStoreFile: String? = System.getenv("SIGNING_STORE_FILE")

android {
    namespace = "fr.gardefou"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.gardefou"
        minSdk = 28
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "UPDATE_URL", "\"$updateUrl\"")
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    androidResources {
        noCompress += "tflite"
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    signingConfigs {
        // Clé de test fixe : chaque APK de test peut remplacer le précédent sans désinstaller.
        getByName("debug") {
            storeFile = file("debug-test.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            if (signingStoreFile != null) {
                storeFile = file(signingStoreFile)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (signingStoreFile != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.annotation:annotation:1.9.1")
    // IA embarquée pour le filtre photos
    implementation("org.tensorflow:tensorflow-lite:2.16.1")
}
