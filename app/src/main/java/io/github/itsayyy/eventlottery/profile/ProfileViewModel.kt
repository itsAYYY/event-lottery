package io.github.itsayyy.eventlottery.profile

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.itsayyy.eventlottery.EventLotteryApp
import io.github.itsayyy.eventlottery.admin.AdminRepository
import io.github.itsayyy.eventlottery.alerts.AlertRepository
import io.github.itsayyy.eventlottery.data.Profile
import io.github.itsayyy.eventlottery.finding.Live
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.organizing.DraftStore
import io.github.itsayyy.eventlottery.organizing.Saving
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What's saved about the person using this phone. */
data class ProfileState(
    /** Null inside [Live.Here] for someone who hasn't filled it in yet. */
    val profile: Live<Profile?> = Live.Loading,
    /** Null for someone who only uses the phone's own account. */
    val account: Account? = null,
    val isAdmin: Boolean = false,
) {
    /** What the fields start with. Someone who made an account typed their email already. */
    val saved: Details
        get() = (profile as? Live.Here)?.value
            ?.let { Details(it.name, it.email, it.phone.orEmpty()) }
            ?: Details("", account?.email.orEmpty())
}

/** What someone is typing, on top of what's saved. */
data class ProfileForm(
    /** Null as long as they haven't changed anything. */
    val typed: Details? = null,
    val mistakes: Set<DetailProblem> = emptySet(),
    val saving: ProfileSaving = ProfileSaving.Idle,
    /** Goes up each time saving finds a mistake, so the page can jump to the first one. */
    val jumps: Int = 0,
)

enum class ProfileSaving { Idle, Busy, Saved, NoConnection, SomethingElse }

class ProfileViewModel(
    private val account: PhoneAccount,
    profile: Flow<Live<Profile?>>,
    isAdmin: Flow<Live<Boolean>>,
    private val saveDetails: suspend (Details) -> Saving,
    private val saveWantsAlerts: suspend (Boolean) -> Unit,
) : ViewModel() {
    private val tries = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ProfileState> = tries.flatMapLatest {
        combine(account.state, profile.onStart { emit(Live.Loading) }, isAdmin.onStart { emit(Live.Loading) }) { signIn, profile, isAdmin ->
            ProfileState(
                profile = if (signIn is SignIn.Failed) Live.Failed(signIn.asProblem()) else profile,
                account = (signIn as? SignIn.Done)?.account,
                isAdmin = (isAdmin as? Live.Here)?.value == true,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileState())

    /** Changes with every letter. A flow could be a moment behind, and then letters get lost while typing. */
    var form by mutableStateOf(ProfileForm())
        private set

    init {
        // Someone else logged in or out. What was typed was about the person before them.
        viewModelScope.launch { account.userId.drop(1).collect { form = ProfileForm() } }
    }

    private val typed: Details get() = form.typed ?: state.value.saved

    fun change(details: Details) {
        // A mistake goes away as soon as it's fixed. New ones only show up when they leave the field.
        form = form.copy(typed = details, mistakes = form.mistakes intersect details.problems(), saving = ProfileSaving.Idle)
    }

    /** They went on to another field, so say it if this one isn't right. An empty one may still be filled in. */
    fun leave(field: DetailField) {
        if (typed[field].isBlank()) return
        form = form.copy(mistakes = form.mistakes + typed.problems().filter { it.field == field })
    }

    fun save() {
        if (form.saving == ProfileSaving.Busy) return
        val details = typed
        val problems = details.problems()
        if (problems.isNotEmpty()) {
            form = form.copy(typed = details, mistakes = problems, jumps = form.jumps + 1)
            return
        }
        form = form.copy(typed = details, mistakes = emptySet(), saving = ProfileSaving.Busy)
        viewModelScope.launch {
            val result = saveDetails(details)
            form = form.copy(
                saving = when ((result as? Saving.Failed)?.why) {
                    null -> ProfileSaving.Saved
                    Saving.Reason.NoConnection -> ProfileSaving.NoConnection
                    else -> ProfileSaving.SomethingElse
                },
            )
        }
    }

    /** The person was told that it's saved. */
    fun savedSeen() {
        form = form.copy(saving = ProfileSaving.Idle)
    }

    fun setWantsAlerts(wants: Boolean) {
        viewModelScope.launch { saveWantsAlerts(wants) }
    }

    fun tryAgain() {
        account.signIn()
        tries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as EventLotteryApp
                val database = app.dependencies.database
                val account = app.dependencies.account
                val profiles = ProfileRepository(database, account, DraftStore(app.filesDir))
                ProfileViewModel(
                    account = account,
                    profile = profiles.myProfile(),
                    isAdmin = AdminRepository(database, account).isAdmin(),
                    saveDetails = profiles::save,
                    saveWantsAlerts = AlertRepository(database, account)::setWantsNotifications,
                )
            }
        }
    }
}

private fun SignIn.Failed.asProblem() =
    if (why == SignIn.Reason.NoConnection) Problem.NoConnection else Problem.SomethingElse

enum class DetailField { Name, Email, Phone }

internal val DetailProblem.field: DetailField
    get() = when (this) {
        DetailProblem.NameMissing, DetailProblem.NameTooLong -> DetailField.Name
        DetailProblem.EmailInvalid -> DetailField.Email
        DetailProblem.PhoneInvalid -> DetailField.Phone
    }

internal operator fun Details.get(field: DetailField): String = when (field) {
    DetailField.Name -> name
    DetailField.Email -> email
    DetailField.Phone -> phone
}

internal fun Details.with(field: DetailField, text: String): Details = when (field) {
    DetailField.Name -> copy(name = text)
    DetailField.Email -> copy(email = text)
    DetailField.Phone -> copy(phone = text)
}
