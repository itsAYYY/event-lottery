package io.github.itsayyy.eventlottery.alerts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.finding.JoinQuestions
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Question
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.questionAfterwards
import io.github.itsayyy.eventlottery.finding.questionBeforeJoining
import io.github.itsayyy.eventlottery.navigation.Draw
import io.github.itsayyy.eventlottery.navigation.EventPage
import io.github.itsayyy.eventlottery.navigation.MyProfile
import io.github.itsayyy.eventlottery.navigation.Result
import io.github.itsayyy.eventlottery.navigation.SendMessage
import io.github.itsayyy.eventlottery.navigation.WhatsOn
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock
import kotlinx.coroutines.flow.first

/** Connects the list of alerts to its data, to the phone's permission and to the other screens. */
@Composable
fun AlertsScreen(navController: NavController) {
    val model: AlertsViewModel = viewModel(factory = AlertsViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val phone = rememberPhoneAlerts(onAnswer = { isAllowed ->
        model.tell(if (isAllowed) R.string.alerts_now_on else R.string.alerts_now_off)
    })
    val isOnHere = phone.areAllowed && state.profile?.wantsNotifications != false
    var showsSettings by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        model.arrive()
        onDispose { model.leave() }
    }

    // Both the phone and the person's own choice have to agree.
    fun turnOn() {
        if (state.profile?.wantsNotifications == false) model.setWantsNotifications(true)
        phone.ask()
    }

    fun turnOff() {
        // Without a profile there's nowhere to save the choice, so the phone has to do it.
        if (state.profile == null) phone.openSettings() else model.setWantsNotifications(false)
    }

    var joining by rememberSaveable { mutableStateOf<String?>(null) }
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    val joiningRow = (state.list as? Live.Here)?.value?.waiting?.find { it.key == joining }

    // Joining found something that has to be sorted out first.
    LaunchedEffect(state.doing.action) {
        val missing = state.doing.action.questionAfterwards(state.account) ?: return@LaunchedEffect
        question = missing
        model.dismissProblem()
    }

    AlertsPage(
        state = state,
        now = now,
        isOnHere = isOnHere,
        posterOf = model::poster,
        taps = AlertsTaps(
            onSettings = { showsSettings = true },
            onTurnOn = ::turnOn,
            onTryAgain = model::tryAgain,
            onWhatsOn = { navController.popBackStack(WhatsOn, inclusive = false) },
            onOpen = { row ->
                model.open(row)
                navController.navigate(if (row.news is News.ResultReady) Result(row.eventId) else EventPage(row.eventId))
            },
            onButton = { row, tap ->
                when (tap) {
                    RowTap.TurnCard -> {
                        model.open(row)
                        navController.navigate(Result(row.eventId))
                    }
                    RowTap.Answer -> {
                        model.open(row)
                        navController.navigate(EventPage(row.eventId))
                    }
                    RowTap.Join -> {
                        joining = row.key
                        when (val first = row.event?.let { questionBeforeJoining(it, state.account) }) {
                            null -> model.join(row)
                            else -> question = first
                        }
                    }
                    RowTap.SayNo -> model.sayNo(row)
                    RowTap.UndoNo -> model.undoNo(row)
                    RowTap.CoOrganize -> model.coOrganize(row)
                    RowTap.TakeOver -> model.takeOver(row)
                    RowTap.RefuseEvent -> model.refuseEvent(row)
                    RowTap.DrawNames -> navController.navigate(Draw(row.eventId))
                    RowTap.Write -> navController.navigate(SendMessage(row.eventId, row.news.messageTo?.name.orEmpty()))
                }
            },
            onRemove = model::remove,
            onUndoRemove = model::undoRemove,
        ),
    )

    JoinQuestions(
        question = question,
        onAsk = { question = it },
        organizer = joiningRow?.event?.ownerName.orEmpty(),
        email = state.account?.email.orEmpty(),
        onJoinWithLocation = { joiningRow?.let(model::joinWithLocation) },
        onSendConfirmation = model::sendConfirmation,
        onOpenProfile = { navController.navigate(MyProfile) },
    )

    state.doing.question?.let { asked ->
        AskSheet(
            ask = asked.words(),
            onYes = {
                when (asked) {
                    is AlertQuestion.LeaveDraw -> model.coOrganize(asked.row, agreedTo = asked.loss)
                    is AlertQuestion.RefuseEvent -> model.refuseEvent(asked.row, isSure = true)
                }
            },
            onClose = model::closeQuestion,
        )
    }

    if (showsSettings) {
        AlertSettingsSheet(
            isOn = isOnHere,
            onChange = { isOn ->
                if (isOn) {
                    // The phone may ask its own question now, so the sheet makes way for it.
                    showsSettings = false
                    turnOn()
                } else {
                    turnOff()
                }
            },
            onClose = { showsSettings = false },
        )
    }

    NoteAtBottom(state.doing.note, onUndo = model::undoRemove, onGone = model::forget)
}

/** Who a suggestion to write something is about. */
internal val News.messageTo: MessageTo?
    get() = when ((this as? News.Suggestion)?.nudge) {
        is Nudge.Tomorrow -> MessageTo.Accepted
        is Nudge.NotAnswered -> MessageTo.NotAnswered
        is Nudge.DrawNames, null -> null
    }

/** Passes a note on to the message at the bottom, and tells when it's gone. Undo is gone with it. */
@Composable
private fun NoteAtBottom(note: Note?, onUndo: () -> Unit, onGone: (Note) -> Unit) {
    val messages = LocalBottomMessages.current
    val undo = stringResource(R.string.button_undo)
    val text = when (note) {
        null -> ""
        is Note.Words -> stringResource(note.text)
        is Note.Removed -> stringResource(if (note.keys.size > 1) R.string.alerts_removed else R.string.alert_removed)
    }
    DisposableEffect(note) {
        when (note) {
            null -> Unit
            is Note.Words -> messages.show(text)
            is Note.Removed -> messages.show(text, undo, onUndo)
        }
        val shown = messages.current
        // Undo can't outlive the list, because what it brings back is gone by then.
        onDispose { if (note is Note.Removed && messages.current === shown) messages.hide() }
    }
    LaunchedEffect(note) {
        if (note == null) return@LaunchedEffect
        val shown = messages.current
        snapshotFlow { messages.current }.first { it !== shown }
        onGone(note)
    }
}
