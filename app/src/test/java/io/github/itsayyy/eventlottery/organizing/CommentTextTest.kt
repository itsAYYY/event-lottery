package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentTextTest {
    @Test
    fun spacesAreNotAComment() = assertEquals(CommentProblem.Empty, commentProblem(" \n "))

    @Test
    fun aCommentCanBeFiveHundredLettersLong() {
        assertNull(commentProblem("a".repeat(500)))
        assertEquals(CommentProblem.TooLong, commentProblem("a".repeat(501)))
    }

    @Test
    fun spacesAtTheEndsDoNotCount() = assertNull(commentProblem(" ${"a".repeat(500)} "))

    @Test
    fun organizersAndTheAuthorCanDeleteAComment() {
        val event = Event(organizerIds = listOf("olga", "omar"))
        val anas = Comment(authorId = "ana")
        assertTrue(anas.canBeDeletedBy("ana", event))
        assertTrue(anas.canBeDeletedBy("olga", event))
        assertTrue(anas.canBeDeletedBy("omar", event))
        assertFalse(anas.canBeDeletedBy("ben", event))
    }
}
