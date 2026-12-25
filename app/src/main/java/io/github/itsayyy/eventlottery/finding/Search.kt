package io.github.itsayyy.eventlottery.finding

import io.github.itsayyy.eventlottery.data.Event
import java.text.Normalizer
import java.util.Locale

/**
 * The events that have every word someone [typed], in any order. It looks at the name, the description, the
 * place and who runs it. Events that match by name alone come first, because that's usually what people type.
 */
fun List<ListedEvent>.matching(typed: String): List<ListedEvent> {
    val words = typed.simplified().split(' ')
    return filter { it.event.searchText().hasAll(words) }
        .sortedByDescending { it.event.name.simplified().hasAll(words) }
}

private fun Event.searchText() = listOf(name, description, place, ownerName).joinToString("\n").simplified()

private fun String.hasAll(words: List<String>) = words.all { it in this }

/** Lower case and without accents, so "cafe" finds "Café". */
private fun String.simplified() = Normalizer.normalize(this, Normalizer.Form.NFD)
    .replace(accents, "")
    .lowercase(Locale.ROOT)

// Splitting é gives an e and a separate accent. This is the accent.
private val accents = Regex("\\p{Mn}+")
