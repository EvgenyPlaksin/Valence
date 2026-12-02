plugins {
    id("valence.android.library")
    id("valence.android.hilt")
}

android {
    namespace = "com.lnight.valence.core.network"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation("com.lnight.valence:protocol")
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver3)
    testImplementation(testFixtures("com.lnight.valence:protocol"))
}
