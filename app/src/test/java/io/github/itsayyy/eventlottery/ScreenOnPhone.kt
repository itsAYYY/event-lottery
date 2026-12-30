package io.github.itsayyy.eventlottery

import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import io.github.itsayyy.eventlottery.theme.EventLotteryTheme

/** Shows a screen on [phone], saves a picture of it, and fails when any words don't fit. */
fun ComposeContentTestRule.check(phone: Phone, name: String, dark: Boolean = false, content: @Composable () -> Unit) {
    setContent { EventLotteryTheme(dark, content) }
    waitForIdle()
    onRoot().saveScreenshot("$phone-$name")
    assertTextFits()
}

/** Same as [check], and also takes a picture of the end of a page that scrolls. */
fun ComposeContentTestRule.checkToTheEnd(phone: Phone, name: String, dark: Boolean = false, content: @Composable () -> Unit) {
    check(phone, name, dark, content)
    repeat(3) { onNode(hasScrollAction() and hasSetTextAction().not()).performTouchInput { swipeUp() } }
    waitForIdle()
    onRoot().saveScreenshot("$phone-$name-end")
}
