package io.github.itsayyy.eventlottery.organizing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
