package io.github.skynettheone.gauge.ui

import androidx.compose.runtime.Composable

/** What Android lets the app do right now. */
data class PhoneState(val canNotify: Boolean = true, val runsInBackground: Boolean = true)

/**
 * What only the phone itself can do. [scan] asks for the camera first; [viewfinder] shows it and reports a code.
 * [addWidget] is null when the home screen can't be asked for one. [browse] opens a link in the browser.
 */
class Phone(
    val version: String = "",
    val state: () -> PhoneState = { PhoneState() },
    val scan: () -> Unit = {},
    val viewfinder: @Composable (torch: Boolean, onCode: (String) -> Unit) -> Unit = { _, _ -> },
    val allowNotifications: () -> Unit = {},
    val allowBackground: () -> Unit = {},
    val testNotification: () -> Unit = {},
    val addWidget: (() -> Unit)? = null,
    val browse: (String) -> Unit = {},
)
