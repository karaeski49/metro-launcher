plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.metrolauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.metrolauncher"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.3"
    }

    signingConfigs {
        create("metro") {
            storeFile = rootProject.file("keystore/metro.jks")
            storePassword = "metro123"
            keyAlias = "metro"
            keyPassword = "metro123"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("metro")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("metro")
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
