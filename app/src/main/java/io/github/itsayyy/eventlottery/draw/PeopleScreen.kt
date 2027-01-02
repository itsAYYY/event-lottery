package io.github.itsayyy.eventlottery.draw

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.alerts.MessageTo
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.navigation.Draw
import io.github.itsayyy.eventlottery.navigation.JoinMap
import io.github.itsayyy.eventlottery.navigation.SendMessage
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Connects the lists of people to their data, to the phone's own window for saving files, and to the other screens. */
@Composable
fun PeopleScreen(eventId: String, navController: NavController) {
    val model: PeopleViewModel = viewModel(factory = PeopleViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val messages = LocalBottomMessages.current
    val scope = rememberCoroutineScope()
    val everything = (state.everything as? Live.Here)?.value

    LaunchedEffect(state.takingBack) {
        val done = state.takingBack ?: return@LaunchedEffect
        val name = done.entry.firstName(resources.getString(R.string.people_someone)).replaceFirstChar(Char::uppercase)
        val text = when (val result = done.result) {
            null -> return@LaunchedEffect
            CancelResult.Cancelled -> resources.getString(R.string.people_took_back, name)
            CancelResult.AlreadyAccepted -> resources.getString(R.string.people_just_accepted, name)
            is CancelResult.Failed ->
                resources.getString(if (result.why == Problem.NoConnection) R.string.problem_no_connection else R.string.problem_else)
        }
        messages.show(text)
        model.dismissResult()
    }

    val saveFile = rememberLauncherForActivityResult(CreateDocument(CSV)) { place ->
        // Null when they changed their mind.
        if (place == null) return@rememberLauncherForActivityResult
        val list = everything?.people?.enrolled.orEmpty().toCsv(ZoneId.systemDefault())
        scope.launch {
            if (context.write(list, place)) {
                messages.show(resources.getString(R.string.people_saved), resources.getString(R.string.people_share)) { context.shareFile(place) }
            } else {
                messages.show(resources.getString(R.string.people_not_saved))
            }
        }
    }

    PeoplePage(
        state,
        PeopleTaps(
            onBack = { navController.popBackStack() },
            onMessage = { tab -> navController.navigate(SendMessage(eventId, tab.messageTo.name)) },
            onMap = { navController.navigate(JoinMap(eventId)) },
            onDraw = { navController.navigate(Draw(eventId)) },
            onTakeBack = model::takeBack,
            onSaveFile = {
                try {
                    saveFile.launch(fileNameFor(resources.getString(R.string.people_file, everything?.event?.name.orEmpty())))
                } catch (_: ActivityNotFoundException) {
                    // A few phones come without a window for files.
                    messages.show(resources.getString(R.string.people_not_saved))
                }
            },
            onTryAgain = model::tryAgain,
        ),
    )
}

private val PeopleTab.messageTo: MessageTo
    get() = when (this) {
        PeopleTab.Waiting -> MessageTo.Waiting
        PeopleTab.Selected -> MessageTo.NotAnswered
        PeopleTab.Enrolled -> MessageTo.Accepted
        PeopleTab.Cancelled -> MessageTo.Cancelled
    }

private const val CSV = "text/csv"

/** An event can be called anything, but some characters can't be in a file's name. */
internal fun fileNameFor(name: String): String = name.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").replace(Regex(" +"), " ").trim()

/** False when the place they picked can't be written to, like a memory card that was taken out. */
private suspend fun Context.write(text: String, place: Uri): Boolean = withContext(Dispatchers.IO) {
    try {
        contentResolver.openOutputStream(place)?.use { it.write(text.toByteArray()) } != null
    } catch (_: IOException) {
        false
    }
}

private fun Context.shareFile(place: Uri) {
    val send = Intent(Intent.ACTION_SEND).setType(CSV).putExtra(Intent.EXTRA_STREAM, place).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(send, null))
}
