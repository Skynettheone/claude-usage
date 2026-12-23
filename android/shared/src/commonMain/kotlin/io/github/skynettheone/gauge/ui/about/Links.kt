package io.github.skynettheone.gauge.ui.about

import io.github.skynettheone.gauge.data.Updates

/** The pages the app can open in the browser. */
object Links {
    const val DEVELOPER = "https://github.com/Skynettheone"
    const val SOURCE = "https://github.com/Skynettheone/claude-usage"
    const val GUIDE = "$SOURCE#set-up"
    const val RELEASES = "$SOURCE/releases"
    const val ISSUES = "$SOURCE/issues"
    const val PRIVACY = "$SOURCE/blob/main/PRIVACY.md"
    const val CSWAP = "https://github.com/realiti4/claude-swap"

    /** The app itself, at the address every release has it. */
    fun apk(version: String) = "$RELEASES/download/v$version/${Updates.apkName(version)}"
}
