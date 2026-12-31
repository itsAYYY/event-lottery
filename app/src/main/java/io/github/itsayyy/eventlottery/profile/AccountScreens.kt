package io.github.itsayyy.eventlottery.profile

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import io.github.itsayyy.eventlottery.AppDependencies
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.navigation.ChangeEmail
import io.github.itsayyy.eventlottery.navigation.CreateAccount
import io.github.itsayyy.eventlottery.navigation.LogIn
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import kotlinx.coroutines.launch

internal val Context.dependencies: AppDependencies get() = (applicationContext as EventLotteryApp).dependencies

@Composable
fun CreateAccountScreen(email: String, navController: NavController) = AccountScreen(email, navController) { model, google ->
    CreateAccountPage(
        model.form,
        AccountTaps(
            onBack = { navController.popBackStack() },
            onEmail = { model.type(email = it) },
            onPassword = { model.type(password = it) },
            onPasswordAgain = { model.type(passwordAgain = it) },
            onGo = model::createAccount,
            onGoogle = google,
            onLogInInstead = { navController.navigate(LogIn(model.form.email.trim())) },
        ),
    )
}

@Composable
fun LogInScreen(email: String, navController: NavController) = AccountScreen(email, navController) { model, google ->
    val messages = LocalBottomMessages.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    LogInPage(
        model.form,
        AccountTaps(
            onBack = { navController.popBackStack() },
            onEmail = { model.type(email = it) },
            onPassword = { model.type(password = it) },
            onGo = model::logIn,
            onGoogle = google,
            onForgotPassword = {
                scope.launch {
                    val result = model.forgotPassword() ?: return@launch
                    val text = if (result == AccountResult.Done) R.string.password_link_sent else result.sendingText
                    messages.show(resources.getString(text, model.form.email.trim()))
                }
            },
            onSendAgain = {
                scope.launch { messages.show(resources.getString(model.sendConfirmationAgain().sendingText, model.form.email.trim())) }
            },
        ),
    )
}

@Composable
fun ChangeEmailScreen(navController: NavController) = AccountScreen(email = "", navController) { model, _ ->
    val signIn by LocalContext.current.dependencies.account.state.collectAsStateWithLifecycle()
    // Stays the old one while the page closes.
    val oldEmail = remember { (signIn as? SignIn.Done)?.account?.email.orEmpty() }
    ChangeEmailPage(
        oldEmail,
        model.form,
        AccountTaps(
            onBack = { navController.popBackStack() },
            onEmail = { model.type(email = it) },
            onPassword = { model.type(password = it) },
            onGo = model::changeEmail,
            onLogInInstead = { navController.navigate(LogIn(model.form.email.trim())) },
        ),
    )
}

/**
 * What the three have in common: Google's own window, "Is this your phone?" before anything moves, and closing
 * once it worked.
 */
@Composable
private fun AccountScreen(email: String, navController: NavController, page: @Composable (AccountViewModel, google: () -> Unit) -> Unit) {
    val model: AccountViewModel = viewModel(factory = AccountViewModel.factory(email))
    val messages = LocalBottomMessages.current
    val resources = LocalResources.current
    val form = model.form

    LaunchedEffect(form.done) {
        when (val done = form.done) {
            null -> return@LaunchedEffect
            is AccountDone.LinkSent -> messages.show(resources.getString(R.string.link_sent, done.email))
            is AccountDone.LoggedIn -> messages.show(resources.getString(if (done.hasMoved) R.string.logged_in_moved else R.string.logged_in))
        }
        navController.leaveAccountScreens()
    }

    val moving = form.moving
    if (moving == null) {
        page(model, rememberGooglePicker(messages, model::continueWithGoogle))
    } else {
        val notMine = {
            // After a lost connection, some things may have moved already.
            if (form.problem == null) messages.show(resources.getString(R.string.moving_nothing))
            model.notMyPhone()
        }
        BackHandler { if (!form.isBusy) notMine() }
        MovingPage(moving, form, onMove = model::moveEverything, onNotMine = { if (!form.isBusy) notMine() })
    }
}

/** Opens the phone's own list of Google accounts, and hands over the proof for the one they pick. */
@Composable
internal fun rememberGooglePicker(messages: BottomMessages, onPicked: (idToken: String) -> Unit): () -> Unit {
    val activity = LocalActivity.current
    val picker = LocalContext.current.dependencies.googleAccounts
    val unavailable = stringResource(R.string.google_unavailable)
    val scope = rememberCoroutineScope()
    return {
        if (activity != null) {
            scope.launch {
                when (val pick = picker.pick(activity)) {
                    is GooglePick.Picked -> onPicked(pick.idToken)
                    GooglePick.Cancelled -> Unit
                    GooglePick.Unavailable -> messages.show(unavailable)
                }
            }
        }
    }
}

/** Back to whatever they were doing before: their profile, an event they want to join, or the events list. */
private fun NavController.leaveAccountScreens() {
    val routes = listOf(CreateAccount::class, LogIn::class, ChangeEmail::class)
    while (routes.any { currentDestination?.hasRoute(it) == true }) {
        if (!popBackStack()) return
    }
}
