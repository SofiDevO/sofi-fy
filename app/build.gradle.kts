import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.aboutlibraries)
}

// Release signing from keystore.properties (gitignored, local only).
// If the file is missing the release build stays unsigned — never silently
// signed with the debug key.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.sofi.music"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sofi.music"
        minSdk = 29
        targetSdk = 35
        versionCode = 10067
        versionName = "1.2.46"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Actualizaciones in-app: URL del manifiesto JSON público. Vacío = desactivado.
        // Se configura cuando se defina el canal de distribución (ver discusión de updater).
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"\"")
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Known lint-tool crashes on Compose sources; see root build.gradle.kts.
    lint {
        disable += "SuspiciousModifierThen"
        disable += "AutoboxingStateCreation"
        disable += "MultipleAwaitPointerEventScopes"
        disable += "NullSafeMutableLiveData"
    }
}

dependencies {
    // Core modules
    implementation(project(":core:core-common"))
    implementation(libs.kotlinx.serialization.json)
    implementation(project(":core:core-model"))
    implementation(project(":core:core-network"))
    implementation(project(":core:core-database"))
    implementation(project(":core:core-datastore"))
    implementation(project(":core:core-providers"))
    implementation(project(":core:core-media"))
    implementation(project(":core:core-ui"))
    implementation(project(":core:core-designsystem"))

    // Feature modules
    implementation(project(":feature:feature-auth"))
    implementation(project(":feature:feature-home"))
    implementation(project(":feature:feature-library"))
    implementation(project(":feature:feature-player"))
    implementation(project(":feature:feature-jam"))
    implementation(project(":feature:feature-playlists"))
    implementation(project(":feature:feature-downloads"))
    implementation(project(":feature:feature-favorites"))
    implementation(project(":feature:feature-lyrics"))
    implementation(project(":feature:feature-share"))
    implementation(project(":feature:feature-settings"))
    implementation(project(":feature:feature-widget"))

    // Provider modules
    implementation(project(":provider:provider-api"))
    implementation(project(":provider:provider-navidrome"))
    implementation(project(":provider:provider-jellyfin"))
    implementation(project(":provider:provider-local"))

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.navigation)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    implementation(libs.haze)

    // Lifecycle
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    // Activity
    implementation(libs.activity.compose)

    // Hilt
    implementation(libs.hilt.android)
    implementation(libs.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Core KTX
    implementation(libs.core.ktx)

    // Media (PlaybackService lives in :app)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)

    // Debug
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
}
