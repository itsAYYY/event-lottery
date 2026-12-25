package io.github.itsayyy.eventlottery.organizing

import io.github.itsayyy.eventlottery.data.Comment
import io.github.itsayyy.eventlottery.data.Event

const val COMMENT_LENGTH = 500

enum class CommentProblem { Empty, TooLong }

/** What's wrong with a comment someone typed, or null when it can be posted. */
fun commentProblem(typed: String): CommentProblem? = when {
    typed.isBlank() -> CommentProblem.Empty
    typed.trim().length > COMMENT_LENGTH -> CommentProblem.TooLong
    else -> null
}

/** People can delete their own comments, and organizers can delete any on their event. */
fun Comment.canBeDeletedBy(userId: String, event: Event): Boolean =
    authorId == userId || userId in event.organizerIds
