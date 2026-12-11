plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "dev.rendid.raikirix"
    compileSdk = 35
    defaultConfig { applicationId = "dev.rendid.raikirix"; minSdk = 23; targetSdk = 28; versionCode = 1; versionName = "0.1.0" }
}
dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
