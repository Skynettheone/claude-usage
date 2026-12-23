package io.github.skynettheone.gauge.scan

import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation

/**
 * The back camera's picture. Reports the first QR code it sees, then stops looking. [torch] turns its light on.
 * [onFailed] is for a phone without that camera, or one that won't open it.
 */
@Composable
fun Viewfinder(torch: Boolean, onCode: (String) -> Unit, onFailed: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val report by rememberUpdatedState(onCode)
    val fail by rememberUpdatedState(onFailed)
    var request by remember { mutableStateOf<SurfaceRequest?>(null) }
    var camera by remember { mutableStateOf<Camera?>(null) }

    LaunchedEffect(camera, torch) { camera?.cameraControl?.enableTorch(torch) }

    LaunchedEffect(owner) {
        val provider = try {
            ProcessCameraProvider.awaitInstance(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@LaunchedEffect fail()
        }
        val preview = Preview.Builder().build().apply { setSurfaceProvider { request = it } }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        val worker = Executors.newSingleThreadExecutor()
        val decoder = QrDecoder()
        var found = false
        analysis.setAnalyzer(worker) { frame ->
            val code = frame.use { if (found) null else decoder.decode(it) }
            if (code != null) {
                found = true
                context.mainExecutor.execute { report(code) }
            }
        }
        try {
            camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fail()
        } finally {
            provider.unbind(preview, analysis)
            worker.shutdown()
        }
    }
    request?.let { CameraXViewfinder(it, Modifier.fillMaxSize()) }
}

private fun QrDecoder.decode(frame: ImageProxy): String? {
    val plane = frame.planes[0]
    val luma = ByteArray(plane.buffer.remaining()).also(plane.buffer::get)
    // The last row can come without its padding, which the decoder counts on.
    val full = plane.rowStride * frame.height
    return decode(if (luma.size < full) luma.copyOf(full) else luma, plane.rowStride, frame.width, frame.height)
}
