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
import io.github.itsayyy.eventlottery.navigation.ScanCode
import io.github.itsayyy.eventlottery.navigation.Search
import java.time.Clock

/** Connects the events list to its data, to the questions before joining and to the other screens. */
@Composable
fun WhatsOnScreen(navController: NavController) {
    val model: WhatsOnViewModel = viewModel(factory = WhatsOnViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val context = LocalContext.current
    val firstJoin = remember { FirstJoin(context) }
    var joining by rememberSaveable { mutableStateOf<String?>(null) }
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    var leaving by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<Message?>(null) }

    val events = (state.events as? Live.Here)?.value.orEmpty()
    val join = { event: Event ->
        joining = event.id
        message = null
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
            message = Message(problem)
        }
        if (!state.action.isBusy && state.action != Action.None) {
            leaving = null
            model.dismissProblem()
        }
    }

    LaunchedEffect(leaving, events) {
        val left = events.find { it.event.id == leaving && !it.isInDraw }?.event ?: return@LaunchedEffect
        leaving = null
        message = Message(R.string.whats_on_left, R.string.button_undo) { join(left) }
    }

    Box(Modifier.fillMaxSize()) {
        WhatsOnPage(
            state = state,
            now = now,
            taps = WhatsOnTaps(
                onSearch = { navController.navigate(Search) },
                onScan = { navController.navigate(ScanCode) },
                onCreate = { navController.navigate(CreateEvent) },
                onOpen = { navController.navigate(EventPage(it)) },
                onJoin = join,
                onLeave = { event ->
                    leaving = event.id
                    model.leave(event.id)
                },
                onThrowAway = {
                    model.throwUnfinishedEventAway()
                    message = Message(R.string.unfinished_gone, R.string.button_undo, model::bringUnfinishedEventBack)
                },
                onTryAgain = model::tryAgain,
            ),
            posterFor = { eventId, sharpness ->
                remember(eventId, sharpness) { model.posters.of(eventId, sharpness) }.collectAsStateWithLifecycle().value
            },
            chooseSlam = { if (firstJoin.isNow()) Slam.Grand else Slam.Big },
        )
        MessageBar(
            message,
            onGone = { message = null },
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 106.dp),
        )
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
