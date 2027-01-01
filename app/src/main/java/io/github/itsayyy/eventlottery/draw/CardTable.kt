package io.github.itsayyy.eventlottery.draw

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.flow.first

/** The table is 412 wide and the cards on it reach down to 506, whatever the phone's size is. */
internal const val TABLE_WIDTH = 412f
internal const val TABLE_HEIGHT = 506f
private const val MIDDLE = TABLE_WIDTH / 2

/** One card on the table. It always moves towards where it should be, fast at first and then slower. */
internal class TableCard(var who: String, var layer: Int) {
    var x = MIDDLE
    var y = 560f
    var angle = 0f
    var size = 1f

    /** From 0 for the back to 1 for the front. */
    var flip = 0f

    /** How far a finger has pulled it out of its row. */
    var lift = 0f
    var row = 0
    var isDrawn = false

    /** Too small for initials, so it shows a spade. */
    var isTiny = false

    private var toX = x
    private var toY = y
    private var toAngle = 0f
    private var toFlip = 0f
    private var toSize = 1f
    private var speed = 11f
    private var delay = 0f

    fun goTo(x: Float, y: Float, angle: Float = 0f, size: Float = toSize, flip: Float = toFlip, speed: Float = 11f, delay: Float = 0f) {
        toX = x
        toY = y
        toAngle = angle
        toSize = size
        toFlip = flip
        this.speed = speed
        this.delay = delay
    }

    fun move(milliseconds: Float) {
        delay -= milliseconds
        if (delay > 0) return
        val share = 1 - exp(-milliseconds / 1_000 * speed)
        x += (toX - x) * share
        y += (toY - y) * share
        angle += (toAngle - angle) * share
        flip += (toFlip - flip) * share
        size += (toSize - size) * share
    }

    fun jumpThere() {
        x = toX
        y = toY
        angle = toAngle
        flip = toFlip
        size = toSize
        delay = 0f
        lift = 0f
    }

    val isMoving: Boolean
        get() = delay > 0 || lift > 0.1f || abs(toX - x) + abs(toY - y) > 0.3f || abs(toFlip - flip) > 0.01f || abs(toSize - size) > 0.004f
}

/** Where drawn cards land, and how big they are there. */
internal class Places(private val count: Int, private val columns: Int, rows: Int, val size: Float, val isTiny: Boolean, private val top: Float) {
    private val across: Float
    private val down: Float
    private val middleRow = (rows - 1) / 2f

    init {
        across = if (isTiny) (ROOM_ACROSS - SMALL_CARD_WIDTH * size) / max(1, columns - 1) else min(ROOM_ACROSS / columns, SMALL_CARD_WIDTH * size + 14)
        val gap = (across - SMALL_CARD_WIDTH * size).coerceIn(8f, 14f)
        down = min((ROOM_DOWN - top) / rows, SMALL_CARD_HEIGHT * size + gap)
    }

    fun of(index: Int): Offset {
        val row = index / columns
        val inThisRow = min(columns, count - row * columns)
        return Offset(
            MIDDLE + (index % columns - (inThisRow - 1) / 2f) * across,
            316.5f + top / 2 + (row - middleRow) * down,
        )
    }
}

private const val ROOM_ACROSS = 360f
private const val ROOM_DOWN = 348f
private const val SMALLEST = 0.4f

/**
 * The biggest cards that all fit on the table. Past about 80 they'd be too small for initials, so they overlap and show
 * a spade. [top] is room for words above them.
 */
internal fun placesFor(count: Int, top: Float = 0f): Places {
    val gap = if (count < 6) 10f else 5f
    val room = ROOM_DOWN - top
    fun sizeWith(columns: Int): Float {
        val rows = ceil(count / columns.toFloat())
        return minOf(2f, (ROOM_ACROSS / columns - gap) / SMALL_CARD_WIDTH, (room / rows - gap) / SMALL_CARD_HEIGHT)
    }
    // Full rows look better, so they win when it's close.
    val columns = (1..count).maxBy { sizeWith(it) * if (count % it == 0) 1.1f else 1f }
    val size = sizeWith(columns)
    if (size >= SMALLEST) return Places(count, columns, ceil(count / columns.toFloat()).toInt(), size, isTiny = false, top)
    val rows = floor(room / (SMALL_CARD_HEIGHT * SMALLEST + gap)).toInt()
    return Places(count, ceil(count / rows.toFloat()).toInt(), rows, SMALLEST, isTiny = true, top)
}

/** A row holds this many cards, and there are at most three. So everyone has a card until 144 people. */
private const val ROW = 48
private const val FULL_TABLE = ROW * 3
private const val ROW_GAP = 62f

/** More than this and a phone can't keep up. A draw that's bigger still counts every name. */
private const val MOST_CARDS = 240

/** A few people get bigger cards. From 30 up they're the normal size. */
private fun sizeInAFanOf(people: Int) = (1.6f - (people - 6) * 0.025f).coerceIn(1f, 1.6f)

private class Spot(val x: Float, val y: Float, val angle: Float)

/** Somewhere in a row of cards that's a slice of a big circle, like cards in a hand. */
private fun inTheFan(index: Int, count: Int, size: Float, down: Float): Spot {
    val half = min(142 - 50 * (size - 1), (count - 1) * 30 * size)
    val angle = if (count < 2) 0f else (index / (count - 1f) - 0.5f) * 2 * asin(half / CIRCLE)
    return Spot(MIDDLE + CIRCLE * sin(angle), CIRCLE_MIDDLE + down - CIRCLE * cos(angle), angle)
}

private const val CIRCLE = 460f
private const val CIRCLE_MIDDLE = 780f

private fun rowsFor(cards: Int) = min(3, ceil(cards / ROW.toFloat()).toInt())

private fun downOf(row: Int, rows: Int) = (row - (rows - 1) / 2f) * ROW_GAP - if (rows > 1) 6 else 0

/**
 * The cards on the draw's table: a fan that lifts under a finger, a shuffle, and a deal. It only shows what happened.
 * Who was picked comes from [DrawRepository], and is already saved by the time the first card turns.
 */
@Stable
internal class CardTable(
    /** Everyone who's waiting. Their cards lie face down, so it doesn't matter who has which one. */
    private val people: List<String>,
    /** How many will be drawn. */
    private val spots: Int,
    /** With a spot for everyone, nothing is left to chance, so there's no shuffle. */
    private val isForEveryone: Boolean,
    private val moves: Boolean,
    private val random: Random = Random.Default,
) {
    /** From the back to the front. */
    var cards: List<TableCard> = emptyList()
        private set

    /** Goes up with every frame that changes something, so the canvas knows when to draw again. */
    var frame by mutableFloatStateOf(0f)
        private set

    /** How many names have come out so far. */
    var drawn by mutableIntStateOf(0)
        private set

    /** How big a card is while it's in the fan. */
    val fanSize: Float

    /** How big a card is once it's drawn. */
    val drawnSize: Float get() = places.size

    private val places = placesFor(min(spots, MOST_CARDS).coerceAtLeast(1), top = if (isForEveryone) 74f else 0f)
    private var finger by mutableStateOf<Offset?>(null)
    private var isWaiting = true
    private var isSkipped = false

    /** Runs along the rows once at the start, to show that the cards can be touched. */
    private var hint = if (moves) 0f else -1f

    init {
        val count = min(people.size, max(FULL_TABLE, min(spots, MOST_CARDS)))
        cards = List(count) { TableCard(people[it], layer = it) }
        fanSize = sizeInAFanOf(count)
        cards.forEach {
            it.size = fanSize
            it.y = 560 + 40 * (fanSize - 1)
        }
        spread(speed = 9f, gap = (340f / max(1, count)).coerceIn(2.5f, 45f))
        if (!moves) cards.forEach(TableCard::jumpThere)
    }

    private val isBusy: Boolean get() = hint >= 0 || finger != null || cards.any(TableCard::isMoving)

    suspend fun keepMoving() {
        while (true) {
            snapshotFlow { frame to finger }.first { isBusy }
            var last = withFrameNanos { it }
            while (isBusy) {
                val now = withFrameNanos { it }
                // A long pause between frames counts as a short one, so nothing jumps.
                step(min(LONGEST_FRAME, (now - last) / 1_000_000f))
                last = now
            }
        }
    }

    internal fun step(milliseconds: Float) {
        val rows = rowsFor(cards.size)
        if (hint >= 0) {
            hint += milliseconds
            if (hint > 2_100 + (rows - 1) * 450) hint = -1f
        }
        val touched = finger?.let { rowUnder(it, rows) }
        val share = 1 - exp(-milliseconds / 45)
        cards.forEach { card ->
            // Only the row under the finger lifts, so each one answers by itself.
            val at = finger?.x?.takeIf { card.row == touched } ?: if (finger == null) hintAt(card.row) else null
            val high = if (!isWaiting || at == null) 0f else (if (rows > 1) 44 else 52) * exp(-((card.x - at) / 34).let { it * it })
            card.lift += (high - card.lift) * share
            card.move(milliseconds)
        }
        frame += milliseconds
    }

    private fun hintAt(row: Int): Float? {
        val time = hint - 700 - row * 450
        return if (hint >= 0 && time > 0 && time < 1_400) time / 1_400 * 520 - 50 else null
    }

    /** The front row that reaches as high as the finger. */
    private fun rowUnder(finger: Offset, rows: Int): Int {
        val across = finger.x.coerceIn(20f, 392f) - MIDDLE
        val edge = sqrt(CIRCLE * CIRCLE - across * across) + SMALL_CARD_HEIGHT / 2
        return (rows - 1 downTo 1).firstOrNull { finger.y >= CIRCLE_MIDDLE + downOf(it, rows) - edge } ?: 0
    }

    /** Null when the finger leaves the table. */
    fun touch(at: Offset?) {
        if (!isWaiting) return
        hint = -1f
        finger = at
    }

    private fun spread(speed: Float, gap: Float) {
        val rows = rowsFor(cards.size)
        val perRow = ceil(cards.size / max(1, rows).toFloat()).toInt()
        cards.forEachIndexed { index, card ->
            card.row = index / perRow
            val spot = inTheFan(index % perRow, perRow, fanSize, downOf(card.row, rows))
            card.goTo(spot.x, spot.y, spot.angle, fanSize, flip = 0f, speed, delay = index * gap)
        }
    }

    private fun around(width: Float) = (random.nextFloat() - 0.5f) * width

    private fun pile(y: Float, speed: Float, gap: Float = 0f) {
        val thickness = min(0.35f, 26f / cards.size)
        cards.forEachIndexed { index, card ->
            card.goTo(MIDDLE + around(3f), y - index * thickness, around(0.05f), speed = speed, delay = index * gap)
        }
        wake()
    }

    private fun wake() {
        frame += 1
    }

    /**
     * Shuffles until [picked] has the names, and then deals them one by one. Returns false when nobody was picked, and
     * then the cards are back in their fan.
     */
    suspend fun draw(picked: suspend () -> List<String>?, isPickedKnown: () -> Boolean): Boolean {
        isWaiting = false
        finger = null
        hint = -1f
        if (!moves) return finish(picked())

        pile(330f, speed = 14f, gap = min(3f, 144f / cards.size))
        rest(480)
        var rounds = 0
        while (!isSkipped && !isForEveryone && (rounds < ROUNDS || !isPickedKnown())) {
            shuffle()
            rounds++
        }
        val names = picked()
        if (names == null || isSkipped) return finish(names)

        pile(512f, speed = 15f)
        rest(260)
        // Slower for a few names and faster for a lot, so no draw drags on.
        val slow = if (isForEveryone) 90 else if (names.size < 6) 430 else 260
        val fast = (2_400 / names.size).coerceIn(14, 115)
        while (drawn < names.size && !isSkipped) {
            deal(names)
            rest(if (drawn < 4) slow else fast)
        }
        return finish(names)
    }

    private suspend fun shuffle() {
        val thickness = min(0.35f, 26f / cards.size)
        val half = cards.size / 2
        cards.forEachIndexed { index, card ->
            val isLeft = index < half
            card.goTo(if (isLeft) 104f else 308f, 330 - (if (isLeft) index else index - half) * thickness * 2, if (isLeft) 0.16f else -0.16f, speed = 18f)
        }
        wake()
        rest(230)
        val (left, right) = cards.take(half) to cards.drop(half)
        cards = left.zip(right).flatMap { (one, other) -> if (random.nextBoolean()) listOf(one, other) else listOf(other, one) } + right.drop(half)
        val gap = (336f / cards.size).coerceIn(2f, 34f)
        cards.forEachIndexed { index, card ->
            card.layer = index
            card.goTo(MIDDLE + around(3f), 338 - index * thickness, around(0.05f), speed = 22f, delay = index * gap)
        }
        wake()
        rest(430)
    }

    /** Turns over the next name. In a huge draw not everyone has a card, so one that's still face down becomes theirs. */
    private fun deal(names: List<String>) {
        val name = names[drawn]
        drawn++
        // In a draw with more names than fit, only some of them get a card.
        val place = ((drawn - 1).toLong() * min(names.size, MOST_CARDS) / names.size).toInt()
        val isNew = drawn == 1 || place != ((drawn - 2).toLong() * min(names.size, MOST_CARDS) / names.size).toInt()
        val card = (cards.firstOrNull { it.who == name && !it.isDrawn } ?: cards.firstOrNull { !it.isDrawn })?.takeIf { isNew } ?: return
        card.who = name
        card.isDrawn = true
        card.isTiny = places.isTiny
        card.layer = 1_000 + drawn
        val to = places.of(place)
        card.goTo(to.x, to.y, size = places.size, flip = 1f, speed = 10f)
        cards = cards.sortedBy { it.layer }
        wake()
    }

    /** Puts everything where it belongs at the end. */
    private fun finish(names: List<String>?): Boolean {
        if (names == null) {
            isWaiting = true
            isSkipped = false
            spread(speed = 9f, gap = 0f)
        } else {
            while (drawn < names.size) deal(names)
            cards.filterNot { it.isDrawn }.forEach { it.goTo(MIDDLE, 620f, speed = 9f) }
        }
        if (!moves) cards.forEach(TableCard::jumpThere)
        wake()
        return names != null
    }

    /** For coming back to a draw that's over, like after turning the phone. */
    fun showTheEnd(names: List<String>) {
        isWaiting = false
        hint = -1f
        finish(names)
        cards.forEach(TableCard::jumpThere)
    }

    /** Shows everyone who was picked right away. */
    fun skip() {
        isSkipped = true
    }

    private suspend fun rest(milliseconds: Int) {
        var left = milliseconds.toFloat()
        var last = withFrameNanos { it }
        while (left > 0 && !isSkipped) {
            val now = withFrameNanos { it }
            left -= (now - last) / 1_000_000f
            last = now
        }
    }

    private companion object {
        const val LONGEST_FRAME = 50f
        const val ROUNDS = 3
    }
}

/** For turning a card's angle into what the canvas wants. */
internal fun Float.toDegrees() = this * 180 / PI.toFloat()
