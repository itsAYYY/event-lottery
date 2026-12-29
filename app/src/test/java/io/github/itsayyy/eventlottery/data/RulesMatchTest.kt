package io.github.itsayyy.eventlottery.data

import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The rules refuse a document with a missing or extra field. This catches a field that was added in
 * one place and forgotten in the other.
 */
class RulesMatchTest {
    private val rules = File("../firebase/firestore.rules").readText()

    @Test
    fun events() = assertSameFields("function eventFields()", Event::class.java)

    @Test
    fun entries() = assertSameFields("function entryFields()", Entry::class.java)

    @Test
    fun invites() = assertSameFields("function inviteFields()", Invite::class.java)

    @Test
    fun inviteCodes() = assertSameFields("function codeFields()", InviteCode::class.java)

    @Test
    fun profiles() = assertSameFields("function validProfile(profile)", Profile::class.java)

    @Test
    fun posters() = assertSameFields("function validPoster(poster)", Poster::class.java)

    @Test
    fun alerts() = assertSameFields("match /alerts/{alertId}", Alert::class.java)

    @Test
    fun alertLog() = assertSameFields("match /alertLog/{logId}", AlertLogLine::class.java)

    @Test
    fun handovers() = assertSameFields("function handoverFields()", Handover::class.java)

    @Test
    fun comments() = assertSameFields("match /comments/{commentId}", Comment::class.java)

    /** Compares a class with the first list of names in the rules after [marker]. */
    private fun assertSameFields(marker: String, saved: Class<*>) {
        val list = rules.substringAfter(marker).substringAfter("[").substringBefore("]")
        val inRules = Regex("'(\\w+)'").findAll(list).map { it.groupValues[1] }.toSortedSet()
        // The id is the document's name, so it isn't saved as a field.
        val inApp = saved.declaredFields
            .filterNot { Modifier.isStatic(it.modifiers) || it.name == "id" }
            .map { it.name }
            .toSortedSet()
        assertEquals(inRules, inApp)
    }
}
