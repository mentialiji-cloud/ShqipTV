plugins { id("com.android.application") }
android {
    namespace = "com.shqiptv.lite"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.shqiptv.lite"
        minSdk = 23
        targetSdk = 32
        versionCode = 1
        versionName = "1.0-beta"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes { release { isMinifyEnabled = false } }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.9.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.2")
    implementation("androidx.media3:media3-exoplayer-dash:1.9.2")
    implementation("androidx.media3:media3-ui:1.9.2")
}
