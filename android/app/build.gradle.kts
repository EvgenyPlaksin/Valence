plugins {
    id("valence.android.application")
    id("valence.android.hilt")
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.lnight.valence"
    defaultConfig {
        applicationId = "com.lnight.valence"
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources {
            excludes +=
                setOf(
                    "libsignal_jni_*.dylib",
                    "libsignal_jni_*.so",
                    "libsignal_jni_testing_*.dylib",
                    "libsignal_jni_testing_*.so",
                    "signal_jni_*.dll",
                    "signal_jni_testing_*.dll",
                )
        }
        jniLibs {
            excludes += "**/libsignal_jni_testing.so"
        }
    }
}

dependencies {
    implementation(project(":core:crypto"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
