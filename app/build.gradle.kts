// The one app people install: MainActivity picks the TV interface (tv) or the phone and tablet one
// (mobile) as it starts; both are built on core.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    // The installed app is still org.arcmediaserver.android (applicationId); core has that namespace.
    namespace = "org.arcmediaserver.android.app"
    // 37: the current Compose, Navigation, Coil, Core and OkHttp libraries need it to compile
    // against; the app still targets 36 (runtime behaviour) and runs from 26.
    compileSdk = 37

    defaultConfig {
        applicationId = "org.arcmediaserver.android"
        // Android 8.0: older Android TV sets and boxes (Mi Box S, Sony and Philips TVs from 2018,
        // first Chromecast with Google TV is 10) are still in use; 8.0 brings Display.Mode and
        // adaptive icons, which the app relies on, and Media3 and Compose support it.
        minSdk = 26
        targetSdk = 36
        // GitHub's Build workflow passes its run number (-ParcVersionCode=N), so each build
        // installs over the one before, and the version (-ParcVersionName=0.1.N, or a v* tag's);
        // local builds stay at 1 and the version below. Raise it when a release starts a new
        // minor or major: builds take its major.minor.
        versionCode = (project.findProperty("arcVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (project.findProperty("arcVersionName") as String?) ?: "0.1.0"
    }

    // Arc's own key, when one is provided (ARC_KEYSTORE_FILE plus its passwords and alias, from
    // the Build workflow's repository secrets): builds signed with it install over each other on
    // every machine. Without it, release builds use this machine's debug key, as before.
    val arcKeystore = System.getenv("ARC_KEYSTORE_FILE")?.let(::file)?.takeIf { it.isFile }
    signingConfigs {
        if (arcKeystore != null) {
            create("arc") {
                storeFile = arcKeystore
                storePassword = System.getenv("ARC_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ARC_KEY_ALIAS")
                keyPassword = System.getenv("ARC_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 shrinks and optimises the code: Compose is several times faster than in a
            // debug build, which matters on slow TV boxes (Chromecast with Google TV).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // No keys in git: Arc's key from the environment when there is one, else the debug key.
            signingConfig = signingConfigs.findByName("arc") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":tv"))
    implementation(project(":mobile"))
    debugImplementation(libs.compose.ui.tooling)
}
