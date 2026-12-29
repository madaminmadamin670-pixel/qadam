package uz.qadam.app

import android.text.format.DateFormat
import java.time.format.DateTimeFormatter
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaLocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import uz.qadam.app.data.Units
import uz.qadam.app.lang.Lang
import uz.qadam.app.lang.Words
import uz.qadam.app.lang.current
import uz.qadam.app.res.Texts
import uz.qadam.core.Period
import uz.qadam.core.Span
import uz.qadam.core.time.of
import uz.qadam.core.time.plusDays

/** Numbers, dates and times as each language writes them. */
@RunWith(RobolectricTestRunner::class)
class WordsTest {
    private val sunday = LocalDate.of(2026, 12, 27)
    private val newYear = Period(Span.WEEK, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3))
    private val week = Period(Span.WEEK, LocalDate.of(2026, 12, 21), sunday)
    private val month = Period(Span.MONTH, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
    private val year = Period(Span.YEAR, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))

    private fun spoken(language: String, units: Units = Units.KM): List<String> {
        RuntimeEnvironment.setQualifiers("+$language")
        val it = Words(app, units)
        return listOf(
            it.dayTitle(sunday), it.dayMonth(sunday), it.fullDate(sunday), it.period(week), it.period(newYear), it.period(month), it.period(year),
            it.weekday(sunday), it.count(1234567), it.distanceWithUnit(4380.0), it.distanceWithUnit(1_234_000.0), it.distanceExact(4384.0),
            "${it.pace(760)} ${it.paceUnit}", it.duration(58 * 60), it.duration(3 * 3600 + 5 * 60),
        ).map { it.replace('\u00A0', ' ').replace('\u202F', ' ') }
    }

    @Test
    fun uzbek() = assertEquals(
        listOf(
            "Yakshanba, 27-dekabr", "27-dekabr", "27-dekabr, 2026", "21–27-dekabr", "28-dekabr – 3-yanvar", "Dekabr, 2026", "2026",
            "Ya", "1 234 567", "4,4 km", "1 234 km", "4,38",
            "12:40 daq/km", "58 daq", "3 soat 05 daq",
        ),
        spoken("uz"),
    )

    @Test
    fun `uzbek in cyrillic letters`() = assertEquals(
        listOf(
            "Якшанба, 27 декабр", "27 декабр", "27 декабр, 2026", "21–27 декабр", "28 декабр – 3 январ", "Декабр, 2026", "2026",
            "Як", "1 234 567", "4,4 км", "1 234 км", "4,38",
            "12:40 дақ/км", "58 дақ", "3 соат 05 дақ",
        ),
        spoken("b+uz+Cyrl"),
    )

    @Test
    fun russian() = assertEquals(
        listOf(
            "Воскресенье, 27 декабря", "27 декабря", "27 декабря 2026 г.", "21–27 декабря", "28 декабря – 3 января", "Декабрь 2026 г.", "2026",
            "Вс", "1 234 567", "4,4 км", "1 234 км", "4,38",
            "12:40 мин/км", "58 мин", "3 ч 05 мин",
        ),
        spoken("ru"),
    )

    @Test
    fun `english, in miles`() = assertEquals(
        listOf(
            "Sunday, December 27", "December 27", "December 27, 2026", "December 21–27", "December 28 – January 3", "December 2026", "2026",
            "Su", "1,234,567", "2.7 mi", "767 mi", "2.72",
            "20:23 min/mi", "58 min", "3 h 05 min",
        ),
        spoken("en", Units.MILES),
    )

    /** The texts have words of their own for dates, because the iPhone spells some of them in another way. Android is right. */
    @Test
    fun `every day of the year is called what Android calls it`() {
        for (language in listOf("uz", "b+uz+Cyrl", "ru", "en")) {
            RuntimeEnvironment.setQualifiers("+$language")
            val words = Words(app, Units.KM)
            val locale = app.resources.configuration.locales[0]
            for (day in 0L..365L) {
                val date = LocalDate.of(2028, 1, 1).plusDays(day)
                fun android(skeleton: String) = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
                    .format(date.toJavaLocalDate()).replaceFirstChar { it.titlecase(locale) }.replace('\u202F', '\u00A0')
                assertEquals(
                    listOf(android("EEEEdMMMM"), android("dMMMM"), android("dMMMMy"), android("LLLLy")),
                    listOf(words.dayTitle(date), words.dayMonth(date), words.fullDate(date), words.month(date)),
                )
            }
        }
    }

    @Test
    fun `half of the day has a name where the clock has twelve hours`() {
        for ((language, times) in mapOf(
            "uz" to listOf("12:05 TO", "9:30 TO", "12:00 TK", "7:00 TK"), "b+uz+Cyrl" to listOf("12:05 ТО", "9:30 ТО", "12:00 ТК", "7:00 ТК"),
            "ru" to listOf("12:05 AM", "9:30 AM", "12:00 PM", "7:00 PM"), "en" to listOf("12:05 AM", "9:30 AM", "12:00 PM", "7:00 PM"),
        )) {
            RuntimeEnvironment.setQualifiers("+$language")
            val words = Words(Texts(Lang.current(app)), Units.KM, hours24 = false)
            assertEquals(times, listOf(LocalTime(0, 5), LocalTime(9, 30), LocalTime(12, 0), LocalTime(19, 0)).map(words::time))
        }
        assertEquals("09:05", Words(Texts(Lang.ENGLISH), Units.KM, hours24 = true).time(LocalTime(9, 5)))
    }

    @Test
    fun `clocks and missing values`() {
        val words = Words(app, Units.KM)
        assertEquals(listOf("00:00", "24:18", "1:05:09"), listOf(0, 24 * 60 + 18, 3909).map(words::clock))
        assertEquals("–", words.pace(null))
    }
}
