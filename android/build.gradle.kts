plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose) apply false
}

// Keeps build output out of a synced folder such as OneDrive: -PbuildRoot=C:/somewhere
providers.gradleProperty("buildRoot").orNull?.let { root ->
    allprojects { layout.buildDirectory = file("$root/${project.name}") }
}
