@file:OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)

import com.android.build.api.dsl.LibraryExtension
import io.github.takahirom.roborazzi.RoborazziExtension

plugins {
    id("valence.android.library")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
}

extensions.configure<LibraryExtension> {
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

extensions.configure<RoborazziExtension> {
    separateOutputDirs.set(true)
}
