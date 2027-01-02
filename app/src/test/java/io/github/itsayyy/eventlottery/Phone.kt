package io.github.itsayyy.eventlottery

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * The phones that every screen has to fit on. Run a test on all of them with `ParameterizedRobolectricTestRunner`,
 * and give [onThisPhone] a lower order than the compose rule, so the phone is there before the screen is.
 */
enum class Phone(private val size: String, private val textSize: Float) {
    /** What's left on a small phone when someone also makes everything on it bigger. */
    Small("w320dp-h640dp-xhdpi", 1f),
    Big("w448dp-h997dp-xhdpi", 1f),

    /** The largest text Android offers. */
    LargeText("w360dp-h780dp-xhdpi", 2f),
    ;

    fun onThisPhone() = object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.setQualifiers(size)
            RuntimeEnvironment.setFontScale(textSize)
        }

        override fun after() = RuntimeEnvironment.setFontScale(1f)
    }
}

/** Fails when any words are cut off, broken in two or partly beside the screen, also further down the page. */
fun ComposeContentTestRule.assertTextFits() {
    val screen = onRoot().fetchSemanticsNode().size.width
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        // People can scroll through what they typed.
        .filterNot { it.config.contains(SemanticsActions.SetText) }
    assertTrue("There are no words to check", texts.isNotEmpty())
    assertEquals(emptyList<String>(), texts.mapNotNull { it.whatIsWrong(screen) })
}

private fun SemanticsNode.whatIsWrong(screen: Int): String? {
    val words = config.getOrNull(SemanticsProperties.Text)?.joinToString()
    val layout = mutableListOf<TextLayoutResult>().also { config[SemanticsActions.GetTextLayoutResult].action?.invoke(it) }.single()
    val left = positionInRoot.x
    return when {
        layout.losesLetters() -> "\"$words\" is cut off"
        layout.breaksAWord() -> "\"$words\" breaks a word in two"
        left < 0 || left + size.width > screen -> "\"$words\" is partly beside the screen"
        else -> null
    }
}

/** Compose has an answer for this too, but it already says yes when half a pixel is rounded away. */
private fun TextLayoutResult.losesLetters(): Boolean {
    val lines = 0 until lineCount
    return multiParagraph.didExceedMaxLines ||
        lines.any { isLineEllipsized(it) || getLineRight(it) - getLineLeft(it) > size.width + 2 } ||
        multiParagraph.height > size.height + 2
}

private fun TextLayoutResult.breaksAWord(): Boolean {
    val text = layoutInput.text.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }
}
