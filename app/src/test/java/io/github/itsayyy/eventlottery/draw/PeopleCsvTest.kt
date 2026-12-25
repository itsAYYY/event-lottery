package io.github.itsayyy.eventlottery.draw

import com.google.firebase.Timestamp
import io.github.itsayyy.eventlottery.data.Entry
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeopleCsvTest {
    private val sixHoursBehind = ZoneOffset.ofHours(-6)
    private val accepted = Timestamp(Instant.parse("2027-01-08T00:30:00Z").epochSecond, 0)

    /** The lines under the header. */
    private fun rowsOf(vararg people: Entry) = people.toList().toCsv(sixHoursBehind).split("\r\n").drop(1).dropLast(1)

    private fun named(name: String) = Entry(name = name, email = "ana@example.com", answeredAt = accepted)

    @Test
    fun everyoneGetsALineWithTheOrganizersOwnTime() =
        assertEquals(listOf("Ana Osei,ana@example.com,2027-01-07 18:30"), rowsOf(named("Ana Osei")))

    @Test
    fun theFirstLineNamesTheColumns() =
        assertEquals("\uFEFFName,Email,Accepted\r\n", emptyList<Entry>().toCsv(sixHoursBehind))

    @Test
    fun aCommaInANameDoesNotStartANewColumn() =
        assertEquals(listOf("\"Osei, Ana\",ana@example.com,2027-01-07 18:30"), rowsOf(named("Osei, Ana")))

    @Test
    fun quotesInANameAreDoubled() =
        assertEquals(listOf("\"Ana \"\"Ace\"\" Osei\",ana@example.com,2027-01-07 18:30"), rowsOf(named("Ana \"Ace\" Osei")))

    @Test
    fun aNewLineInANameStaysInsideItsQuotes() =
        assertTrue(listOf(named("Ana\nOsei")).toCsv(sixHoursBehind).contains("\"Ana\nOsei\",ana@example.com"))

    @Test
    fun aNameThatIsAFormulaBecomesPlainText() =
        assertEquals(listOf("'=1+1,ana@example.com,2027-01-07 18:30"), rowsOf(named("=1+1")))

    @Test
    fun aFormulaInsideQuotesIsPlainTextToo() =
        assertEquals(
            listOf("\"'=HYPERLINK(\"\"http://a.b\"\",\"\"Ana\"\")\",ana@example.com,2027-01-07 18:30"),
            rowsOf(named("=HYPERLINK(\"http://a.b\",\"Ana\")")),
        )
}
