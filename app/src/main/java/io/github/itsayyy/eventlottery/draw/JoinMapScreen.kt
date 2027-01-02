package io.github.itsayyy.eventlottery.draw

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.maps.android.compose.ComposeMapColorScheme
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Entry
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.navigation.EditEvent
import kotlin.math.roundToInt

/** Connects the map to its data, to Google Maps and to the other screens. */
@Composable
fun JoinMapScreen(eventId: String, navController: NavController) {
    val model: JoinMapViewModel = viewModel(factory = JoinMapViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val hasKey = remember { context.hasMapsKey() }
    JoinMapPage(
        state,
        JoinMapTaps(
            onBack = { navController.popBackStack() },
            onEdit = { navController.navigate(EditEvent(eventId)) },
            onTryAgain = model::tryAgain,
        ),
        map = if (hasKey) { people, chosen, onChoose -> PeopleOnGoogleMaps(people, chosen, onChoose) } else null,
    )
}

/** Google Maps stays grey without a key, so the page has to know before it tries. */
internal fun Context.hasMapsKey(): Boolean =
    !packageManager.getApplicationInfo(packageName, PackageManager.GET_META_DATA).metaData?.getString("com.google.android.geo.API_KEY").isNullOrBlank()

@Composable
private fun PeopleOnGoogleMaps(people: List<Entry>, chosen: List<Entry>, onChoose: (List<Entry>) -> Unit) = BoxWithConstraints {
    val camera = rememberCameraPositionState()
    var isLoaded by remember { mutableStateOf(false) }
    // Only once. After that it stays where the organizer moved it, also when someone else joins.
    var hasFoundEveryone by rememberSaveable { mutableStateOf(false) }
    // Room for the spades around the outside. Google Maps crashes when the edges leave no room for the map itself.
    val edge = with(LocalDensity.current) { minOf(JOIN_PIN, maxWidth / 4, maxHeight / 4).roundToPx() }
    LaunchedEffect(isLoaded) {
        if (!isLoaded || hasFoundEveryone) return@LaunchedEffect
        camera.move(CameraUpdateFactory.newLatLngBounds(boundsOf(people), edge))
        // People in the same street would otherwise fill the whole map with one corner.
        if (camera.position.zoom > CLOSEST) camera.move(CameraUpdateFactory.zoomTo(CLOSEST))
        hasFoundEveryone = true
    }
    // In half steps, so the groups don't change with every little move.
    val zoom by remember { derivedStateOf { (camera.position.zoom * 2).roundToInt() / 2f } }
    val groups = remember(people, zoom) { groupsOf(people, zoom) }

    GoogleMap(
        Modifier.fillMaxSize(),
        cameraPositionState = camera,
        uiSettings = MapUiSettings(mapToolbarEnabled = false, tiltGesturesEnabled = false, rotationGesturesEnabled = false),
        mapColorScheme = if (isSystemInDarkTheme()) ComposeMapColorScheme.DARK else ComposeMapColorScheme.LIGHT,
        onMapLoaded = { isLoaded = true },
        onMapClick = { onChoose(emptyList()) },
    ) {
        groups.forEach { group ->
            key(group.people.map { it.userId }) {
                val isChosen = group.people.first() in chosen
                val count = group.people.size
                MarkerComposable(
                    keys = arrayOf<Any>(count, isChosen),
                    state = rememberUpdatedMarkerState(LatLng(group.latitude, group.longitude)),
                    contentDescription = if (count == 1) nameOf(group.people.single()) else stringResource(R.string.map_together, numberText(count)),
                    // The bottom of the spade is where they were.
                    anchor = Offset(0.5f, 0.5f + spadeSize(count, isChosen) / JOIN_PIN / 2),
                    zIndex = if (isChosen) 1f else 0f,
                    onClick = {
                        onChoose(group.people)
                        true
                    },
                ) {
                    JoinPin(count, isChosen)
                }
            }
        }
    }
}

private fun boundsOf(people: List<Entry>): LatLngBounds =
    LatLngBounds.builder().apply { people.forEach { entry -> entry.location?.let { include(LatLng(it.latitude, it.longitude)) } } }.build()

/** About a neighbourhood. The location is only rough, so closer wouldn't say any more. */
private const val CLOSEST = 14f
