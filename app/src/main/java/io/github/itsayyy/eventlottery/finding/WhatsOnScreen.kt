package io.github.itsayyy.eventlottery.finding

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.navigation.CreateEvent
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.Result
import io.github.itsayyy.eventlottery.navigation.ScanCode
import io.github.itsayyy.eventlottery.navigation.Search
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import io.github.itsayyy.eventlottery.parts.BottomMessageArea
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock

/** Connects the events list to its data, to the questions before joining and to the other screens. */
@Composable
fun WhatsOnScreen(
    navController: NavController,
    model: WhatsOnViewModel = viewModel(factory = WhatsOnViewModel.Factory),
    flownOff: () -> Float = { 0f },
) {
    val state by model.state.collectAsStateWithLifecycle()
    val cards = LocalOpenableCards.current
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val context = LocalContext.current
    val resources = LocalResources.current
    val firstJoin = remember { FirstJoin(context) }
    var joining by rememberSaveable { mutableStateOf<String?>(null) }
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    var leaving by remember { mutableStateOf<String?>(null) }
    val messages = LocalBottomMessages.current

    val events = (state.events as? Live.Here)?.value.orEmpty()
    val join = { event: Event ->
        joining = event.id
        messages.hide()
        when (val first = questionBeforeJoining(event, state.account)) {
            null -> model.join(event.id)
            else -> question = first
        }
    }

    // The draft changes on the screen for creating an event, so look again after every visit there.
    LifecycleResumeEffect(Unit) {
        model.lookForUnfinishedEvent()
        onPauseOrDispose {}
    }

    LaunchedEffect(state.action) {
        val missing = state.action.questionAfterwards(state.account)
        val problem = state.action.problemInTheList()
        if (missing != null) {
            joining = state.actingOn
            question = missing
        } else if (problem != null) {
            messages.show(resources.getString(problem))
        }
        if (!state.action.isBusy && state.action != Action.None) {
            leaving = null
            model.dismissProblem()
        }
    }

    LaunchedEffect(leaving, events) {
        val left = events.find { it.event.id == leaving && !it.isInDraw }?.event ?: return@LaunchedEffect
        leaving = null
        messages.show(resources.getString(R.string.whats_on_left), resources.getString(R.string.button_undo)) {
            // The message is still there on another tab. What joining needs, or why it fails, only shows here.
            navController.popBackStack(WhatsOn, inclusive = false)
            model.join(left.id)
        }
    }

    Box(Modifier.fillMaxSize()) {
        WhatsOnPage(
            state = state,
            now = now,
            taps = WhatsOnTaps(
                onSearch = { navController.navigate(Search) },
                onScan = { navController.navigate(ScanCode) },
                onCreate = { navController.navigate(CreateEvent) },
                onOpen = {
                    cards.open(it)
                    navController.navigate(EventPage(it))
                },
                onTurnCard = { navController.navigate(Result(it)) },
                onJoin = join,
                onLeave = { event ->
                    leaving = event.id
                    model.leave(event.id)
                },
                onThrowAway = {
                    model.throwUnfinishedEventAway()
                    messages.show(
                        resources.getString(R.string.unfinished_gone),
                        resources.getString(R.string.button_undo),
                        model::bringUnfinishedEventBack,
                    )
                },
                onTryAgain = model::tryAgain,
            ),
            posterFor = { eventId, sharpness ->
                remember(eventId, sharpness) { model.posters.of(eventId, sharpness) }.collectAsStateWithLifecycle().value
            },
            chooseSlam = { if (firstJoin.isNow()) Slam.Grand else Slam.Big },
            flownOff = flownOff,
        )
        BottomMessageArea(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 86.dp))
    }

    JoinQuestions(
        question = question,
        onAsk = { question = it },
        organizer = events.find { it.event.id == joining }?.event?.ownerName.orEmpty(),
        email = state.account?.email.orEmpty(),
        onJoinWithLocation = { joining?.let(model::joinWithLocation) },
        onSendConfirmation = model::sendConfirmation,
        onOpenProfile = { navController.navigate(MyProfile) },
    )
}

/** What to say when something didn't work. Null when nothing is wrong, or when a question sorts it out. */
internal fun Action.problemInTheList(): Int? = when (this) {
    is Action.CouldNotJoin -> when (why) {
        JoinResult.Full -> R.string.whats_on_just_filled
        JoinResult.Closed, JoinResult.NotOpenYet -> R.string.whats_on_just_closed
        JoinResult.NoEvent -> R.string.whats_on_just_removed
        JoinResult.NeedsInvite -> R.string.problem_needs_invite
        JoinResult.NoConnection -> R.string.problem_no_connection
        JoinResult.NotAllowed, JoinResult.SomethingElse, JoinResult.OwnEvent -> R.string.problem_else
        JoinResult.Joined, JoinResult.AlreadyIn, JoinResult.NeedsProfile, JoinResult.NeedsLocation, JoinResult.NeedsVerifiedAccount -> null
    }
    is Action.CouldNotLeave -> when (why) {
        LeaveResult.AlreadyPicked -> R.string.whats_on_already_picked
        LeaveResult.NoConnection -> R.string.problem_no_connection
        LeaveResult.SomethingElse -> R.string.problem_else
        LeaveResult.Left -> null
    }
    else -> null
}
