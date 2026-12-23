plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The release signing key. Both lines live in ~/.gradle/gradle.properties, outside the repo, so they can't be committed.
val keyFile = providers.gradleProperty("claudeUsageKeyFile").orNull
val keyPass = providers.gradleProperty("claudeUsageKeyPassword").orNull

// scripts/release.py changes this. The code Android compares follows from it: 1.2.3 is 10203.
val appVersion = "1.1.0"

android {
    namespace = "io.github.skynettheone.gauge"
    compileSdk { version = release(libs.versions.target.sdk.get().toInt()) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "io.github.skynettheone.gauge"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = appVersion.split('.').fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = appVersion
    }
    signingConfigs {
        if (keyFile != null && keyPass != null) {
            create("release") {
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
            // Without that key the APK is left unsigned, so one signed by mistake can't be published.
            // -PdebugSigned signs it with the debug key, to try on your own phone.
            signingConfig = signingConfigs.findByName("release")
                ?: if (providers.gradleProperty("debugSigned").isPresent) signingConfigs.getByName("debug") else null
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
