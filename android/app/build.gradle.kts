import java.net.URI
import java.util.Base64

plugins {
    id("valence.android.application")
    id("valence.android.hilt")
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val configuredTrustRoot = providers.gradleProperty("valenceTrustRootPublicKey").orNull
val configuredApiBaseUrl =
    providers.gradleProperty("valenceApiBaseUrl").orNull
        ?: "http://10.0.2.2:8081/"
val configuredCertificatePins = providers.gradleProperty("valenceApiCertificatePins").orNull.orEmpty()
val validReleaseBaseUrl =
    configuredApiBaseUrl.startsWith("https://") &&
        runCatching { URI(configuredApiBaseUrl) }.getOrNull()?.host?.isNotBlank() == true
val validTrustRoot =
    configuredTrustRoot?.let { encoded ->
        try {
            val key = Base64.getDecoder().decode(encoded)
            key.size == 33 && key[0] == 5.toByte()
        } catch (failure: IllegalArgumentException) {
            false
        }
    } == true
val validateReleaseTrustRoot =
    tasks.register("validateReleaseTrustRoot") {
        doLast {
            if (!validTrustRoot) {
                throw GradleException(
                    "Set valenceTrustRootPublicKey to the Base64-encoded serialized Signal trust-root public key before building release variants.",
                )
            }
        }
    }
val validateReleaseApiConfiguration =
    tasks.register("validateReleaseApiConfiguration") {
        doLast {
            if (!validReleaseBaseUrl) {
                throw GradleException("Set valenceApiBaseUrl to a valid https:// URL before building release variants.")
            }
        }
    }

tasks.configureEach {
    if (
        name.contains("Release") &&
        name != validateReleaseTrustRoot.name &&
        name != validateReleaseApiConfiguration.name
    ) {
        dependsOn(validateReleaseTrustRoot)
        dependsOn(validateReleaseApiConfiguration)
    }
}

android {
    namespace = "com.lnight.valence"
    defaultConfig {
        applicationId = "com.lnight.valence"
        versionCode = 1
        versionName = "1.0.0"
        manifestPlaceholders["usesCleartextTraffic"] = "false"
        buildConfigField(
            "String",
            "TRUST_ROOT_PUBLIC_KEY_BASE64",
            "\"${configuredTrustRoot.orEmpty()}\"",
        )
        buildConfigField(
            "String",
            "API_BASE_URL",
            "\"${configuredApiBaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
        buildConfigField(
            "String",
            "API_CERTIFICATE_PINS",
            "\"${configuredCertificatePins.replace("\\", "\\\\").replace("\"", "\\\"")}\"",
        )
    }

    buildTypes {
        getByName("debug") {
            manifestPlaceholders["usesCleartextTraffic"] = "true"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        buildConfig = true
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
    implementation(project(":core:common"))
    implementation(project(":core:crypto"))
    implementation(project(":core:data"))
    implementation(project(":core:network"))
    implementation(project(":core:model"))
    implementation(project(":core:ui-theme"))
    implementation(project(":features:auth:api"))
    implementation(project(":features:auth:impl"))
    implementation(project(":features:chat-list:api"))
    implementation(project(":features:chat-list:impl"))
    implementation(project(":features:conversation:api"))
    implementation(project(":features:conversation:impl"))
    implementation(project(":features:settings:api"))
    implementation(project(":features:settings:impl"))
    implementation(project(":features:contacts:api"))
    implementation(project(":features:contacts:impl"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    ksp(libs.androidx.hilt.compiler)

    androidTestImplementation(project(":core:database"))
    androidTestImplementation(project(":core:model"))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.junit)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

val recordAnimationGifs = providers.gradleProperty("valence.animation.record").orElse("false")

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("valence.animation.record", recordAnimationGifs.get())
}
