package de.chrgroth.familywall.adapter.out.ical

import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalTask
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * Minimal iCal (RFC 5545) parser covering exactly what this app needs: VEVENT SUMMARY/DTSTART/DTEND/RRULE/EXDATE and
 * VTODO SUMMARY/DTSTART/DUE/STATUS/COMPLETED/RRULE/EXDATE (Nextcloud task lists).
 * Floating and TZID date-times are interpreted as UTC – good enough for a first version, see ADR backlog.
 *
 * Recurring events (RRULE) are expanded into concrete occurrences rather than kept as a single far-away DTSTART.
 * To keep this cheap to recompute on every poll, only two kinds of occurrences are produced per series:
 * the last occurrence before the window start (the baseline, so a series never disappears just because its window is
 * empty) and every occurrence within the window. The window defaults to "now" plus [RECURRENCE_WINDOW_DAYS] days and can
 * be set explicitly, e.g. to a whole planning stage. Date-only values (VALUE=DATE) are marked as all-day. Only FREQ=DAILY/WEEKLY/MONTHLY/YEARLY with a
 * plain BYDAY weekday list (no ordinals) is supported; anything fancier (BYMONTHDAY, BYSETPOS, SECONDLY, ...) falls
 * back to the original single, un-expanded occurrence.
 */
object ICalParser {

  private const val RECURRENCE_WINDOW_DAYS = 14L
  private const val MAX_OCCURRENCES = 10_000
  private val CLOSED_TASK_STATUSES = setOf("COMPLETED", "CANCELLED")

  private val dateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
  private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

  private enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY }

  private data class RecurrenceRule(val freq: Freq, val interval: Long, val count: Int?, val until: Instant?, val byDay: Set<DayOfWeek>?)

  fun parse(icalContent: String, now: Instant = Instant.now(), window: FetchWindow? = null): List<FetchedICalEvent> {
    val effectiveWindow = window ?: defaultWindow(now)
    val events = mutableListOf<FetchedICalEvent>()
    var title: String? = null
    var isAllDay = false
    var start: Instant? = null
    var end: Instant? = null
    var rruleLine: String? = null
    var excluded = mutableSetOf<Instant>()
    var inEvent = false

    unfoldLines(icalContent).forEach { line ->
      when {
        line == "BEGIN:VEVENT" -> {
          inEvent = true
          title = null
          isAllDay = false
          start = null
          end = null
          rruleLine = null
          excluded = mutableSetOf()
        }

        line == "END:VEVENT" -> {
          inEvent = false
          val resolvedTitle = title
          val resolvedStart = start
          val resolvedEnd = end ?: resolvedStart
          if (resolvedTitle != null && resolvedStart != null && resolvedEnd != null) {
            events += eventOccurrences(resolvedTitle, resolvedStart, resolvedEnd, rruleLine, excluded, effectiveWindow).map { it.copy(isAllDay = isAllDay) }
          }
        }

        inEvent && line.startsWith("SUMMARY") -> title = valueOf(line)
        inEvent && line.startsWith("DTSTART") -> {
          start = parseDateTime(line)
          isAllDay = isDateOnly(line)
        }
        inEvent && line.startsWith("DTEND") -> end = parseDateTime(line)
        inEvent && line.startsWith("RRULE") -> rruleLine = line
        inEvent && line.startsWith("EXDATE") -> excluded += line.substringAfter(':').split(",").mapNotNull(::parseDateTimeValue)
      }
    }

    return events
  }

  /**
   * Parses open VTODOs: tasks with STATUS COMPLETED/CANCELLED or a COMPLETED timestamp are skipped. Recurring tasks are
   * expanded like events, anchored on DUE (or DTSTART when there is no DUE); tasks without any date are returned once,
   * undated.
   */
  fun parseTasks(icalContent: String, now: Instant = Instant.now(), window: FetchWindow? = null): List<FetchedICalTask> {
    val effectiveWindow = window ?: defaultWindow(now)
    val tasks = mutableListOf<FetchedICalTask>()
    var isAllDay = false
    var title: String? = null
    var start: Instant? = null
    var due: Instant? = null
    var rruleLine: String? = null
    var excluded = mutableSetOf<Instant>()
    var isClosed = false
    var inTodo = false

    unfoldLines(icalContent).forEach { line ->
      when {
        line == "BEGIN:VTODO" -> {
          inTodo = true
          title = null
          isAllDay = false
          start = null
          due = null
          rruleLine = null
          excluded = mutableSetOf()
          isClosed = false
        }

        line == "END:VTODO" -> {
          inTodo = false
          val resolvedTitle = title
          if (resolvedTitle != null && !isClosed) {
            tasks += taskOccurrences(resolvedTitle, start, due, rruleLine, excluded, effectiveWindow).map { it.copy(isAllDay = isAllDay) }
          }
        }

        inTodo && line.startsWith("SUMMARY") -> title = valueOf(line)
        inTodo && line.startsWith("DTSTART") -> start = parseDateTime(line)
        inTodo && line.startsWith("DUE") -> {
          due = parseDateTime(line)
          isAllDay = isDateOnly(line)
        }
        inTodo && line.startsWith("STATUS") -> isClosed = isClosed || valueOf(line) in CLOSED_TASK_STATUSES
        inTodo && line.startsWith("COMPLETED") -> isClosed = true
        inTodo && line.startsWith("RRULE") -> rruleLine = line
        inTodo && line.startsWith("EXDATE") -> excluded += line.substringAfter(':').split(",").mapNotNull(::parseDateTimeValue)
      }
    }

    return tasks
  }

  private fun taskOccurrences(
    title: String,
    start: Instant?,
    due: Instant?,
    rruleLine: String?,
    excluded: Set<Instant>,
    window: FetchWindow,
  ): List<FetchedICalTask> {
    val anchor = due ?: start
    if (rruleLine == null || anchor == null) {
      return listOf(FetchedICalTask(title, start, due, hasRecurrenceRule = rruleLine != null))
    }

    val rule = parseRecurrenceRule(rruleLine)
    val anchors = rule?.let { expandOccurrences(it, anchor, excluded, window.from, window.to) }.orEmpty().ifEmpty { listOf(anchor) }
    val startOffset = start?.let { Duration.between(anchor, it) }
    return anchors.map { occurrence ->
      FetchedICalTask(
        title = title,
        start = startOffset?.let { occurrence.plus(it) },
        due = due?.let { occurrence },
        hasRecurrenceRule = true,
      )
    }
  }

  private fun eventOccurrences(
    title: String,
    start: Instant,
    end: Instant,
    rruleLine: String?,
    excluded: Set<Instant>,
    window: FetchWindow,
  ): List<FetchedICalEvent> {
    if (rruleLine == null) {
      return listOf(FetchedICalEvent(title, start, end, hasRecurrenceRule = false))
    }

    val rule = parseRecurrenceRule(rruleLine)
    val duration = Duration.between(start, end)
    val occurrenceStarts = rule?.let { expandOccurrences(it, start, excluded, window.from, window.to) }.orEmpty()

    val starts = occurrenceStarts.ifEmpty { listOf(start) }
    return starts.map { occurrenceStart -> FetchedICalEvent(title, occurrenceStart, occurrenceStart.plus(duration), hasRecurrenceRule = true) }
  }

  private fun expandOccurrences(rule: RecurrenceRule, start: Instant, excluded: Set<Instant>, windowStart: Instant, windowEnd: Instant): List<Instant> {
    val zone = ZoneOffset.UTC
    val startDateTime = LocalDateTime.ofInstant(start, zone)
    var baseline: Instant? = null
    val window = mutableListOf<Instant>()
    var emitted = 0
    var periodIndex = 0

    while (emitted < MAX_OCCURRENCES) {
      val candidates = candidatesForPeriod(rule, startDateTime, periodIndex).sorted()
      if (candidates.isEmpty()) break

      var stop = false
      for (candidateDateTime in candidates) {
        if (candidateDateTime.isBefore(startDateTime)) continue
        val candidateInstant = candidateDateTime.toInstant(zone)
        if (rule.until != null && candidateInstant.isAfter(rule.until)) {
          stop = true
          break
        }
        if (rule.count != null && emitted >= rule.count) {
          stop = true
          break
        }
        emitted++
        if (candidateInstant !in excluded) {
          when {
            candidateInstant.isBefore(windowStart) -> baseline = candidateInstant
            !candidateInstant.isAfter(windowEnd) -> window += candidateInstant
          }
        }
        if (candidateInstant.isAfter(windowEnd)) {
          stop = true
          break
        }
      }
      if (stop) break
      periodIndex++
    }

    return (listOfNotNull(baseline) + window).distinct().sorted()
  }

  private fun candidatesForPeriod(rule: RecurrenceRule, startDateTime: LocalDateTime, periodIndex: Int): List<LocalDateTime> {
    val byDay = rule.byDay
    if (rule.freq == Freq.WEEKLY && byDay != null) {
      val weekMonday = startDateTime.toLocalDate().minusDays((startDateTime.dayOfWeek.value - 1).toLong()).plusWeeks(periodIndex.toLong() * rule.interval)
      return byDay.sortedBy { it.value }.map { day -> weekMonday.plusDays((day.value - 1).toLong()).atTime(startDateTime.toLocalTime()) }
    }
    val n = periodIndex.toLong() * rule.interval
    return listOf(
      when (rule.freq) {
        Freq.DAILY -> startDateTime.plusDays(n)
        Freq.WEEKLY -> startDateTime.plusWeeks(n)
        Freq.MONTHLY -> startDateTime.plusMonths(n)
        Freq.YEARLY -> startDateTime.plusYears(n)
      },
    )
  }

  private fun parseRecurrenceRule(line: String): RecurrenceRule? {
    val params = line.substringAfter(':').split(";").mapNotNull { part ->
      val separatorIndex = part.indexOf('=')
      if (separatorIndex < 0) null else part.substring(0, separatorIndex) to part.substring(separatorIndex + 1)
    }.toMap()

    val freq = when (params["FREQ"]) {
      "DAILY" -> Freq.DAILY
      "WEEKLY" -> Freq.WEEKLY
      "MONTHLY" -> Freq.MONTHLY
      "YEARLY" -> Freq.YEARLY
      else -> return null
    }
    val interval = params["INTERVAL"]?.toLongOrNull()?.takeIf { it > 0 } ?: 1L
    val count = params["COUNT"]?.toIntOrNull()
    val until = params["UNTIL"]?.let(::parseDateTimeValue)
    val byDayCodes = params["BYDAY"]?.split(",")
    if (byDayCodes != null && (freq != Freq.WEEKLY || byDayCodes.any { it.length != 2 })) {
      return null
    }
    val byDay = byDayCodes?.mapNotNull(::dayOfWeekOf)?.toSet()
    if (byDayCodes != null && (byDay == null || byDay.size != byDayCodes.size)) {
      return null
    }

    return RecurrenceRule(freq, interval, count, until, byDay)
  }

  private fun dayOfWeekOf(code: String): DayOfWeek? = when (code) {
    "MO" -> DayOfWeek.MONDAY
    "TU" -> DayOfWeek.TUESDAY
    "WE" -> DayOfWeek.WEDNESDAY
    "TH" -> DayOfWeek.THURSDAY
    "FR" -> DayOfWeek.FRIDAY
    "SA" -> DayOfWeek.SATURDAY
    "SU" -> DayOfWeek.SUNDAY
    else -> null
  }

  private fun unfoldLines(icalContent: String): List<String> {
    val rawLines = icalContent.split("\r\n", "\n")
    val unfolded = mutableListOf<String>()
    rawLines.forEach { line ->
      if ((line.startsWith(" ") || line.startsWith("\t")) && unfolded.isNotEmpty()) {
        unfolded[unfolded.lastIndex] = unfolded.last() + line.substring(1)
      } else {
        unfolded += line
      }
    }
    return unfolded
  }

  private fun valueOf(line: String): String = line.substringAfter(':').unescape()

  private fun String.unescape(): String = replace("\\,", ",").replace("\\;", ";").replace("\\n", "\n").replace("\\\\", "\\")

  private fun defaultWindow(now: Instant) = FetchWindow(now, now.plus(RECURRENCE_WINDOW_DAYS, ChronoUnit.DAYS))

  private fun isDateOnly(line: String): Boolean = !line.substringAfter(':').contains('T')

  private fun parseDateTime(line: String): Instant? = parseDateTimeValue(line.substringAfter(':'))

  private fun parseDateTimeValue(rawValue: String): Instant? {
    val value = rawValue.substringAfterLast(':')
    return try {
      when {
        value.endsWith("Z") -> LocalDateTime.parse(value.dropLast(1), dateTimeFormatter).toInstant(ZoneOffset.UTC)
        value.contains("T") -> LocalDateTime.parse(value, dateTimeFormatter).toInstant(ZoneOffset.UTC)
        else -> LocalDate.parse(value, dateFormatter).atStartOfDay().toInstant(ZoneOffset.UTC)
      }
    } catch (e: java.time.format.DateTimeParseException) {
      null
    }
  }
}
