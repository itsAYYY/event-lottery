package io.github.itsayyy.eventlottery.profile

/** Where signing in stands. Everyone ends up [Done], because the phone gets an ID without being asked. */
sealed interface SignIn {
    data object Working : SignIn

    /** [account] is null until the person creates one or logs in. The phone's own ID works without it. */
    data class Done(val userId: String, val account: Account? = null) : SignIn

    data class Failed(val why: Reason) : SignIn

    enum class Reason { NoConnection, SomethingElse }
}

/** An account someone can log in to from another phone, made with an email and password or with Google. */
data class Account(
    val email: String,
    /** Google accounts always are, because Google already checked the email. */
    val isConfirmed: Boolean,
    /** False for someone who only ever used Google, so they can't be asked for a password. */
    val hasPassword: Boolean = true,
)

/** What someone shows to prove that an account is theirs, even though the phone is already logged in. */
sealed interface Proof {
    data class Password(val password: String) : Proof

    /** From [GoogleAccountPicker]. */
    data class Google(val idToken: String) : Proof
}

/** Whether this person can join events that are only for verified accounts. The database checks it too. */
val SignIn.isVerified: Boolean get() = this is SignIn.Done && account?.isConfirmed == true

/** How creating an account, logging in or sending an email ended. */
sealed interface AccountResult {
    data object Done : AccountResult

    /**
     * Nothing has happened yet. This phone did something without an account, and logging in moves it. Show
     * [moving], and try again with `agreedTo = moving` if they want that. It comes back when something
     * changed in the meantime.
     */
    data class Moves(val moving: Moving) : AccountResult

    /**
     * Deleting a profile stopped before anything about the person was deleted. They have to choose what happens
     * to these events first, or choose again because something about them changed.
     */
    data class EventsNeedPlans(val eventIds: Set<String>) : AccountResult

    enum class Problem : AccountResult {
        /** The email already has an account, so offer to log in instead. */
        EmailTaken,
        EmailInvalid,
        PasswordTooWeak,

        /** Firebase doesn't say which one is wrong, so nobody can find out who has an account. */
        WrongEmailOrPassword,

        /** Right password, but the link in the email was never opened. */
        EmailNotConfirmed,

        /** The email was confirmed in the meantime, so it can't be changed as a typing mistake any more. */
        AlreadyConfirmed,
        TooManyTries,
        NoConnection,
        SomethingElse,
    }
}
