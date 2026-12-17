plugins {
    id("valence.android.library")
    id("valence.android.hilt")
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.libsignal.android)
    implementation(libs.androidx.exifinterface)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    testImplementation(libs.libsignal.client)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.junit)
}

android {
    namespace = "com.lnight.valence.core.crypto"

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
    }
}
