plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jakob.cover"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.jakob.cover"
        minSdk = 29
        targetSdk = 34
        versionCode = (project.findProperty("vCode") as String? ?: "1").toInt()
        versionName = "1.$versionCode"
    }

    signingConfigs {
        create("vynl") {
            storeFile = file("../vynl.keystore")
            storePassword = "vynl123"
            keyAlias = "vynl"
            keyPassword = "vynl123"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("vynl")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
}
