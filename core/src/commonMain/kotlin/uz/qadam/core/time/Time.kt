package uz.qadam.core.time

import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.onDay
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.yearMonth

// The calendar in the words of java.time, on top of a library that also runs on the iPhone.

/** Where the phone is right now. */
fun hereZone(): TimeZone = TimeZoneContext.System.currentTimeZone()

fun nowMs(): Long = Clock.System.now().toEpochMilliseconds()

/** The moment as the clock on the wall shows it. */
fun wallClock(ms: Long = nowMs(), zone: TimeZone = hereZone()): LocalDateTime =
    Instant.fromEpochMilliseconds(ms).toLocalDateTime(zone)

/** A time that was skipped when the clocks went forward is taken as if they had not. */
fun LocalDateTime.toMs(zone: TimeZone = hereZone()): Long =
    toInstant(zone, TransitionHandler.USE_OFFSET_BEFORE).toEpochMilliseconds()

fun LocalDate.Companion.now(): LocalDate = wallClock().date
fun LocalDate.Companion.of(year: Int, month: Int, day: Int): LocalDate = LocalDate(year, month, day)
fun LocalDate.Companion.ofEpochDay(day: Long): LocalDate = fromEpochDays(day)
fun LocalDate.toEpochDay(): Long = toEpochDays()
fun LocalDate.plusDays(days: Long): LocalDate = plus(days, DateTimeUnit.DAY)
fun LocalDate.minusDays(days: Long): LocalDate = minus(days, DateTimeUnit.DAY)
fun LocalDate.plusMonths(months: Long): LocalDate = plus(months, DateTimeUnit.MONTH)
fun LocalDate.isBefore(other: LocalDate): Boolean = this < other
fun LocalDate.isAfter(other: LocalDate): Boolean = this > other

fun LocalTime.Companion.now(): LocalTime = wallClock().time
fun LocalTime.Companion.of(hour: Int, minute: Int): LocalTime = LocalTime(hour, minute)

fun YearMonth.Companion.of(year: Int, month: Int): YearMonth = YearMonth(year, month)
fun YearMonth.Companion.from(date: LocalDate): YearMonth = date.yearMonth
fun YearMonth.atDay(day: Int): LocalDate = onDay(day)
