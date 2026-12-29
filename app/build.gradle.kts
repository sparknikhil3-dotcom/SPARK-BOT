plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nik.spark"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.nik.spark"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "3.1"
        ndk { abiFilters += "arm64-v8a" }
    }
    // One fixed key (from GitHub secrets) so new APKs install over the old one and keep your data
    val ks = file("spark-release.p12")
    signingConfigs {
        create("spark") {
            if (ks.exists()) {
                storeFile = ks
                storeType = "pkcs12"
                storePassword = System.getenv("SPARK_KEY_PASS") ?: ""
                keyAlias = "spark"
                keyPassword = System.getenv("SPARK_KEY_PASS") ?: ""
            }
        }
    }
    buildTypes {
        getByName("debug") { if (ks.exists()) signingConfig = signingConfigs.getByName("spark") }
        release { isMinifyEnabled = false }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        jniLibs {
            pickFirsts += "**/libc++_shared.so"
            useLegacyPackaging = true
        }
        resources { excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // Offline wake word + offline speech recognition
    implementation("com.alphacephei:vosk-android:0.3.47@aar")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    // Offline AI brain (runs a small LLM on the phone)
    implementation("com.google.mediapipe:tasks-genai:0.10.24")
    // Unpacking downloaded voice packs (.tar.bz2)
    implementation("org.apache.commons:commons-compress:1.26.2")
    // Offline human voices: sherpa-onnx native libs are added to jniLibs by the GitHub build
}
