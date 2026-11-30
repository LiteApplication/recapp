package cz.recapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class RemindersParserTest {
    @Test
    fun absoluteDateIsReadAsDayMonthYear() {
        assertEquals("2026-03-30", RemindersParser.parseDate("30/03/2026"))
        assertEquals("2026-03-05", RemindersParser.parseDate("5/3/2026"))
    }

    @Test
    fun impossibleDatesAreRejected() {
        assertNull(RemindersParser.parseDate("31/02/2026"))
        assertNull(RemindersParser.parseDate("2026-03-30"))
        assertNull(RemindersParser.parseDate("tomorrow"))
    }

    @Test
    fun offsetCountsDaysFromTheRecordingDate() {
        val monday = LocalDate.of(2026, 3, 2)
        assertEquals("2026-03-05", RemindersParser.offsetDate(monday, 3)) // Thursday
        assertEquals("2026-03-31", RemindersParser.offsetDate(monday, 29))
        assertEquals("2026-03-01", RemindersParser.offsetDate(monday, -1))
    }

    private val monday = LocalDate.of(2026, 3, 2)
    private val sunday = LocalDate.of(2026, 3, 8)

    private fun date(text: String, day: Int?, on: LocalDate) = RemindersParser.resolveRelative(text, day, on)?.date

    @Test
    fun thisWeekdayIsTheFirstOneFromTodayOn() {
        assertEquals("2026-03-06", date("this friday", null, monday))
        assertEquals("2026-03-02", date("this monday", null, monday)) // today
        assertEquals("2026-03-13", date("this friday", null, sunday))
    }

    @Test
    fun nextWeekdayIsInTheFollowingWeek() {
        assertEquals("2026-03-13", date("next friday", null, monday))
        assertEquals("2026-03-09", date("next monday", null, monday))
        assertEquals("2026-03-09", date("Next Monday", null, sunday))
        assertEquals("2026-03-13", date("next friday", null, sunday)) // Sunday still belongs to the week before
        assertNull(RemindersParser.resolveRelative("next friday", null, monday)?.period)
    }

    @Test
    fun nextWeekMonthAndYearKeepTheirWords() {
        assertEquals(RemindersParser.RelativeDate("2026-03-09", "next week"), RemindersParser.resolveRelative("next week", null, monday))
        assertEquals(RemindersParser.RelativeDate("2026-04-01", "next month"), RemindersParser.resolveRelative("next month", null, monday))
        assertEquals(RemindersParser.RelativeDate("2027-01-01", "next year"), RemindersParser.resolveRelative("next year", null, monday))
    }

    @Test
    fun thisWeekMonthAndYearStartToday() {
        assertEquals(RemindersParser.RelativeDate("2026-03-02", "this week"), RemindersParser.resolveRelative("this week", null, monday))
        assertEquals(RemindersParser.RelativeDate("2026-03-02", "this month"), RemindersParser.resolveRelative("this month", null, monday))
        assertEquals(RemindersParser.RelativeDate("2026-03-02", "this year"), RemindersParser.resolveRelative("this year", null, monday))
    }

    @Test
    fun aDayOfTheMonthMakesItAPlainDate() {
        assertEquals(RemindersParser.RelativeDate("2026-04-15", null), RemindersParser.resolveRelative("next month", 15, monday))
        assertEquals(RemindersParser.RelativeDate("2026-04-30", null), RemindersParser.resolveRelative("next month", 31, monday)) // April has 30 days
        assertEquals(RemindersParser.RelativeDate("2026-03-20", null), RemindersParser.resolveRelative("this month", 20, monday))
    }

    @Test
    fun monthNamesMeanTheComingOne() {
        val december = LocalDate.of(2026, 12, 1)
        assertEquals(RemindersParser.RelativeDate("2027-01-01", "next January"), RemindersParser.resolveRelative("next January", null, december))
        assertEquals(RemindersParser.RelativeDate("2027-01-01", "this January"), RemindersParser.resolveRelative("this january", null, december))
        assertEquals(RemindersParser.RelativeDate("2027-01-15", null), RemindersParser.resolveRelative("next January", 15, december))
        // from March: this March is the current month, next March is a year later; July is still to come this year
        assertEquals(RemindersParser.RelativeDate("2026-03-02", "this March"), RemindersParser.resolveRelative("this March", null, monday))
        assertEquals(RemindersParser.RelativeDate("2027-03-01", "next March"), RemindersParser.resolveRelative("next March", null, monday))
        assertEquals(RemindersParser.RelativeDate("2026-07-01", "next July"), RemindersParser.resolveRelative("next July", null, monday))
    }

    @Test
    fun unknownRelativeWordsAreRejected() {
        assertNull(RemindersParser.resolveRelative("friday", null, monday))
        assertNull(RemindersParser.resolveRelative("next funday", null, monday))
        assertNull(RemindersParser.resolveRelative("last friday", null, monday))
    }

    @Test
    fun timesAreNormalisedAndChecked() {
        assertEquals("09:05", RemindersParser.parseTime("9:05"))
        assertEquals("15:00", RemindersParser.parseTime("15:00"))
        assertNull(RemindersParser.parseTime("25:00"))
        assertNull(RemindersParser.parseTime("3pm"))
    }
}
