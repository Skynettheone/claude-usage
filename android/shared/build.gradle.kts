plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

kotlin {
    // Runs the shared tests without an Android SDK or device.
    jvm()

    android {
        namespace = "io.github.skynettheone.gauge.shared"
        compileSdk { version = release(libs.versions.target.sdk.get().toInt()) { minorApiLevel = 2 } }
        minSdk = libs.versions.min.sdk.get().toInt()
        androidResources { enable = true }
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.ktor.core)
            implementation(libs.serialization.json)
            api(libs.datetime)
            api(libs.coroutines.core)
            api(libs.compose.foundation)
            implementation(libs.compose.resources)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.ktor.mock)
            implementation(libs.coroutines.test)
        }
        // Draws the screens to images, to look at without a phone.
        jvmTest.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.compose.ui.test)
        }
    }
}

compose.resources { packageOfResClass = "io.github.skynettheone.gauge.res" }

tasks.withType<Test>().configureEach {
    systemProperty("screens", layout.buildDirectory.dir("screens").get().asFile.path)
}
