plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The owner's signing key. Both lines live in ~/.gradle/gradle.properties, outside the repo, so they can't be committed.
val keyFile = providers.gradleProperty("claudeUsageKeyFile").orNull
val keyPass = providers.gradleProperty("claudeUsageKeyPassword").orNull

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
    signingConfigs {
        if (keyFile != null && keyPass != null) {
            create("owner") {
                storeFile = file(keyFile)
                storePassword = keyPass
                keyAlias = "claude-usage"
                keyPassword = keyPass
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the owner's key, the debug key still gives an app that installs.
            signingConfig = signingConfigs.findByName("owner") ?: signingConfigs.getByName("debug")
        }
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
    implementation(libs.glance.appwidget)
    implementation(libs.ktor.okhttp)
    implementation(libs.work)
    implementation(libs.zxing)
    testImplementation(kotlin("test-junit"))
}
