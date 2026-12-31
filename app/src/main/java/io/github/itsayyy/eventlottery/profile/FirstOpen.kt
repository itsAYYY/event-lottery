package io.github.itsayyy.eventlottery.profile

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import io.github.itsayyy.eventlottery.R
import io.github.itsayyy.eventlottery.navigation.CreateAccount
import io.github.itsayyy.eventlottery.navigation.LogIn
import io.github.itsayyy.eventlottery.parts.Ask
import io.github.itsayyy.eventlottery.parts.AskSheet

/** Remembers on this phone whether someone has seen the question about an account, because it only comes up once. */
class FirstOpen(context: Context) {
    private val notes = context.getSharedPreferences("first-open", Context.MODE_PRIVATE)

    val wasSeen: Boolean get() = notes.getBoolean(SEEN, false)

    fun seen() = notes.edit().putBoolean(SEEN, true).apply()

    private companion object {
        const val SEEN = "seen"
    }
}

private enum class FirstQuestion { AccountOrNot, WithoutOne }

/**
 * Asks about an account the first time someone opens the app, over the events list. They can say no, and then
 * hear once what that means.
 */
@Composable
fun FirstOpenSheet(navController: NavController) {
    val context = LocalContext.current
    val firstOpen = remember(context) { FirstOpen(context) }
    var question by rememberSaveable { mutableStateOf(if (firstOpen.wasSeen) null else FirstQuestion.AccountOrNot) }
    val open: (Any) -> Unit = { route ->
        firstOpen.seen()
        question = null
        navController.navigate(route)
    }
    when (question) {
        null -> Unit
        FirstQuestion.AccountOrNot -> AskSheet(
            firstOpenQuestion(),
            onYes = { open(CreateAccount()) },
            onNo = { open(LogIn()) },
            onClose = { question = FirstQuestion.WithoutOne },
        )
        FirstQuestion.WithoutOne -> AskSheet(
            withoutAccountQuestion(),
            onYes = { open(CreateAccount()) },
            onClose = {
                firstOpen.seen()
                question = null
            },
        )
    }
}

@Composable
internal fun firstOpenQuestion() = Ask(
    title = stringResource(R.string.first_open_title),
    details = stringResource(R.string.first_open_details),
    yes = stringResource(R.string.account_create),
    no = stringResource(R.string.account_log_in),
    later = stringResource(R.string.button_not_now),
)

@Composable
internal fun withoutAccountQuestion() = Ask(
    title = stringResource(R.string.no_account_title),
    details = stringResource(R.string.no_account_details),
    yes = stringResource(R.string.account_create),
    no = stringResource(R.string.no_account_go_on),
)
