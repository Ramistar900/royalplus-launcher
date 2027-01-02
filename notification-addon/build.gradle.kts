plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signingKeystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
val signingStorePassword = System.getenv("SIGNING_STORE_PASSWORD")
val signingKeyAlias = System.getenv("SIGNING_KEY_ALIAS")
val signingKeyPassword = System.getenv("SIGNING_KEY_PASSWORD")
val releaseSigningAvailable = listOf(signingKeystorePath, signingStorePassword, signingKeyAlias, signingKeyPassword)
    .all { !it.isNullOrBlank() }

android {
    namespace = "com.royalplus.notificationaddon"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.royalplus.notificationaddon"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "LAUNCHER_PACKAGE", "\"com.royalplus.launcher\"")
    }

    signingConfigs {
        create("release") {
            if (releaseSigningAvailable) {
                storeFile = file(signingKeystorePath!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            applicationIdSuffix = ".debug"
            buildConfigField("String", "LAUNCHER_PACKAGE", "\"com.royalplus.launcher.debug\"")
        }
        getByName("release") {
            if (releaseSigningAvailable) {
                signingConfig = signingConfigs.getByName("release")
            } else {
                signingConfig = signingConfigs.getByName("debug")
                applicationIdSuffix = ".test"
                buildConfigField("String", "LAUNCHER_PACKAGE", "\"com.royalplus.launcher.test\"")
            }
        }
    }

    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
