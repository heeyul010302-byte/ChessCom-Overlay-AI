plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.heeyul010302byte.chesscomoverlay"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.heeyul010302byte.chesscomoverlay"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += "arm64-v8a" }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
}


// Keep the default app-debug.apk for existing CI workflows, and also emit
// the user-requested Korean APK filename alongside it.
tasks.configureEach {
    // AGP may register variant tasks lazily, after this build script is evaluated.
    // configureEach also applies this action when assembleDebug is registered later.
    if (name == "assembleDebug") {
        doLast {
            val builtApk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk").get().asFile
            if (builtApk.isFile) {
                builtApk.copyTo(builtApk.resolveSibling("Chess.com 체스 핵.apk"), overwrite = true)
                logger.lifecycle("Named APK: ${builtApk.resolveSibling("Chess.com 체스 핵.apk")}")
            } else {
                logger.warn("Debug APK was not found at ${builtApk.absolutePath}; named copy skipped.")
            }
        }
    }
}
