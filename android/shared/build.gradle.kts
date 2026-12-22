plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

kotlin {
    // Runs the shared tests without an Android SDK or device.
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.ktor.core)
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
        // Draws the screens to images, to compare with the design boards.
        jvmTest.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.compose.ui.test)
        }
    }
}

compose.resources { packageOfResClass = "dev.owner.claudeusage.res" }

tasks.withType<Test>().configureEach {
    systemProperty("screens", layout.buildDirectory.dir("screens").get().asFile.path)
}
