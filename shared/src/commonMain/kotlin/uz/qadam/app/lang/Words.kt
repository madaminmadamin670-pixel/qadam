package uz.qadam.app.lang

import kotlin.math.pow
import kotlin.math.roundToLong
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import uz.qadam.app.data.Units
import uz.qadam.app.res.Res
import uz.qadam.app.res.Texts
import uz.qadam.core.Period
import uz.qadam.core.Span
import uz.qadam.core.time.wallClock

/** Numbers, distances and dates the way the chosen language writes them. */
class Words(val texts: Texts, private val units: Units, val hours24: Boolean) {
    private val english = texts.lang == Lang.ENGLISH
    private val space = if (english) ',' else '\u00A0'
    private val point = if (english) '.' else ','

    val distanceUnit: String get() = texts.string(if (units == Units.KM) Res.string.unit_km else Res.string.unit_mi)

    fun count(n: Int): String = grouped(n.toLong())
    fun count(n: Long): String = grouped(n)

    /** Distance without the unit: "4,4", or "1 020" when the tenths no longer matter. */
    fun distance(metres: Double): String {
        val value = metres / unitMetres()
        return if (value >= 100) grouped(value.roundToLong()) else decimal(value, 1)
    }

    fun distanceExact(metres: Double): String = decimal(metres / unitMetres(), 2)

    fun distanceWithUnit(metres: Double): String = "${distance(metres)}\u00A0$distanceUnit"

    /** Pace is stored per kilometre and shown per chosen unit, "12:40". */
    fun pace(secondsPerKm: Int?): String =
        if (secondsPerKm == null) "–" else clock((secondsPerKm * unitMetres() / 1000).toInt())

    val paceUnit: String get() = texts.string(Res.string.pace_unit, distanceUnit)

    /** 24:18, or 1:05:09 from an hour on. */
    fun clock(seconds: Int): String {
        val rest = "${two(seconds / 60 % 60)}:${two(seconds % 60)}"
        return if (seconds >= 3600) "${seconds / 3600}:$rest" else rest
    }

    /** "58 min" or "3 h 05 min". */
    fun duration(seconds: Int): String {
        val minutes = seconds / 60
        return if (minutes < 60) texts.string(Res.string.minutes, minutes) else texts.string(Res.string.hours_minutes, minutes / 60, minutes % 60)
    }

    fun weekday(date: LocalDate): String = texts.array(Res.array.weekdays)[date.dayOfWeek.isoDayNumber - 1]
    fun dayTitle(date: LocalDate): String =
        large(texts.string(Res.string.date_day_title, texts.array(Res.array.weekday_names)[date.dayOfWeek.isoDayNumber - 1], dayMonth(date)))
    fun dayMonth(date: LocalDate): String = large(texts.string(Res.string.date_day_month, date.day, texts.array(Res.array.month_names_of)[date.month.number - 1]))
    fun month(date: LocalDate): String = large(texts.string(Res.string.date_month, texts.array(Res.array.month_names)[date.month.number - 1], date.year))
    /** One letter or number under a bar of the year. */
    fun monthShort(date: LocalDate): String = texts.array(Res.array.months_short)[date.month.number - 1]
    fun fullDate(date: LocalDate): String = large(texts.string(Res.string.date_full, dayMonth(date), date.year))

    fun time(ms: Long): String = time(wallClock(ms).time)

    fun time(time: LocalTime): String =
        if (hours24) {
            "${two(time.hour)}:${two(time.minute)}"
        } else {
            "${(time.hour + 11) % 12 + 1}:${two(time.minute)} ${texts.string(if (time.hour < 12) Res.string.am else Res.string.pm)}"
        }

    fun period(period: Period): String = when (period.span) {
        Span.WEEK -> week(period.from, period.to)
        Span.MONTH -> month(period.from)
        Span.YEAR -> period.from.year.toString()
    }

    /** "21–27 декабря" and "December 21–27", or both months in full. */
    private fun week(from: LocalDate, to: LocalDate): String = when {
        from.month != to.month -> "${dayMonth(from)} – ${dayMonth(to)}"
        dayMonth(to).first().isDigit() -> "${from.day}–${dayMonth(to)}"
        else -> "${dayMonth(from)}–${to.day}"
    }

    private fun large(text: String) = text.replaceFirstChar { it.titlecaseChar() }
    private fun two(n: Int) = n.toString().padStart(2, '0')
    private fun unitMetres() = if (units == Units.KM) 1000.0 else 1609.344

    private fun decimal(value: Double, places: Int): String {
        val (whole, rest) = fixed(value, places).split('.')
        return grouped(whole.toLong()) + point + rest
    }

    private fun grouped(n: Long): String {
        val digits = n.toString()
        return buildString {
            digits.forEachIndexed { i, digit ->
                if (i > 0 && digits[i - 1] != '-' && (digits.length - i) % 3 == 0) append(space)
                append(digit)
            }
        }
    }
}

/** "4.38": always with a point and exactly [places] digits after it. Not for negative numbers. */
fun fixed(value: Double, places: Int): String {
    val scale = 10.0.pow(places).toLong()
    val all = (value * scale).roundToLong()
    return "${all / scale}.${(all % scale).toString().padStart(places, '0')}"
}
