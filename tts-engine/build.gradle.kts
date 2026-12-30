plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.ahilya.studio.ttsengine"
    compileSdk = 35

    defaultConfig {
        minSdk = 29
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }

    lint {
        disable += "NullSafeMutableLiveData"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":ai-engine"))
    implementation(project(":audio-processing"))
    implementation(project(":script-intelligence"))
    implementation(project(":voice-library"))
    implementation(project(":database"))
    implementation(project(":storage"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime.ktx)

    // Official Google AI Edge MediaPipe Audio Tasks (includes TextToSpeech for Kokoro-82M .litertlm)
    implementation(libs.mediapipe.tasks.audio)
    // Microsoft ONNX Runtime Android for Pocket TTS Hindi Zero-Shot Voice Cloning (106 MB int4 ONNX)
    implementation(libs.onnxruntime.android)

    testImplementation(libs.junit)
}
