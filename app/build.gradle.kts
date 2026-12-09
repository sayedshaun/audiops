plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release version: set by the release workflow from the Git tag (v1.2.3 -> 1.2.3), with a
// monotonically increasing version code. Local builds use the defaults below.
val audiopsVersion: String = providers.gradleProperty("audiopsVersion").getOrElse("0.1.1")
val audiopsVersionCode: Int = providers.gradleProperty("audiopsVersionCode").map(String::toInt).getOrElse(1)

// Optional release signing. Set all four variables to sign release builds; otherwise
// the release variant is produced unsigned.
// Per-ABI APKs (about 40 MB each instead of one ~150 MB APK with every ABI) plus a universal
// APK. Enabled by the release workflow with -PaudiopsSplitApks=true; normal builds keep one APK.
val splitApks: Boolean = providers.gradleProperty("audiopsSplitApks").map(String::toBoolean).getOrElse(false)

val releaseKeystore: String? = System.getenv("AUDIOPS_KEYSTORE")?.takeIf { it.isNotBlank() } // CI passes "" when unset

android {
    namespace = "com.audiops.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.audiops.app"
        minSdk = 26
        targetSdk = 36
        versionCode = audiopsVersionCode
        versionName = audiopsVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        providers.gradleProperty("audiopsAbi").orNull?.let { abi ->
            ndk { abiFilters += abi }
        }
    }

    if (splitApks) {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
                isUniversalApk = true
            }
        }
    }

    if (releaseKeystore != null) {
        signingConfigs.create("release") {
            storeFile = file(releaseKeystore)
            storePassword = System.getenv("AUDIOPS_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("AUDIOPS_KEY_ALIAS")
            keyPassword = System.getenv("AUDIOPS_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseKeystore != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        // sherpa-onnx and onnxruntime-android both ship libonnxruntime.so; sherpa's 1.28.2 serves both. The Java bridge
        // (libonnxruntime4j_jni.so) is the copy in src/main/jniLibs, patched to ask for that library's symbol version
        // (see tools/patch_onnxruntime_jni.py); the project's own jniLibs come before the dependency's.
        jniLibs.pickFirsts += listOf("**/libonnxruntime.so", "**/libonnxruntime4j_jni.so")
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(files("libs/sherpa-onnx-1.13.8.aar"))
    implementation("com.google.ai.edge.litert:litert:2.3.0")
    // Music separation (SCNet). 1.28.x matches the ONNX Runtime 1.28.2 bundled in the sherpa-onnx AAR, which supplies the native library (see packaging).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")
    // Text to speech with PocketTTS (MediaPipe TextToSpeech task, self-contained JNI library).
    implementation("com.google.mediapipe:tasks-audio:1.2.3")

    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    // Playback with a media notification and lock screen controls (PlaybackService).
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    // Material 3 comes from :shared (CMP material3 1.12.0-alpha03 -> Jetpack 1.5.0-alpha22). Do not pin
    // a different Jetpack Material 3 here: shared code is compiled against that exact API, and the
    // Expressive APIs still change between pre-releases (a mismatch fails at runtime).
    implementation("androidx.datastore:datastore-preferences-core:1.3.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
