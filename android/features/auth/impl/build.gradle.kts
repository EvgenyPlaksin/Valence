plugins {
    id("valence.android.library")
    id("valence.android.hilt")
}

android {
    namespace = "com.lnight.valence.features.auth.impl"
}

dependencies {
    implementation(project(":features:auth:api"))
    implementation(project(":core:model"))
    implementation(project(":core:common"))
}
