package io.github.itsayyy.eventlottery

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun appOpens() {
        app.onNode(hasText("What's on") and isSelectable()).assertIsDisplayed()
    }

    @Test
    fun openingTheAppStartsTheChecksForAlerts() {
        val checks = WorkManager.getInstance(app.activity).getWorkInfosForUniqueWork("alert-check").get()
        assertEquals(WorkInfo.State.ENQUEUED, checks.single().state)
    }
}
