// One app, in four modules: core (the server, sign-in, playback, view models and shared UI),
// tv (the TV interface), mobile (the phone and tablet one) and app (the APK, which picks one).
// This file only pins the plugin versions they use.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.roborazzi) apply false
}
