package io.github.itsayyy.eventlottery.finding

import android.content.Context

/** Remembers on this phone whether someone ever joined a draw, because the first time gets the grand slam. */
class FirstJoin(context: Context) {
    private val notes = context.getSharedPreferences("first-join", Context.MODE_PRIVATE)

    /** True once, the first time it's asked. */
    fun isNow(): Boolean {
        val isFirst = !notes.getBoolean(HAPPENED, false)
        if (isFirst) notes.edit().putBoolean(HAPPENED, true).apply()
        return isFirst
    }

    private companion object {
        const val HAPPENED = "happened"
    }
}
