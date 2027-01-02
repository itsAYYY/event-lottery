package io.github.itsayyy.eventlottery.draw

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Where a card is, measured from its place in the middle of the screen. */
internal data class CardPose(val x: Float = 0f, val y: Float = 0f, val scale: Float = 1f, val tilt: Float = 0f) {
    fun towards(other: CardPose, share: Float) = CardPose(
        x + (other.x - x) * share,
        y + (other.y - y) * share,
        scale + (other.scale - scale) * share,
        tilt + (other.tilt - tilt) * share,
    )
}

/**
 * Everything that moves from the card trick until the result has settled. The screen draws whatever this says.
 *
 * Until the card starts to turn, nothing in here knows if they got a spot, so nothing can give it away.
 * [names] is null when nobody knows how many there were. Without [moves], for people who turned animations off,
 * there's no trick and one tap turns the card.
 */
@Stable
internal class Reveal(
    names: Int?,
    isTurned: Boolean,
    val moves: Boolean,
    private val random: Random = Random.Default,
    /** Lets the phone tick or thump, as far as its settings allow. */
    private val onFeel: (Feel) -> Unit = {},
) {
    enum class Phase {
        /** Everyone's cards are in the air. A tap skips it. */
        Trick,

        /** Their card is there, and waits for them. */
        Ready,
        Turning,
        Turned,
    }

    enum class Feel { Tick, Thump }

    enum class Prompt { Hold, KeepHolding, DoNotLetGo }

    var phase by mutableStateOf(if (isTurned) Phase.Turned else Phase.Trick)
        private set
    val trick = CardTrick(names ?: FULL_TRICK, random)
    val thrown = Thrown(random)
    val blast = Blast(random)

    /** Goes up with every frame that changes something, so the canvas knows when to draw again. */
    var frame by mutableFloatStateOf(0f)
        private set

    var pose by mutableStateOf(CardPose(scale = if (moves && !isTurned) 0.1f else 1f))
        private set

    /** How far around the card is, in degrees. */
    var turn by mutableFloatStateOf(0f)
        private set

    /** From 0 to 1, how much the card has gone from [pose] to its place above the words about the result. */
    var settled by mutableFloatStateOf(if (isTurned) 1f else 0f)
        private set

    var dim by mutableFloatStateOf(0f)
        private set
    var glow by mutableFloatStateOf(0f)
        private set
    var flash by mutableFloatStateOf(0f)
        private set

    /** How far a hit pushes the whole screen, and [Offset.y] also how much it grows and leans. */
    var jolt by mutableStateOf(Offset.Zero)
        private set

    /** Only after winning: how far the rays have turned, from 0 to 1. */
    var rays by mutableFloatStateOf(0f)
        private set

    /** The cards behind the ace, or the plain page after not being picked. */
    var behind by mutableFloatStateOf(if (isTurned) 1f else 0f)
        private set

    /** The two lines of the big words, and the line that comes after "Not this time." */
    var firstLine by mutableFloatStateOf(if (isTurned) 1f else 0f)
        private set
    var secondLine by mutableFloatStateOf(if (isTurned) 1f else 0f)
        private set

    /** The face-down card for another round. */
    var nextCard by mutableFloatStateOf(if (isTurned) 1f else 0f)
        private set
    var sheet by mutableFloatStateOf(if (isTurned) 1f else 0f)
        private set

    var prompt by mutableStateOf(Prompt.Hold)
        private set

    /** Counts the taps that were too short to do anything, so the words can show what to do instead. */
    var shortTaps by mutableFloatStateOf(0f)
        private set

    /** Milliseconds since each of the blasts behind the ace, or null before that. */
    var sinceWin: Float? = null
        private set

    private val startsTurning = CompletableDeferred<Unit>()
    private var isSkipped = false
    private var isHeld by mutableStateOf(false)
    private var heldFor by mutableFloatStateOf(0f)
    private var grippedAt = 0f
    private var clock = 0f
    private var nextPull = 0f

    /** How long to hold is a surprise, and it has nothing to do with the result. */
    private val neededHold = SHORTEST_HOLD + random.nextFloat() * (LONGEST_HOLD - SHORTEST_HOLD)

    /** Whether the trick is still on the screen. What burns keeps burning after the card is there. */
    val showsTrick: Boolean get() = isTrickMoving

    /** How dark the trick makes everything. */
    val darkness: Float get() = if (frame >= 0) trick.darkness else 0f

    val showsRays: Boolean get() = rays > 0 || phase == Phase.Turned

    /** Whether their card has come out of the blast. */
    val isCardOut: Boolean get() = frame >= 0 && (isSkipped || trick.hasBlown)

    private val isTrickMoving: Boolean get() = moves && !isSkipped && phase != Phase.Turned && !trick.isOver
    private val isBusy: Boolean get() = isTrickMoving || !thrown.isEmpty || isHeld || heldFor > 0 || sinceWin.let { it != null && it < WIN_BLASTS }

    /** Plays it from the trick to the end. [hasSpot] is only asked for once the card turns. */
    suspend fun play(hasSpot: () -> Boolean) {
        if (phase == Phase.Turned) return
        if (moves) {
            snapshotFlow { frame }.first { isSkipped || trick.hasBlown }
            if (!isSkipped) comeOutOfTheBlast()
        }
        pose = CardPose()
        flash = 0f
        jolt = Offset.Zero
        phase = Phase.Ready
        startsTurning.await()
        if (!moves) {
            showTheEnd()
        } else if (hasSpot()) {
            win()
        } else {
            lose()
        }
        phase = Phase.Turned
    }

    /** Moves the trick, the spades and the buildup on, for as long as there's something to move. */
    suspend fun keepMoving() {
        while (true) {
            snapshotFlow { frame to isHeld }.first { isBusy }
            var last = withFrameNanos { it }
            while (isBusy) {
                val now = withFrameNanos { it }
                step(min(LONGEST_FRAME, (now - last) / 1_000_000f))
                last = now
            }
        }
    }

    internal fun step(milliseconds: Float) {
        clock += milliseconds
        if (isTrickMoving) trick.step(milliseconds)
        thrown.step(milliseconds)
        sinceWin = sinceWin?.plus(milliseconds)
        if (phase == Phase.Ready && (isHeld || heldFor > 0)) buildUp(milliseconds)
        frame = clock
    }

    /** It climbs fast and then keeps creeping up, so nobody can tell when the card will turn. */
    private fun buildUp(milliseconds: Float) {
        heldFor = max(0f, heldFor + if (isHeld) milliseconds else -milliseconds * 5)
        val charge = if (heldFor == 0f) 0f else 0.7f * (1 - exp(-heldFor / 420)) + 0.3f * min(1f, heldFor / LONGEST_HOLD)
        val beat = max(0f, sin(heldFor / (150 - 30 * charge))).pow(6) * charge
        val shaking = charge * charge * 5.5f
        fun shake() = (random.nextFloat() - 0.5f) * shaking
        pose = CardPose(shake(), -16 * charge + shake(), 1 + 0.13f * charge + 0.035f * beat, shake() * 0.7f)
        dim = min(1f, charge + 0.12f * beat)
        glow = dim * 0.85f
        if (!isHeld) return
        nextPull -= milliseconds
        if (nextPull < 0) {
            nextPull = 125 - 75 * charge
            thrown.throwSpades(1 + (charge * 2).roundToInt(), 520f, isInward = true)
            onFeel(Feel.Tick)
        }
        if (heldFor > 1_500) prompt = Prompt.DoNotLetGo
        if (heldFor >= neededHold) turnOver()
    }

    fun skip() {
        if (phase != Phase.Trick) return
        isSkipped = true
        thrown.clear()
        frame = ++clock
    }

    fun grip() {
        if (phase != Phase.Ready || !moves) return
        isHeld = true
        grippedAt = clock
        nextPull = 0f
        prompt = Prompt.KeepHolding
    }

    fun letGo() {
        if (!isHeld) return
        isHeld = false
        prompt = Prompt.Hold
        if (phase == Phase.Ready && clock - grippedAt < 220) shortTaps++
    }

    /** Right away, for a keyboard, a screen reader, or someone who turned animations off. */
    fun turnOver() {
        if (phase != Phase.Ready) return
        phase = Phase.Turning
        isHeld = false
        heldFor = 0f
        startsTurning.complete(Unit)
    }

    private fun showTheEnd() {
        turn = 180f
        settled = 1f
        behind = 1f
        firstLine = 1f
        secondLine = 1f
        nextCard = 1f
        sheet = 1f
    }

    /** One hard white frame and a big kick, and their card punches out of it. */
    private suspend fun comeOutOfTheBlast() = coroutineScope {
        onFeel(Feel.Thump)
        thrown.throwSpades((26 * POP).roundToInt(), 620f)
        val hit = launch {
            launch { flash(170) }
            launch { kick(18 * POP, 430) }
            movePose(
                520,
                CardPose(scale = 0.1f, tilt = -24f) to 0f,
                CardPose(scale = 1 + 0.42f * POP, tilt = 5f) to 0.24f,
                CardPose(scale = 0.9f, tilt = -1f) to 0.56f,
                CardPose(scale = 1.04f) to 0.78f,
                CardPose() to 1f,
                easings = listOf(Punch, Fall, EaseOut, LinearEasing),
            )
        }
        snapshotFlow { frame }.first { isSkipped || trick.isCardThere }
        hit.cancel()
    }

    /** First everything stops: the light cuts out and the card pulls back. This part is the same for both results. */
    private suspend fun freeze() {
        val from = pose
        glow = 0f
        dim = 1f
        animate(0f, 1f, animationSpec = tween(110, easing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f))) { share, _ ->
            pose = from.towards(CardPose(scale = 0.8f), share)
        }
        pause(100)
    }

    /** It snaps round and hits. The card settles while the hit is still ringing. */
    private suspend fun win() = coroutineScope {
        freeze()
        launch { spin(540f, 330, CubicBezierEasing(0.35f, 0f, 0.65f, 1f)) }
        val up = CardPose(y = -46f, scale = 1.5f)
        movePose(330, CardPose(scale = 0.8f) to 0f, up to 1f, easings = listOf(CubicBezierEasing(0.2f, 0.7f, 0.4f, 1f)))

        dim = 0f
        sinceWin = 0f
        frame = ++clock
        onFeel(Feel.Thump)
        thrown.throwSpades((60 * POP).roundToInt(), 950f)
        thrown.rain(width = 440f, top = -560f, down = 1_080f)
        launch { flash(150) }
        launch { kick(27 * POP, 560) }
        launch { animate(0f, 1f, animationSpec = tween(7_000, easing = EaseOut)) { share, _ -> rays = share } }
        launch {
            movePose(
                460,
                up to 0f,
                CardPose(y = 6f, scale = 0.86f, tilt = -2f) to 0.2f,
                CardPose(scale = 1.1f, tilt = 1f) to 0.48f,
                CardPose(scale = 0.98f) to 0.74f,
                CardPose() to 1f,
                easings = listOf(CubicBezierEasing(0.7f, 0f, 1f, 0.6f), EaseOut, LinearEasing, LinearEasing),
            )
        }
        pause(360)

        launch { animate(0f, 1f, animationSpec = tween(300, easing = Settle)) { share, _ -> settled = share } }
        launch { animate(0f, 1f, animationSpec = tween(300, easing = Settle)) { share, _ -> behind = share } }
        launch { animate(0f, 1f, animationSpec = tween(190, easing = LinearEasing)) { share, _ -> firstLine = share } }
        launch { animate(0f, 1f, animationSpec = tween(190, delayMillis = 150, easing = LinearEasing)) { share, _ -> secondLine = share } }
        pause(135)
        launch { kick(7 * POP, 200) }
        pause(150)
        onFeel(Feel.Thump)
        launch { kick(11 * POP, 260) }
        pause(520)
        animate(0f, 1f, animationSpec = tween(420, easing = Settle)) { share, _ -> sheet = share }
    }

    /** The same snap, but no blast. The light stays off and the page goes quiet. */
    private suspend fun lose() = coroutineScope {
        freeze()
        launch { spin(180f, 300, CubicBezierEasing(0.35f, 0f, 0.3f, 1f)) }
        launch {
            movePose(
                400,
                CardPose(scale = 0.8f) to 0f,
                CardPose(scale = 1.12f) to 0.5f,
                CardPose(scale = 0.97f) to 0.82f,
                CardPose() to 1f,
                easings = listOf(EaseOut, EaseOut, EaseOut),
            )
        }
        pause(300)
        launch { kick(4f, 180) }
        launch { animate(1f, 0f, animationSpec = tween(260)) { share, _ -> dim = share } }
        pause(120)
        launch { animate(0f, 1f, animationSpec = tween(420, easing = EaseOut)) { share, _ -> behind = share } }
        launch { animate(0f, 1f, animationSpec = tween(620, easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f))) { share, _ -> settled = share } }
        launch { animate(0f, 1f, animationSpec = tween(260, delayMillis = 90, easing = EaseOut)) { share, _ -> firstLine = share } }
        // First the news lands, and then the second chance slides out.
        pause(1_000)
        launch { animate(0f, 1f, animationSpec = tween(460, easing = CubicBezierEasing(0.3f, 1.3f, 0.5f, 1f))) { share, _ -> nextCard = share } }
        launch { animate(0f, 1f, animationSpec = tween(320)) { share, _ -> secondLine = share } }
        animate(0f, 1f, animationSpec = tween(520, delayMillis = 120, easing = Settle)) { share, _ -> sheet = share }
    }

    private suspend fun spin(degrees: Float, milliseconds: Int, easing: Easing) =
        animate(0f, degrees, animationSpec = tween(milliseconds, easing = easing)) { now, _ -> turn = now }

    /** Solid for a third of the time, and then it fades. */
    private suspend fun flash(milliseconds: Int) = animate(0f, 1f, animationSpec = tween(milliseconds, easing = LinearEasing)) { share, _ ->
        flash = POP * if (share < 0.35f) 1f else (1 - share) / 0.65f
    }

    /** A hard jolt back and forth that dies out quickly. */
    private suspend fun kick(size: Float, milliseconds: Int) {
        animate(0f, 1f, animationSpec = tween(milliseconds, easing = LinearEasing)) { share, _ ->
            val at = share * KICK.lastIndex
            val step = at.toInt().coerceAtMost(KICK.lastIndex - 1)
            fun place(index: Int) = Offset(KICK[index] * size * if (index % 2 == 0) 0.6f else -0.6f, KICK[index] * size)
            jolt = place(step) + (place(step + 1) - place(step)) * (at - step)
        }
        jolt = Offset.Zero
    }

    /** Goes through [stops], which each have the part of the time they're at. */
    private suspend fun movePose(milliseconds: Int, vararg stops: Pair<CardPose, Float>, easings: List<Easing>) =
        animate(0f, 1f, animationSpec = tween(milliseconds, easing = LinearEasing)) { share, _ ->
            val next = stops.indexOfFirst { it.second >= share && it.second > 0 }.let { if (it < 0) stops.lastIndex else it }
            val (from, start) = stops[next - 1]
            val (to, end) = stops[next]
            val easing = easings[(next - 1).coerceAtMost(easings.lastIndex)]
            pose = from.towards(to, easing.transform(((share - start) / (end - start)).coerceIn(0f, 1f)))
        }

    /** Waits on the same clock as the animations, so a test can run it as fast as it likes. */
    private suspend fun pause(milliseconds: Int) {
        Animatable(0f).animateTo(1f, tween(milliseconds, easing = LinearEasing))
    }

    private companion object {
        const val SHORTEST_HOLD = 1_000f
        const val LONGEST_HOLD = 2_800f
        const val LONGEST_FRAME = 50f

        /** As many as the trick ever has. */
        const val FULL_TRICK = 15
        const val WIN_BLASTS = Blast.LENGTH + SECOND_BLAST
        val KICK = listOf(0f, 1f, -0.78f, 0.6f, -0.44f, 0.28f, -0.16f, 0f)
        val Punch = CubicBezierEasing(0.1f, 0.8f, 0.3f, 1f)
        val Fall = CubicBezierEasing(0.6f, 0f, 0.9f, 0.6f)
        val Settle = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
    }
}

/** The blast behind the ace is blue first, and this much later rose. */
internal const val SECOND_BLAST = 150f
