package io.github.itsayyy.eventlottery.finding

import android.util.Size
import androidx.camera.compose.CameraXViewfinder
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.InitializationException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.viewfinder.core.ImplementationMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.util.concurrent.Executors
import kotlinx.coroutines.awaitCancellation

/**
 * What the phone's camera sees, for as long as this is on the screen. [onScan] gets what was in each picture, and
 * [onProblem] whether the camera can't be used, like while another app has it. It goes on by itself once it can.
 */
@Composable
fun ScanCamera(onScan: (Scan) -> Unit, onProblem: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val screen = LocalLifecycleOwner.current
    val scanned by rememberUpdatedState(onScan)
    val problem by rememberUpdatedState(onProblem)
    var surface by remember { mutableStateOf<SurfaceRequest?>(null) }

    LaunchedEffect(screen) {
        val mainThread = ContextCompat.getMainExecutor(context)
        // Reading a picture takes too long for the main thread. While one is being read, newer ones replace each other.
        val readingThread = Executors.newSingleThreadExecutor()
        val reader = CodeReader()
        val preview = Preview.Builder().build().apply { setSurfaceProvider { surface = it } }
        val pictures = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setResolutionSelector(sharpEnough)
            .build()
        pictures.setAnalyzer(readingThread) { picture ->
            val scan = picture.use { reader.read(it.brightness(), it.width, it.height, it.planes[0].rowStride) }
            mainThread.execute { scanned(scan) }
        }
        var cameras: ProcessCameraProvider? = null
        try {
            cameras = ProcessCameraProvider.awaitInstance(context)
            val camera = cameras.bindToLifecycle(screen, CameraSelector.DEFAULT_BACK_CAMERA, preview, pictures)
            camera.cameraInfo.cameraState.observe(screen) { problem(it.error != null) }
            awaitCancellation()
        } catch (_: InitializationException) {
            problem(true)
        } catch (_: IllegalArgumentException) {
            // How CameraX says that there's no camera on the back.
            problem(true)
        } finally {
            cameras?.unbind(preview, pictures)
            readingThread.shutdown()
        }
    }

    // Embedded, because the other way draws the camera over the window's round corners.
    surface?.let { CameraXViewfinder(it, modifier, ImplementationMode.EMBEDDED) }
}

/** The camera's usual 640 by 480 loses the small squares of a code that's further away. */
private val sharpEnough = ResolutionSelector.Builder()
    .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
    .build()

/** The first of the three parts of a picture has its light and dark. The other two are only colour. */
private fun ImageProxy.brightness(): ByteArray {
    val points = planes[0].buffer
    return ByteArray(points.remaining()).also { points.get(it) }
}
