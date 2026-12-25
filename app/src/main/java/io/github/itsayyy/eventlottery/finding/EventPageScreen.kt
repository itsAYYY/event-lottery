package io.github.itsayyy.eventlottery.finding

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.EditEvent
import io.github.itsayyy.eventlottery.navigation.HowTheLotteryWorks
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.People
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import java.time.Clock

/** Connects the event page to its data, to the phone's permissions and to the other screens. */
@Composable
fun EventPageScreen(eventId: String, navController: NavController) {
    val model: EventPageViewModel = viewModel(factory = EventPageViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val context = LocalContext.current
    val firstJoin = remember { FirstJoin(context) }
    var question by rememberSaveable { mutableStateOf<Question?>(null) }

    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        if (isAllowed) model.joinWithLocation() else question = Question.LocationRefused
    }

    // Joining found something that has to be sorted out first.
    LaunchedEffect(state.action) {
        val missing = state.missing() ?: return@LaunchedEffect
        question = missing
        model.dismissProblem()
    }

    EventPage(
        state = state,
        now = now,
        chooseSlam = { foil -> if (foil == FoilWord.InDraw && firstJoin.isNow()) Slam.Grand else Slam.Big },
        taps = EventPageTaps(
            onBack = { navController.popBackStack() },
            onEdit = { navController.navigate(EditEvent(eventId)) },
            onHowItWorks = { navController.navigate(HowTheLotteryWorks) },
            onComments = { navController.navigate(Comments(eventId)) },
            onButton = { tap ->
                when (tap) {
                    PageTap.Join -> when (val first = state.firstQuestion()) {
                        null -> model.join()
                        else -> question = first
                    }
                    PageTap.Leave -> model.leave()
                    PageTap.Accept -> model.accept()
                    PageTap.Decline -> model.decline()
                    PageTap.UndoDecline -> model.undoDecline()
                    PageTap.SeePeople -> navController.navigate(People(eventId))
                    PageTap.SeeWhatsOn -> navController.popBackStack(WhatsOn, inclusive = false)
                    PageTap.TryAgain -> model.tryAgain()
                    PageTap.AskFirst, PageTap.Cancel -> Unit // The page does these by itself.
                }
            },
        ),
    )

    question?.let { asked ->
        val close = { question = null }
        QuestionSheet(
            question = asked,
            organizer = (state.details as? Live.Here)?.value?.event?.ownerName.orEmpty(),
            email = state.account?.email.orEmpty(),
            taps = QuestionTaps(
                onShareLocation = {
                    close()
                    if (context.maySeeLocation()) model.joinWithLocation() else askPhone.launch(LOCATION_PERMISSION)
                },
                onOpenSettings = {
                    close()
                    context.openAppSettings()
                },
                onFindAgain = {
                    close()
                    model.joinWithLocation()
                },
                onAccount = {
                    close()
                    navController.navigate(MyProfile)
                },
                onSendAgain = model::sendConfirmation,
                onProfile = {
                    close()
                    navController.navigate(MyProfile)
                },
                onClose = close,
            ),
        )
    }
}

/** What to ask before trying to join, or null when there's nothing in the way. */
internal fun EventPageState.firstQuestion(): Question? {
    val event = (details as? Live.Here)?.value?.event ?: return null
    return when {
        event.verifiedOnly && account?.isConfirmed != true -> accountQuestion()
        event.needsLocation -> Question.ShareLocation
        else -> null
    }
}

/** What joining turned out to need. */
internal fun EventPageState.missing(): Question? = when (val action = action) {
    Action.CouldNotFindPhone -> Question.CannotFindPhone
    is Action.CouldNotJoin -> when (action.why) {
        JoinResult.NeedsProfile -> Question.NeedsProfile
        JoinResult.NeedsLocation -> Question.ShareLocation
        JoinResult.NeedsVerifiedAccount -> accountQuestion()
        else -> null
    }
    else -> null
}

private fun EventPageState.accountQuestion() = if (account == null) Question.NeedsAccount else Question.ConfirmEmail

private fun Context.maySeeLocation() =
    ContextCompat.checkSelfPermission(this, LOCATION_PERMISSION) == PackageManager.PERMISSION_GRANTED

/** The app's own page in the phone's settings, where its permissions are. */
private fun Context.openAppSettings() =
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
