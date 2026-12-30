package io.github.itsayyy.eventlottery.profile

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.finding.EventRepository
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.minutes
import io.github.itsayyy.eventlottery.finding.numberText
import io.github.itsayyy.eventlottery.organizing.HandOverPage
import io.github.itsayyy.eventlottery.organizing.HandOverStage
import io.github.itsayyy.eventlottery.organizing.HandOverState
import io.github.itsayyy.eventlottery.organizing.HandOverTaps
import io.github.itsayyy.eventlottery.organizing.HandoverRepository
import io.github.itsayyy.eventlottery.organizing.firstName
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import java.time.Clock
import java.time.Instant

/** Connects deleting a profile to the database, and to Google's window for someone without a password. */
@Composable
fun DeleteProfileScreen(navController: NavController, model: DeleteProfileViewModel = viewModel(factory = DeleteProfileViewModel.Factory)) {
    val signIn by model.account.collectAsStateWithLifecycle()
    val messages = LocalBottomMessages.current
    val app = LocalContext.current.dependencies
    val resources = LocalResources.current
    val clock = remember { Clock.systemUTC() }
    val now by remember { clock.minutes() }.collectAsStateWithLifecycle(clock.instant())
    val events = remember { EventRepository(app.database) }
    val words = remember(resources) { WordsFor(resources) }
    val state = model.state

    LaunchedEffect(state.isGone) {
        if (!state.isGone) return@LaunchedEffect
        messages.show(resources.getString(R.string.deleted))
        navController.popBackStack()
    }

    val stage = model.stage(now)
    if (stage != null) {
        BackHandler { model.stopPicking() }
        PickPeople(stage, state.picking?.own?.event, now, model)
        return
    }

    // The phone gets a new ID when it's done, and the page shouldn't change while it closes.
    val me = remember { (signIn as? SignIn.Done) }
    BackHandler(enabled = state.isBusy) {}
    DeleteProfilePage(
        state = state,
        me = me?.userId.orEmpty(),
        account = me?.account,
        now = now,
        posterOf = { eventId -> remember(eventId) { events.poster(eventId) }.collectAsStateWithLifecycle(Live.Loading).value },
        taps = DeletingTaps(
            onBack = { if (!state.isBusy) navController.popBackStack() },
            onHandOver = model::handOver,
            onTakeDown = { model.takeDown(it.event.id) },
            onPassword = model::typePassword,
            onDelete = { if (!model.askToDelete()) messages.show(resources.getString(R.string.delete_choose_first)) },
            onTryAgain = model::load,
        ),
    )

    val pickGoogle = rememberGooglePicker(messages) { idToken -> model.deleteIt(words, idToken) }
    if (state.isAsking) {
        AskSheet(
            deleteQuestion(),
            onYes = {
                if (me?.account?.hasPassword == false) {
                    model.keepProfile()
                    pickGoogle()
                } else {
                    model.deleteIt(words)
                }
            },
            onClose = model::keepProfile,
        )
    }
}

/** The page for handing over an event. Here nobody is asked until the profile is really deleted. */
@Composable
private fun PickPeople(stage: HandOverStage, event: Event?, now: Instant, model: DeleteProfileViewModel) {
    val messages = LocalBottomMessages.current
    val resources = LocalResources.current
    HandOverPage(
        state = HandOverState(stage, event),
        now = now,
        taps = HandOverTaps(
            onBack = model::stopPicking,
            onChoose = { person ->
                if (!model.pick(person)) {
                    val hasThree = (stage as? HandOverStage.Choosing)?.chosen?.size == HandoverRepository.MOST_PEOPLE
                    messages.show(resources.getString(if (hasThree) R.string.hand_over_three else R.string.hand_over_no_time_for_more))
                }
            },
            onHours = model::setHours,
            onAsk = {
                val first = (stage as? HandOverStage.Choosing)?.chosen?.firstOrNull()
                model.keepPicks()
                if (first != null) {
                    val name = firstName(first.name)
                    val nameless = resources.getString(R.string.delete_asked_later_no_name)
                    messages.show(if (name.isEmpty()) nameless else resources.getString(R.string.delete_asked_later, name))
                }
            },
            onStopAsking = {},
            onChooseAgain = {},
            onStopHelping = {},
            onAddCoOrganizer = {},
            onTryAgain = {},
        ),
    )
}

/** What the alerts say. */
private class WordsFor(private val resources: Resources) : HandoverWords {
    override fun takeDown(event: Event): String = resources.getString(R.string.take_down_alert, event.name)

    override fun ask(event: Event, hoursEach: Int): String {
        val isDays = hoursEach % 24 == 0
        val amount = if (isDays) hoursEach / 24 else hoursEach
        val time = resources.getQuantityString(if (isDays) R.plurals.days else R.plurals.hours, amount, numberText(amount))
        return resources.getString(R.string.hand_over_ask, event.ownerName, event.name, time)
    }

    override fun refused(event: Event): String = resources.getString(R.string.delete_refused_alert, event.name)
}
