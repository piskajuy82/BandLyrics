plugins {
    id("com.android.application") version "8.7.3"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}
android {
    namespace = "com.bandlyrics.app"
    compileSdk = 35
    buildToolsVersion = "35.0.0"
    defaultConfig {
        applicationId = "com.bandlyrics.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "2.0.5"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {

    implementation(files("libs/xms-wearable-lib_1.4_release.aar"))
    testImplementation("junit:junit:4.13.2")
}


