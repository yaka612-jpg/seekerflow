plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseKeystoreFile = file(
    System.getenv("SEEKERFLOW_KEYSTORE_PATH")
        ?: "/Users/charles/.gemini/antigravity/brain/9e5fa1fa-2341-4bed-a36e-014e1e5aaa77/scratch/seekerflow-release.jks"
)

android {
    namespace = "com.seekerflow.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.seekerflow.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"

        // Zero CoinGecko API keys in APK — all market requests route through backend proxy
        buildConfigField("String", "DEFAULT_API_BASE_URL", "\"https://seekerflow.onrender.com\"")
    }

    signingConfigs {
        create("release") {
            if (releaseKeystoreFile.exists()) {
                storeFile = releaseKeystoreFile
                storePassword = System.getenv("SEEKERFLOW_STORE_PASS") ?: "seekerflow2026"
                keyAlias = System.getenv("SEEKERFLOW_KEY_ALIAS") ?: "seekerflow"
                keyPassword = System.getenv("SEEKERFLOW_KEY_PASS") ?: "seekerflow2026"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseKeystoreFile.exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Official Solana Mobile Wallet Adapter 2.0 KTX client library
    implementation("com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.0.7")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
