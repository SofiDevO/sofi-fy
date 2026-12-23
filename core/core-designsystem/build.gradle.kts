plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.sofi.music.core.designsystem"
    compileSdk = 35
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // `NullSafeMutableLiveData` and `SuspiciousModifierThen` crash
    // (NoClassDefFoundError) while analyzing the glass components: known
    // lifecycle/compose-lint tool bugs, not our code. `AutoboxingStateCreation`
    // fails to initialize with the Compose 1.8 lint artifact in the androidTest
    // analysis of this module (same class of tool bug).
    lint {
        disable += "NullSafeMutableLiveData"
        disable += "SuspiciousModifierThen"
        disable += "AutoboxingStateCreation"
        disable += "MultipleAwaitPointerEventScopes"
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.haze)
}
