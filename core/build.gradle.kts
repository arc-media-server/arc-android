// Everything both interfaces share: the API client, models and session (data/), playback rules
// (playback/), Google TV's Continue watching row (watchnext/), the view models, the shared parts
// of the screens (menus' choices, labels, artwork, theme) and every string and picture (res/).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    // The app's own package, so R and the code's packages stay as they were before the split.
    namespace = "org.arcmediaserver.android"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Robolectric reaches into these on JDK 17 and later.
                it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED", "--add-opens=java.base/java.io=ALL-UNNAMED")
                it.maxHeapSize = "2g"
            }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // api: the tv and mobile modules build on the same libraries.
    api(libs.androidx.core.ktx)
    api(libs.androidx.activity.compose)
    api(libs.androidx.navigation.compose)
    api(libs.androidx.lifecycle.viewmodel.compose)
    api(libs.androidx.lifecycle.runtime.compose)

    api(platform(libs.compose.bom))
    api(libs.compose.ui)
    api(libs.compose.ui.graphics)
    api(libs.compose.foundation)
    api(libs.compose.ui.tooling.preview)
    // Arc's theme and a few shared pieces (cards, status messages) are drawn with Compose for TV's
    // text and surfaces; the phone wraps them in Material 3.
    api(libs.tv.material)
    // Material 3 for the phone and tablet: ArcMobileTheme maps Arc's colours onto it (ui/theme/Theme.kt).
    api(libs.compose.material3)

    api(libs.media3.exoplayer)
    api(libs.media3.exoplayer.hls)
    api(libs.media3.datasource.okhttp)
    api(libs.media3.ui)
    api(libs.ass.media)

    api(libs.okhttp)
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.coroutines.android)
    api(libs.coil.compose)
    api(libs.coil.network.okhttp)
    implementation(libs.tvprovider)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coil.test)
    testImplementation(project(":testing"))
    debugImplementation(libs.compose.ui.test.manifest)
}
