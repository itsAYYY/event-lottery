package io.github.itsayyy.eventlottery.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.alerts.rememberPhoneAlerts
import io.github.itsayyy.eventlottery.finding.ButtonLook
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.navigation.Admin
import io.github.itsayyy.eventlottery.navigation.ChangeEmail
import io.github.itsayyy.eventlottery.navigation.CreateAccount
import io.github.itsayyy.eventlottery.navigation.DeleteProfile
import io.github.itsayyy.eventlottery.navigation.HowTheLotteryWorks
import io.github.itsayyy.eventlottery.navigation.LogIn
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.AskSheet
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import kotlinx.coroutines.launch

/** Connects the profile to its data and to the other screens. */
@Composable
fun ProfileScreen(navController: NavController) {
    val model: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    val messages = LocalBottomMessages.current
    val resources = LocalResources.current
    val account = LocalContext.current.dependencies.account
    val phoneAlerts = rememberPhoneAlerts { isAllowed ->
        messages.show(resources.getString(if (isAllowed) R.string.alerts_on else R.string.alerts_refused))
    }
    val scope = rememberCoroutineScope()
    var isLeaving by rememberSaveable { mutableStateOf(false) }

    WhenSaved(model) {}

    val wantsAlerts = (state.profile as? Live.Here)?.value?.wantsNotifications == true
    ProfilePage(
        state = state,
        form = model.form,
        getsAlerts = wantsAlerts && phoneAlerts.areAllowed,
        taps = ProfileTaps(
            onChange = model::change,
            onLeaveField = model::leave,
            onSave = model::save,
            onTryAgain = model::tryAgain,
            onLogIn = { navController.navigate(LogIn(state.saved.email)) },
            onCreateAccount = { navController.navigate(CreateAccount(state.saved.email)) },
            onSendAgain = {
                scope.launch {
                    messages.show(resources.getString(account.sendConfirmation().sendingText, state.account?.email.orEmpty()))
                }
            },
            onChangeEmail = { navController.navigate(ChangeEmail) },
            onLogOut = { isLeaving = true },
            onAlerts = { wants ->
                model.setWantsAlerts(wants)
                if (wants && !phoneAlerts.areAllowed) phoneAlerts.ask()
            },
            onHowItWorks = { navController.navigate(HowTheLotteryWorks()) },
            onAdmin = { navController.navigate(Admin) },
            onDelete = { navController.navigate(DeleteProfile) },
        ),
    )

    if (isLeaving) {
        AskSheet(
            logOutQuestion(isConfirmed = state.account?.isConfirmed == true),
            onYes = {
                isLeaving = false
                scope.launch {
                    account.logOut()
                    messages.show(resources.getString(R.string.logged_out))
                }
            },
            onClose = { isLeaving = false },
        )
    }
}

/** For someone who tapped Join or Create event without a name. Goes back to that once it's saved. */
@Composable
fun AddNameScreen(navController: NavController) {
    val model: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory)
    val state by model.state.collectAsStateWithLifecycle()
    WhenSaved(model) {
        navController.previousBackStackEntry?.savedStateHandle?.set(NAME_ADDED, true)
        navController.popBackStack()
    }
    AddNamePage(state, model.form, { navController.popBackStack() }, ProfileTaps(model::change, model::leave, model::save, model::tryAgain))
}

/** Set on the screen that opened `AddName` once there's a name, so it can go on with what the person tapped. */
const val NAME_ADDED = "name-added"

@Composable
private fun WhenSaved(model: ProfileViewModel, then: () -> Unit) {
    val messages = LocalBottomMessages.current
    val saved = stringResource(R.string.profile_saved)
    LaunchedEffect(model.form.saving) {
        if (model.form.saving != ProfileSaving.Saved) return@LaunchedEffect
        model.savedSeen()
        messages.show(saved)
        then()
    }
}

/** Someone who never confirmed their email can't get back in, so they hear that first. */
@Composable
internal fun logOutQuestion(isConfirmed: Boolean) = if (isConfirmed) {
    Ask(
        title = stringResource(R.string.log_out_title),
        details = stringResource(R.string.log_out_details),
        yes = stringResource(R.string.log_out),
        no = stringResource(R.string.log_out_stay),
    )
} else {
    Ask(
        title = stringResource(R.string.log_out_lost_title),
        details = stringResource(R.string.log_out_lost_details),
        yes = stringResource(R.string.log_out_anyway),
        no = stringResource(R.string.log_out_stay),
        look = ButtonLook.Dark,
    )
}

/** What to say after trying to send an email. Every one of these can have the address in it. */
internal val AccountResult.sendingText: Int
    get() = when (this) {
        AccountResult.Done -> R.string.email_sent
        AccountResult.Problem.NoConnection -> R.string.email_offline
        AccountResult.Problem.TooManyTries -> R.string.account_many_tries
        else -> R.string.problem_else
    }
