package io.github.itsayyy.eventlottery.parts

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity

/** Marks a place where a line may end. It's invisible, and takes no room. */
private const val MAY_BREAK = "\u200B"

/**
 * An email that can continue on the next line before the @ or a dot. Otherwise a long one breaks in the middle of a
 * word, like "example.co" and "m".
 */
fun breakableEmail(email: String): String = email.replace("@", "$MAY_BREAK@").replace(".", "$MAY_BREAK.")

/** A double name that can continue on the next line after the hyphen, for the same reason. */
internal fun breakableName(name: String): String = name.replace("-", "-$MAY_BREAK")

/** For an email in a sentence. With normal text it fits on a line, so it moves to the next one as a whole. */
@Composable
fun emailInSentence(email: String): String = if (LocalDensity.current.fontScale >= LARGE_TEXT) breakableEmail(email) else email

private const val LARGE_TEXT = 1.3f
