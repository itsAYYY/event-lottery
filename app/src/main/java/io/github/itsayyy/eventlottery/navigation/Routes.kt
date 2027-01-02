package io.github.itsayyy.eventlottery.navigation

import kotlinx.serialization.Serializable

// Every screen in the app, grouped by the folder it lives in. They are all listed here so any screen
// can open any other one.

// finding
@Serializable data object WhatsOn
@Serializable data object Search
@Serializable data object ScanCode
@Serializable data class EventPage(val eventId: String)
@Serializable data object Mine

/** With an [eventId] it also shows that event's card and rough chances. */
@Serializable data class HowTheLotteryWorks(val eventId: String = "")

// organizing
@Serializable data object CreateEvent
@Serializable data class EditEvent(val eventId: String)
@Serializable data class AddPoster(val eventId: String)
@Serializable data class Comments(val eventId: String)
@Serializable data class HandOver(val eventId: String)
@Serializable data class TakeDown(val eventId: String)

// draw
@Serializable data class People(val eventId: String)
@Serializable data class Draw(val eventId: String)
@Serializable data class Result(val eventId: String)
@Serializable data class JoinMap(val eventId: String)

// alerts
@Serializable data object Alerts
@Serializable data class InvitePeople(val eventId: String)
@Serializable data class CoOrganizers(val eventId: String)

/** [to] is the name of a `MessageTo`. Without one, it starts with a list that has people in it. */
@Serializable data class SendMessage(val eventId: String, val to: String = "")

// profile
@Serializable data object MyProfile

/** Only the name, email and phone. It closes itself once they're saved. */
@Serializable data object AddName

/** [email] is what they typed somewhere else already. */
@Serializable data class CreateAccount(val email: String = "")
@Serializable data class LogIn(val email: String = "")
@Serializable data object ChangeEmail
@Serializable data object DeleteProfile

// admin
@Serializable data object Admin
