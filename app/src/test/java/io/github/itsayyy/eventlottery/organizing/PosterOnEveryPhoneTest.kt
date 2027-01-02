package io.github.itsayyy.eventlottery.organizing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.itsayyy.eventlottery.Phone
import io.github.itsayyy.eventlottery.card.CardFace
import io.github.itsayyy.eventlottery.card.CardPicture
import io.github.itsayyy.eventlottery.card.PosterPlacement
import io.github.itsayyy.eventlottery.card.SpadePosition
import io.github.itsayyy.eventlottery.card.within
import io.github.itsayyy.eventlottery.check
import io.github.itsayyy.eventlottery.checkToTheEnd
import io.github.itsayyy.eventlottery.finding.Problem
import io.github.itsayyy.eventlottery.parts.AskContent
import io.github.itsayyy.eventlottery.parts.BottomMessages
import io.github.itsayyy.eventlottery.parts.LocalBottomMessages
import io.github.itsayyy.eventlottery.theme.Lottery
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.ParameterizedRobolectricTestRunner.Parameters

/** Placing a poster on a small phone, a big one, and with very large text. */
@RunWith(ParameterizedRobolectricTestRunner::class)
class PosterOnEveryPhoneTest(private val phone: Phone) {
    @get:Rule(order = 0)
    val onThisPhone = phone.onThisPhone()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val card = CardFace("Chili cook-off", 40, CardPicture.Spade("Saturday, Jan 30", "12:00 PM", SpadePosition.LeftLeaningRight))

    /** Stripes and a sun, so the picture shows how it's placed. */
    private fun poster(width: Int, height: Int): PosterStage.OnCard {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(image).apply {
            drawColor(0xFFE8502A.toInt())
            paint.color = 0xFFFFC24A.toInt()
            drawCircle(width / 2f, height * 0.9f, width * 0.55f, paint)
            paint.color = 0xFFFFF3DC.toInt()
            repeat(3) { drawRect(width * 0.05f, height * (0.08f + 0.1f * it), width * 0.95f, height * (0.13f + 0.1f * it), paint) }
        }
        val placed = PlacedPoster(PosterPicture(byteArrayOf(), "#E8502A"))
        return PosterStage.OnCard(placed, image.asImageBitmap(), isKept = false, isNew = true)
    }

    private val tall = poster(850, 1100)
    private val wide = poster(1600, 900)

    /** Each with messages of its own, so what one test says doesn't show up in the pictures of the next. */
    private fun page(state: PosterState): @Composable () -> Unit = {
        CompositionLocalProvider(LocalBottomMessages provides remember { BottomMessages() }) {
            PosterPage(state, card, PosterTaps({}, {}, { _, _, _ -> }, {}, {}, {}, {}, {}, {}))
        }
    }

    private fun page(stage: PosterStage) = page(PosterState(stage))

    @Test
    fun placing() = compose.check(phone, "poster-placing", content = page(tall))

    @Test
    fun placingInDarkMode() = compose.check(phone, "poster-placing-dark", dark = true, page(tall))

    @Test
    fun zoomedOutWithCorners() {
        val poster = wide.poster.copy(corners = true)
        val zoomedOut = wide.copy(poster = poster.copy(placement = PosterPlacement(zoom = 0f).within(1600f, 900f, corners = true)))
        compose.check(phone, "poster-corners", content = page(zoomedOut))
    }

    @Test
    fun inUse() = compose.check(phone, "poster-kept", content = page(tall.copy(isKept = true)))

    @Test
    fun saving() = compose.check(phone, "poster-saving", content = page(PosterState(tall, isBusy = true)))

    @Test
    fun notSaved() = compose.check(phone, "poster-offline", content = page(PosterState(tall, whyNot = Saving.Reason.NoConnection)))

    @Test
    fun noneYet() = compose.check(phone, "poster-none", content = page(PosterStage.None))

    @Test
    fun removed() = compose.check(phone, "poster-removed", content = page(PosterState(PosterStage.None, wasRemoved = true)))

    @Test
    fun opening() = compose.check(phone, "poster-opening", content = page(PosterStage.Opening))

    @Test
    fun willNotOpen() = compose.checkToTheEnd(phone, "poster-wont-open", content = page(PosterStage.WontOpen))

    @Test
    fun gone() = compose.checkToTheEnd(phone, "poster-gone", content = page(PosterStage.Gone))

    @Test
    fun willNotLoad() = compose.checkToTheEnd(phone, "poster-failed", content = page(PosterStage.Unreachable(Problem.SomethingElse)))

    private fun question(question: PosterQuestion): @Composable () -> Unit = {
        Box(Modifier.background(Lottery.colors.raised)) { AskContent(question.words(), {}, {}, {}) }
    }

    @Test
    fun beforeRemoving() = compose.check(phone, "poster-question-remove", content = question(PosterQuestion.Remove))

    @Test
    fun beforeLeaving() = compose.check(phone, "poster-question-leave", content = question(PosterQuestion.UseItFirst))

    companion object {
        @JvmStatic
        @Parameters(name = "{0}")
        fun phones() = Phone.entries.map { arrayOf(it) }
    }
}
