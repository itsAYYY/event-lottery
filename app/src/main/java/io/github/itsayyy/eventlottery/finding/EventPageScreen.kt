package io.github.itsayyy.eventlottery.finding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.card.FoilWord
import io.github.itsayyy.eventlottery.data.eventLink
import io.github.itsayyy.eventlottery.navigation.CoOrganizers
import io.github.itsayyy.eventlottery.navigation.Comments
import io.github.itsayyy.eventlottery.navigation.Draw
import io.github.itsayyy.eventlottery.navigation.EditEvent
import io.github.itsayyy.eventlottery.navigation.HandOver
import io.github.itsayyy.eventlottery.navigation.HowTheLotteryWorks
import io.github.itsayyy.eventlottery.navigation.InvitePeople
import io.github.itsayyy.eventlottery.navigation.JoinMap
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.People
import io.github.itsayyy.eventlottery.navigation.Result
import io.github.itsayyy.eventlottery.navigation.SendMessage
import io.github.itsayyy.eventlottery.navigation.TakeDown
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import io.github.itsayyy.eventlottery.organizing.InviteCodeViewModel
import io.github.itsayyy.eventlottery.organizing.codeSquares
import io.github.itsayyy.eventlottery.organizing.shareCode
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock
import kotlinx.coroutines.launch

/**
 * Connects the event page to its data, to the phone's permissions and to the other screens. [asksForCode] is whether
 * another screen sent its organizer here for the QR code.
 */
@Composable
fun EventPageScreen(
    eventId: String,
    navController: NavController,
    asksForCode: Boolean = false,
    onCodeShown: () -> Unit = {},
    arrival: Arrival = Arrival(),
) {
    val model: EventPageViewModel = viewModel(factory = EventPageViewModel.factory(eventId))
    val state by model.state.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    // Right after opening it, the list already knows enough to join.
    val event = (state.details as? Live.Here)?.value?.event ?: arrival.opened?.details?.event
    val context = LocalContext.current
    val firstJoin = remember { FirstJoin(context) }
    val resources = LocalResources.current
    val messages = LocalBottomMessages.current
    val scope = rememberCoroutineScope()
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    var isAskingToStop by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.action) {
        if (state.action == Action.StoppedHelping) {
            messages.show(resources.getString(R.string.run_stopped))
            navController.popBackStack()
        }
    }

    // Joining found something that has to be sorted out first.
    LaunchedEffect(state.action) {
        val missing = state.action.questionAfterwards(state.account) ?: return@LaunchedEffect
        question = missing
        model.dismissProblem()
    }

    EventPage(
        state = state,
        now = now,
        chooseSlam = { foil -> if (foil == FoilWord.InDraw && firstJoin.isNow()) Slam.Grand else Slam.Big },
        inviteCode = {
            val codes: InviteCodeViewModel = viewModel(factory = InviteCodeViewModel.factory(eventId))
            codes.code.collectAsStateWithLifecycle().value
        },
        asksForCode = asksForCode,
        onCodeShown = onCodeShown,
        arrival = arrival,
        taps = EventPageTaps(
            onBack = { navController.popBackStack() },
            onEdit = { navController.navigate(EditEvent(eventId)) },
            onHowItWorks = { navController.navigate(HowTheLotteryWorks(eventId)) },
            onComments = { navController.navigate(Comments(eventId)) },
            onRun = { tap ->
                when (tap) {
                    RunTap.ShareCode -> event?.let { scope.launch { context.shareCode(it.name, codeSquares(eventLink(eventId))) } }
                    RunTap.SeePeople -> navController.navigate(People(eventId))
                    RunTap.SendMessage -> navController.navigate(SendMessage(eventId))
                    RunTap.InvitePeople -> navController.navigate(InvitePeople(eventId))
                    RunTap.SeeMap -> navController.navigate(JoinMap(eventId))
                    RunTap.CoOrganizers -> navController.navigate(CoOrganizers(eventId))
                    RunTap.HandOver -> navController.navigate(HandOver(eventId))
                    RunTap.TakeDown -> navController.navigate(TakeDown(eventId))
                    RunTap.StopHelping -> isAskingToStop = true
                }
            },
            onButton = { tap ->
                when (tap) {
                    PageTap.Join -> when (val first = event?.let { questionBeforeJoining(it, state.account) }) {
                        null -> model.join()
                        else -> question = first
                    }
                    PageTap.Leave -> model.leave()
                    PageTap.Accept -> model.accept()
                    PageTap.Decline -> model.decline()
                    PageTap.UndoDecline -> model.undoDecline()
                    PageTap.SeePeople -> navController.navigate(People(eventId))
                    PageTap.DrawNames -> navController.navigate(Draw(eventId))
                    PageTap.TurnCard -> navController.navigate(Result(eventId))
                    PageTap.InvitePeople -> navController.navigate(InvitePeople(eventId))
                    PageTap.SeeWhatsOn -> navController.popBackStack(WhatsOn, inclusive = false)
                    PageTap.TryAgain -> model.tryAgain()
                    PageTap.AskFirst, PageTap.Cancel -> Unit // The page does these by itself.
                }
            },
        ),
    )

    JoinQuestions(
        question = question,
        onAsk = { question = it },
        organizer = event?.ownerName.orEmpty(),
        email = state.account?.email.orEmpty(),
        onJoinWithLocation = model::joinWithLocation,
        onSendConfirmation = model::sendConfirmation,
        onOpenProfile = { navController.navigate(MyProfile) },
    )
    if (isAskingToStop) {
        AskSheet(
            stopHelpingQuestion(),
            onYes = {
                isAskingToStop = false
                model.stopHelping()
            },
            onClose = { isAskingToStop = false },
        )
    }
}
