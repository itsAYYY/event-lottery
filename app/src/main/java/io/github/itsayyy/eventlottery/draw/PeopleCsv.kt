package io.github.itsayyy.eventlottery.draw

import io.github.itsayyy.eventlottery.data.Entry
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The people who are going, as a CSV file that opens in Excel, Google Sheets and Numbers. [zone] is the
 * organizer's own time zone, because a spreadsheet can't work that out.
 */
fun List<Entry>.toCsv(zone: ZoneId): String {
    val header = listOf("Name", "Email", "Accepted")
    val rows = map { entry ->
        val accepted = entry.answeredAt?.toDate()?.toInstant()?.atZone(zone)?.format(DATE_AND_TIME).orEmpty()
        listOf(entry.name, entry.email, accepted)
    }
    // Every line ends the way the CSV standard asks for. The first character is invisible, and without it
    // Excel turns names like Élodie into nonsense.
    return (listOf(header) + rows).joinToString(separator = "", prefix = "\uFEFF") { cells ->
        cells.joinToString(separator = ",", postfix = "\r\n", transform = ::cell)
    }
}

/**
 * People choose their own names, and a spreadsheet runs anything that starts like a formula. The apostrophe
 * makes it plain text, as OWASP suggests: https://owasp.org/www-community/attacks/CSV_Injection
 */
private fun cell(text: String): String {
    val safe = if (text.firstOrNull() in FORMULA_STARTS) "'$text" else text
    val needsQuotes = safe.any { it in ",\"\r\n" }
    return if (needsQuotes) "\"${safe.replace("\"", "\"\"")}\"" else safe
}

private val FORMULA_STARTS = setOf('=', '+', '-', '@', '\t', '\r')

private val DATE_AND_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
