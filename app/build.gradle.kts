plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Telegram API credentials are injected at build time - never committed.
// CI passes them from GitHub secrets; local builds can set them in gradle.properties or env.
val telegramApiId: Int =
    (findProperty("TG_ID") ?: System.getenv("TG_ID") ?: "0").toString().toIntOrNull() ?: 0
val telegramApiHash: String =
    (findProperty("TG_API_HASH") ?: System.getenv("TG_API_HASH") ?: "").toString().trim()

android {
    namespace = "com.sajjadhossan.superdrive"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sajjadhossan.superdrive"
        minSdk = 26
        targetSdk = 35
        versionCode = 39
        versionName = "0.39.0"

        buildConfigField("int", "TG_API_ID", telegramApiId.toString())
        buildConfigField("String", "TG_API_HASH", "\"$telegramApiHash\"")
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE_PATH")
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.getByName("release")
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
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("dev.g000sha256:tdl-coroutines:19.0.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
}
