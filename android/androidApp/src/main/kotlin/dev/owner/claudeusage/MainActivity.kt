package dev.owner.claudeusage

import android.Manifest.permission.CAMERA
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import dev.owner.claudeusage.scan.Viewfinder
import dev.owner.claudeusage.ui.GaugeApp
import dev.owner.claudeusage.ui.GaugeModel
import dev.owner.claudeusage.ui.setup.PairingState

class MainActivity : ComponentActivity() {
    private val model get() = (application as GaugeApplication).model

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val pairing = model.pairing
            val place by model.place.collectAsState()
            val state by pairing.state.collectAsState()
            BackHandler(
                place == GaugeModel.Place.Setup && (state is PairingState.Scanning || state is PairingState.Manual),
                pairing::back,
            )
            val askForCamera = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
                if (allowed) pairing.scan() else pairing.cameraRefused()
            }
            GaugeApp(
                model,
                onScan = {
                    if (checkSelfPermission(CAMERA) == PERMISSION_GRANTED) pairing.scan() else askForCamera.launch(CAMERA)
                },
                viewfinder = { onCode -> Viewfinder(onCode) },
            )
        }
    }

    override fun onStart() {
        super.onStart()
        model.opened()
    }
}
