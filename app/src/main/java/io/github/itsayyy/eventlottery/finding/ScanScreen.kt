package io.github.itsayyy.eventlottery.finding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.ScanCode
import io.github.itsayyy.eventlottery.navigation.Search
import java.time.Instant

/** Connects scanning to the camera, to the phone's question about it and to the event's page. */
@Composable
fun ScanScreen(navController: NavController) {
    val model: ScanViewModel = viewModel(factory = ScanViewModel.Factory)
    val scanning by model.scanning.collectAsStateWithLifecycle()
    val cards = LocalOpenableCards.current
    val context = LocalContext.current
    var isAllowed by remember { mutableStateOf(context.mayUseCamera()) }
    var isRefused by rememberSaveable { mutableStateOf(false) }
    var hasProblem by remember { mutableStateOf(false) }
    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        isAllowed = it
        isRefused = !it
    }
    // They can also allow it in the phone's settings and come back.
    LifecycleResumeEffect(Unit) {
        isAllowed = context.mayUseCamera()
        onPauseOrDispose {}
    }

    ScanPage(
        camera = when {
            !isAllowed -> if (isRefused) CameraAccess.Refused else CameraAccess.NotAsked
            hasProblem -> CameraAccess.WillNotOpen
            else -> CameraAccess.Open
        },
        scanning = scanning,
        now = Instant.now(),
        taps = ScanTaps(
            onBack = { navController.popBackStack() },
            onAllow = { askPhone.launch(Manifest.permission.CAMERA) },
            onOpenSettings = { context.openAppSettings() },
            // Searching takes the place of scanning, so Back doesn't lead to a camera that doesn't work.
            onSearch = { navController.navigate(Search) { popUpTo<ScanCode> { inclusive = true } } },
            onScanAgain = model::lookAgain,
            // The same here. Otherwise the camera would still point at the code, and open it again right away.
            onOpen = {
                cards.open(it)
                navController.navigate(EventPage(it)) { popUpTo<ScanCode> { inclusive = true } }
            },
        ),
        picture = { modifier -> ScanCamera(model::saw, onProblem = { hasProblem = it }, modifier) },
    )
}

private fun Context.mayUseCamera() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
