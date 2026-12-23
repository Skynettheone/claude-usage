package io.github.skynettheone.gauge

import android.Manifest.permission.CAMERA
import android.Manifest.permission.POST_NOTIFICATIONS
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.skynettheone.gauge.notify.Notifier
import io.github.skynettheone.gauge.scan.Viewfinder
import io.github.skynettheone.gauge.ui.GaugeApp
import io.github.skynettheone.gauge.ui.Phone
import io.github.skynettheone.gauge.ui.PhoneState
import io.github.skynettheone.gauge.ui.Place
import io.github.skynettheone.gauge.widget.GaugeWidgetReceiver

class MainActivity : ComponentActivity() {
    private val model get() = (application as GaugeApplication).model

    private var state by mutableStateOf(PhoneState())

    private val askForCamera = registerForActivityResult(RequestPermission()) { allowed ->
        if (allowed) model.pairing.scan() else model.pairing.cameraRefused()
    }
    private val askToNotify = registerForActivityResult(RequestPermission()) { allowed ->
        // Android stops asking after two refusals, so then only its own page can change it.
        if (!allowed && fromSettings && !shouldShowRequestPermissionRationale(POST_NOTIFICATIONS)) openNotificationSettings()
        fromSettings = false
        look()
    }
    private var fromSettings = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        look()
        if (savedInstanceState == null) openAsked(intent)
        val phone = Phone(
            version = (application as GaugeApplication).version,
            state = { state },
            scan = { if (checkSelfPermission(CAMERA) == PERMISSION_GRANTED) model.pairing.scan() else askForCamera.launch(CAMERA) },
            viewfinder = { torch, onCode -> Viewfinder(torch, onCode, model.pairing::cameraFailed) },
            allowNotifications = ::allowNotifications,
            allowBackground = ::askForBackground,
            addWidget = getSystemService(AppWidgetManager::class.java).takeIf { it.isRequestPinAppWidgetSupported }?.let { widgets ->
                { widgets.requestPinAppWidget(ComponentName(this, GaugeWidgetReceiver::class.java), null, null) }
            },
            testNotification = {
                if (state.canNotify) (application as GaugeApplication).notifier.test(model.cached.value?.snapshot)
                else allowNotifications()
            },
            browse = ::browse,
        )
        setContent {
            val places by model.places.collectAsState()
            val pairing by model.pairing.state.collectAsState()
            BackHandler(model.canGoBack(places, pairing), model::back)
            val paired = places.first() is Place.Main
            LaunchedEffect(paired) {
                // Asked once. After a refusal, the row in Settings asks again.
                if (paired && Build.VERSION.SDK_INT >= 33 && !state.canNotify && !shouldShowRequestPermissionRationale(POST_NOTIFICATIONS)) {
                    askToNotify.launch(POST_NOTIFICATIONS)
                }
            }
            GaugeApp(model, phone)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openAsked(intent)
    }

    override fun onStart() {
        super.onStart()
        model.opened()
    }

    override fun onResume() {
        super.onResume()
        // Either can change on Android's own pages while the app is behind them.
        look()
    }

    private fun look() {
        state = PhoneState(
            canNotify = getSystemService(NotificationManager::class.java).areNotificationsEnabled(),
            runsInBackground = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName),
        )
    }

    private fun openAsked(intent: Intent) {
        val widget = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE) {
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget))
        }
        val alias = intent.getStringExtra(Notifier.ALIAS)
        when {
            intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE || intent.getBooleanExtra(WIDGET_SETTINGS, false) -> model.show(Place.Widgets)
            intent.getBooleanExtra(Notifier.UPDATE, false) -> model.show(Place.About)
            !alias.isNullOrEmpty() -> model.show(Place.Account(alias))
        }
    }

    private fun allowNotifications() {
        fromSettings = true
        if (Build.VERSION.SDK_INT >= 33) askToNotify.launch(POST_NOTIFICATIONS) else openNotificationSettings()
    }

    private fun openNotificationSettings() =
        startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))

    private fun browse(link: String) = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
    } catch (_: ActivityNotFoundException) {
        model.say("No browser to open this with")
    }

    // The Play Store restricts this question. The app is installed from its APK, and refreshing in the background is its purpose.
    @SuppressLint("BatteryLife")
    private fun askForBackground() =
        startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))

    companion object {
        const val WIDGET_SETTINGS = "widget settings"
    }
}
