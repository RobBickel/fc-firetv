plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.android); alias(libs.plugins.kotlin.compose) }

android {
    namespace = "com.firechannel.firetv"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.firechannel.firetv"
        minSdk = 28            // Fire OS 7 (Android 9) and Fire OS 8 (Android 11)
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    // One source of truth: the catalog fixture and the test stream come from fc-contracts.
    sourceSets["main"].assets.srcDir(rootDir.resolve("../fc-contracts/fixtures").path)
    sourceSets["androidTest"].assets.srcDir(rootDir.resolve("../fc-contracts/fixtures/streams").path)
    packaging { resources.excludes += "META-INF/{AL2.0,LGPL2.1}" }
}
kotlin { jvmToolchain(17) }

dependencies {
    implementation(libs.fc.player)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.tv.material)
    implementation(libs.activity.compose)
    implementation(libs.media3.ui)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    debugImplementation(libs.compose.ui.test.manifest)
}
