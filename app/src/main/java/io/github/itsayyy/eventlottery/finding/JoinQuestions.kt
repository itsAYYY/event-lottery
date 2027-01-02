package io.github.itsayyy.eventlottery.finding

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import io.github.itsayyy.eventlottery.data.Event
import io.github.itsayyy.eventlottery.profile.Account

/**
 * Shows [question] in a sheet, and does what the person picks. [onAsk] gets the next question, or null when
 * there's nothing left to ask.
 */
@Composable
fun JoinQuestions(
    question: Question?,
    onAsk: (Question?) -> Unit,
    organizer: String,
    email: String,
    onJoinWithLocation: () -> Unit,
    onSendConfirmation: () -> Unit,
    onOpenProfile: () -> Unit,
) {
    val context = LocalContext.current
    val askPhone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isAllowed ->
        if (isAllowed) onJoinWithLocation() else onAsk(Question.LocationRefused)
    }
    if (question == null) return

    fun closeAnd(next: () -> Unit) = {
        onAsk(null)
        next()
    }
    QuestionSheet(
        question = question,
        organizer = organizer,
        email = email,
        taps = QuestionTaps(
            onShareLocation = closeAnd { if (context.maySeeLocation()) onJoinWithLocation() else askPhone.launch(LOCATION_PERMISSION) },
            onOpenSettings = closeAnd { context.openAppSettings() },
            onFindAgain = closeAnd(onJoinWithLocation),
            onAccount = closeAnd(onOpenProfile),
            onSendAgain = onSendConfirmation,
            onProfile = closeAnd(onOpenProfile),
            onClose = closeAnd {},
        ),
    )
}

/** What to ask before trying to join [event], or null when there's nothing in the way. */
internal fun questionBeforeJoining(event: Event, account: Account?): Question? = when {
    event.verifiedOnly && account?.isConfirmed != true -> accountQuestion(account)
    event.needsLocation -> Question.ShareLocation
    else -> null
}

/** What joining turned out to need, or null when it's not something the person can sort out. */
internal fun Action.questionAfterwards(account: Account?): Question? = when (this) {
    Action.CouldNotFindPhone -> Question.CannotFindPhone
    is Action.CouldNotJoin -> when (why) {
        JoinResult.NeedsProfile -> Question.NeedsProfile
        JoinResult.NeedsLocation -> Question.ShareLocation
        JoinResult.NeedsVerifiedAccount -> accountQuestion(account)
        else -> null
    }
    else -> null
}

private fun accountQuestion(account: Account?) = if (account == null) Question.NeedsAccount else Question.ConfirmEmail

private fun Context.maySeeLocation() =
    ContextCompat.checkSelfPermission(this, LOCATION_PERMISSION) == PackageManager.PERMISSION_GRANTED

/** The app's own page in the phone's settings, where its permissions are. */
internal fun Context.openAppSettings() =
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
