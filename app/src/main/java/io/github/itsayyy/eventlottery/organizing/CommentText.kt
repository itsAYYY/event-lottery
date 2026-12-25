package io.github.itsayyy.eventlottery.organizing

const val COMMENT_LENGTH = 500

enum class CommentProblem { Empty, TooLong }

/** What's wrong with a comment someone typed, or null when it can be posted. */
fun commentProblem(typed: String): CommentProblem? = when {
    typed.isBlank() -> CommentProblem.Empty
    typed.trim().length > COMMENT_LENGTH -> CommentProblem.TooLong
    else -> null
}
