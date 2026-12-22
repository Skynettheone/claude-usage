plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.owner.claudeusage"
    compileSdk { version = release(libs.versions.target.sdk.get().toInt()) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "dev.owner.claudeusage"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.activity.compose)
    implementation(libs.camera.camera2)
    implementation(libs.camera.compose)
    implementation(libs.camera.lifecycle)
    implementation(libs.datastore)
    implementation(libs.ktor.okhttp)
    implementation(libs.work)
    implementation(libs.zxing)
    testImplementation(kotlin("test-junit"))
}
