plugins {
    alias(libs.plugins.android.application)
}

// Release-Signatur kommt aus der Umgebung (lokal oder GitHub-Actions-Secrets), nie aus dem Repo.
val keystorePath: String? = System.getenv("DUOVIEW_KEYSTORE_PATH")

android {
    namespace = "de.techkev.duoview"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.techkev.duoview"
        minSdk = 28
        targetSdk = 36
        versionCode = (System.getenv("DUOVIEW_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("DUOVIEW_VERSION_NAME") ?: "1.0.0"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("DUOVIEW_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("DUOVIEW_KEY_ALIAS")
                keyPassword = System.getenv("DUOVIEW_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.preference)

    testImplementation(libs.junit)
    testImplementation(libs.json)
}
