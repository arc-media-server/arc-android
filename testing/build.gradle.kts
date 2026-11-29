// Test data shared by the modules' tests: the screenshot fixtures (a library of films and
// shows with stand-in artwork) and LiveLibrary, the README pictures' session with the shared
// screenshot library. Used only by tests; never part of the app.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "org.arcmediaserver.android.testing"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(libs.coil.test)
    // LiveLibrary: the README pictures' session with the shared screenshot library.
    implementation(libs.junit)
    implementation(libs.androidx.test.core)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui.test.junit4)
}
