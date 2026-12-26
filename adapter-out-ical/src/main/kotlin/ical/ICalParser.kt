package de.chrgroth.familywall.adapter.out.ical

import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * Minimal iCal (RFC 5545) parser covering exactly what this app needs: VEVENT SUMMARY/DTSTART/DTEND/RRULE/EXDATE and
 * VTODO SUMMARY/DTSTART/DUE/STATUS/COMPLETED/RRULE/EXDATE (Nextcloud task lists).
 *
 * Time zones:
 * - Date-times ending in `Z` are UTC.
 * - Date-times with a `TZID` parameter are local wall-clock times in that zone. IANA ids (e.g. `Europe/Berlin`, as exported by Nextcloud) are used directly,
 *   common Windows zone names (e.g. `W. Europe Standard Time`) are mapped to their IANA counterpart; any other unknown TZID falls back to the default zone.
 *   VTIMEZONE blocks are ignored – the zone rules come from the JDK's time zone database, not from the feed.
 * - Floating date-times (neither `Z` nor `TZID`) are local wall-clock times in the default zone (the system default unless passed explicitly).
 * - Date-only values (VALUE=DATE) are marked as all-day and carry no zone; they are represented as UTC midnight of that date.
 *
 * Recurring events (RRULE) are expanded into concrete occurrences rather than kept as a single far-away DTSTART.
 * To keep this cheap to recompute on every poll, only two kinds of occurrences are produced per series:
 * the last occurrence before the window start (the baseline, so a series never disappears just because its window is
 * empty) and every occurrence within the window. The window defaults to "now" plus [RECURRENCE_WINDOW_DAYS] days and can
 * be set explicitly, e.g. to a whole planning stage. Series are expanded in the zone of their start, so a weekly 19:00 event
 * stays at 19:00 local time across DST changes. Only FREQ=DAILY/WEEKLY/MONTHLY/YEARLY with a
 * plain BYDAY weekday list (no ordinals) is supported; anything fancier (BYMONTHDAY, BYSETPOS, SECONDLY, ...) falls
 * back to the original single, un-expanded occurrence.
 */
object ICalParser {

  private const val RECURRENCE_WINDOW_DAYS = 14L
  private const val MAX_OCCURRENCES = 10_000
  private val CLOSED_TASK_STATUSES = setOf("COMPLETED", "CANCELLED")

  private val dateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
  private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

  /** Common Windows time zone names (as sent by Outlook/Exchange) mapped to IANA ids. */
  private val windowsZoneIds = mapOf(
    "W. Europe Standard Time" to "Europe/Berlin",
    "Central Europe Standard Time" to "Europe/Budapest",
    "Central European Standard Time" to "Europe/Warsaw",
    "Romance Standard Time" to "Europe/Paris",
    "GMT Standard Time" to "Europe/London",
    "Greenwich Standard Time" to "Atlantic/Reykjavik",
    "E. Europe Standard Time" to "Europe/Chisinau",
    "FLE Standard Time" to "Europe/Kiev",
    "GTB Standard Time" to "Europe/Bucharest",
    "Russian Standard Time" to "Europe/Moscow",
    "UTC" to "UTC",
    "Eastern Standard Time" to "America/New_York",
    "Central Standard Time" to "America/Chicago",
    "Mountain Standard Time" to "America/Denver",
    "Pacific Standard Time" to "America/Los_Angeles",
  )

  private enum class Freq { DAILY, WEEKLY, MONTHLY, YEARLY }

  /** [until] is kept raw, as a floating UNTIL relates to the zone of the series start, which is only known on expansion. */
  private data class RecurrenceRule(val freq: Freq, val interval: Long, val count: Int?, val until: String?, val byDay: Set<DayOfWeek>?)

  /** A DATE or DATE-TIME value: local wall-clock time plus the zone it is meant in. Date-only values use UTC midnight. */
  private data class ICalDateTime(val local: LocalDateTime, val zone: ZoneId, val isDate: Boolean) {
    fun toInstant(): Instant = local.atZone(zone).toInstant()
  }

  /** One unfolded content line split into name, parameters (upper-case keys, unquoted values) and value. */
  private data class ContentLine(val name: String, val params: Map<String, String>, val value: String)

  fun parse(icalContent: String, now: Instant = Instant.now(), window: FetchWindow? = null, defaultZone: ZoneId = ZoneId.systemDefault()): List<FetchedICalEvent> {
    val effectiveWindow = window ?: defaultWindow(now)
    val events = mutableListOf<FetchedICalEvent>()
    var title: String? = null
    var start: ICalDateTime? = null
    var end: ICalDateTime? = null
    var rruleLine: String? = null
    var exdateLines = mutableListOf<ContentLine>()
    var description: String? = null
    var location: String? = null
    var url: String? = null
    var privateClass = false
    var customProperties = mutableMapOf<String, String>()
    var inEvent = false

    unfoldLines(icalContent).forEach { line ->
      when {
        line == "BEGIN:VEVENT" -> {
          inEvent = true
          title = null
          start = null
          end = null
          rruleLine = null
          exdateLines = mutableListOf()
          description = null
          location = null
          url = null
          privateClass = false
          customProperties = mutableMapOf()
        }

        line == "END:VEVENT" -> {
          inEvent = false
          val resolvedTitle = title
          val resolvedStart = start
          val resolvedEnd = end ?: resolvedStart
          if (resolvedTitle != null && resolvedStart != null && resolvedEnd != null) {
            val excluded = excludedInstants(exdateLines, resolvedStart.zone)
            events += eventOccurrences(resolvedTitle, resolvedStart, resolvedEnd.toInstant(), rruleLine, excluded, effectiveWindow)
              .map { it.copy(isAllDay = resolvedStart.isDate, description = description, location = location, url = url, isPrivate = privateClass, customProperties = customProperties.toMap()) }
          }
        }

        inEvent && line.startsWith("SUMMARY") -> title = valueOf(line)
        inEvent && line.startsWith("DTSTART") -> start = parseDateTime(line, defaultZone)
        inEvent && line.startsWith("DTEND") -> end = parseDateTime(line, defaultZone)
        inEvent && line.startsWith("RRULE") -> rruleLine = line
        inEvent && line.startsWith("EXDATE") -> exdateLines += parseContentLine(line)
        inEvent && line.startsWith("DESCRIPTION") -> description = valueOf(line)
        inEvent && line.startsWith("LOCATION") -> location = valueOf(line)
        inEvent && line.startsWith("URL") -> url = valueOf(line)
        inEvent && line.startsWith("CLASS") -> privateClass = valueOf(line).uppercase() in setOf("PRIVATE", "CONFIDENTIAL")
        inEvent && line.startsWith("X-") -> parseContentLine(line).let { customProperties[it.name.uppercase()] = it.value.unescape() }
      }
    }

    return events
  }

  /**
   * Parses open VTODOs: tasks with STATUS COMPLETED/CANCELLED or a COMPLETED timestamp are skipped. Recurring tasks are
   * expanded like events, anchored on DUE (or DTSTART when there is no DUE); tasks without any date are returned once,
   * undated.
   */
  fun parseTasks(icalContent: String, now: Instant = Instant.now(), window: FetchWindow? = null, defaultZone: ZoneId = ZoneId.systemDefault()): List<FetchedICalTask> {
    val effectiveWindow = window ?: defaultWindow(now)
    val tasks = mutableListOf<FetchedICalTask>()
    var title: String? = null
    var start: ICalDateTime? = null
    var due: ICalDateTime? = null
    var rruleLine: String? = null
    var exdateLines = mutableListOf<ContentLine>()
    var isCancelled = false
    var isCompletedStatus = false
    var description: String? = null
    var url: String? = null
    var privateClass = false
    var completed: Instant? = null
    var inTodo = false

    unfoldLines(icalContent).forEach { line ->
      when {
        line == "BEGIN:VTODO" -> {
          inTodo = true
          title = null
          start = null
          due = null
          rruleLine = null
          exdateLines = mutableListOf()
          isCancelled = false
          isCompletedStatus = false
          description = null
          url = null
          privateClass = false
          completed = null
        }

        line == "END:VTODO" -> {
          inTodo = false
          val resolvedTitle = title
          if (resolvedTitle != null && !isCancelled && (!isCompletedStatus || completed != null)) {
            val isAllDay = (due ?: start)?.isDate ?: false
            val occurrences = if (isCompletedStatus || completed != null) {
              listOf(FetchedICalTask(resolvedTitle, start?.toInstant(), due?.toInstant(), rruleLine != null, isAllDay, description, url, privateClass, completed))
            } else taskOccurrences(resolvedTitle, start, due, rruleLine, exdateLines, effectiveWindow)
            tasks += occurrences.map { it.copy(isAllDay = isAllDay, description = description, url = url, isPrivate = privateClass, completed = completed) }
          }
        }

        inTodo && line.startsWith("SUMMARY") -> title = valueOf(line)
        inTodo && line.startsWith("DTSTART") -> start = parseDateTime(line, defaultZone)
        inTodo && line.startsWith("DUE") -> due = parseDateTime(line, defaultZone)
        inTodo && line.startsWith("STATUS") -> {
          val status = valueOf(line)
          isCancelled = isCancelled || status == "CANCELLED"
          isCompletedStatus = isCompletedStatus || status == "COMPLETED"
        }
        inTodo && line.startsWith("COMPLETED") -> {
          isCompletedStatus = true
          completed = parseDateTime(line, defaultZone)?.toInstant()
        }
        inTodo && line.startsWith("DESCRIPTION") -> description = valueOf(line)
        inTodo && line.startsWith("URL") -> url = valueOf(line)
        inTodo && line.startsWith("CLASS") -> privateClass = valueOf(line).uppercase() in setOf("PRIVATE", "CONFIDENTIAL")
        inTodo && line.startsWith("RRULE") -> rruleLine = line
        inTodo && line.startsWith("EXDATE") -> exdateLines += parseContentLine(line)
      }
    }

    return tasks
  }

  private fun taskOccurrences(
    title: String,
    start: ICalDateTime?,
    due: ICalDateTime?,
    rruleLine: String?,
    exdateLines: List<ContentLine>,
    window: FetchWindow,
  ): List<FetchedICalTask> {
    val anchor = due ?: start
    if (rruleLine == null || anchor == null) {
      return listOf(FetchedICalTask(title, start?.toInstant(), due?.toInstant(), hasRecurrenceRule = rruleLine != null))
    }

    val anchorInstant = anchor.toInstant()
    val rule = parseRecurrenceRule(rruleLine)
    val excluded = excludedInstants(exdateLines, anchor.zone)
    val anchors = rule?.let { expandOccurrences(it, anchor, excluded, window.from, window.to) }.orEmpty().ifEmpty { listOf(anchorInstant) }
    val startOffset = start?.let { Duration.between(anchorInstant, it.toInstant()) }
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
    start: ICalDateTime,
    end: Instant,
    rruleLine: String?,
    excluded: Set<Instant>,
    window: FetchWindow,
  ): List<FetchedICalEvent> {
    val startInstant = start.toInstant()
    if (rruleLine == null) {
      return listOf(FetchedICalEvent(title, startInstant, end, hasRecurrenceRule = false))
    }

    val rule = parseRecurrenceRule(rruleLine)
    val duration = Duration.between(startInstant, end)
    val occurrenceStarts = rule?.let { expandOccurrences(it, start, excluded, window.from, window.to) }.orEmpty()

    val starts = occurrenceStarts.ifEmpty { listOf(startInstant) }
    return starts.map { occurrenceStart -> FetchedICalEvent(title, occurrenceStart, occurrenceStart.plus(duration), hasRecurrenceRule = true) }
  }

  /** Expands the series in the zone of its start, so occurrences keep their local wall-clock time across DST changes. */
  private fun expandOccurrences(
    rule: RecurrenceRule,
    start: ICalDateTime,
    excluded: Set<Instant>,
    windowStart: Instant,
    windowEnd: Instant,
  ): List<Instant> {
    val zone = start.zone
    val startDateTime = start.local
    val until = rule.until?.let { untilInstant(it, zone) }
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
        val candidateInstant = candidateDateTime.atZone(zone).toInstant()
        if (until != null && candidateInstant.isAfter(until)) {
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

  /**
   * UNTIL is UTC (`Z`), floating (then local in the series' zone) or a plain date (then inclusive up to the end of that day in the series' zone, which for
   * all-day series in UTC is the same as their midnight).
   */
  private fun untilInstant(rawUntil: String, seriesZone: ZoneId): Instant? {
    val until = parseDateTimeValue(rawUntil, tzid = null, defaultZone = seriesZone) ?: return null
    if (!until.isDate) {
      return until.toInstant()
    }
    return until.local.toLocalDate().plusDays(1).atStartOfDay(seriesZone).toInstant().minusNanos(1)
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
    val params = parseContentLine(line).value.split(";").mapNotNull { part ->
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
    val until = params["UNTIL"]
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

  /** Splits a content line at the first colon outside of quoted parameter values (quoted values may contain `:` and `;`). */
  private fun parseContentLine(line: String): ContentLine {
    var inQuotes = false
    val separators = mutableListOf<Int>()
    var valueStart = line.length
    for ((index, char) in line.withIndex()) {
      when {
        char == '"' -> inQuotes = !inQuotes
        !inQuotes && char == ';' -> separators += index
        !inQuotes && char == ':' -> {
          valueStart = index
          break
        }
      }
    }
    val bounds = listOf(-1) + separators + valueStart
    val segments = bounds.zipWithNext { from, to -> line.substring(from + 1, to) }
    val params = segments.drop(1).mapNotNull { param ->
      val separatorIndex = param.indexOf('=')
      if (separatorIndex < 0) null else param.substring(0, separatorIndex).uppercase() to param.substring(separatorIndex + 1).trim().removeSurrounding("\"")
    }.toMap()
    return ContentLine(segments.first(), params, if (valueStart < line.length) line.substring(valueStart + 1) else "")
  }

  private fun valueOf(line: String): String = parseContentLine(line).value.unescape()

  private fun String.unescape(): String = replace("\\,", ",").replace("\\;", ";").replace("\\n", "\n").replace("\\\\", "\\")

  private fun defaultWindow(now: Instant) = FetchWindow(now, now.plus(RECURRENCE_WINDOW_DAYS, ChronoUnit.DAYS))

  private fun parseDateTime(line: String, defaultZone: ZoneId): ICalDateTime? {
    val contentLine = parseContentLine(line)
    return parseDateTimeValue(contentLine.value, contentLine.params["TZID"], defaultZone)
  }

  /** EXDATE values without `Z`/TZID relate to the zone of the series start (RFC 5545), so they are resolved once that is known. */
  private fun excludedInstants(exdateLines: List<ContentLine>, seriesZone: ZoneId): Set<Instant> = exdateLines.flatMap { line ->
    line.value.split(",").mapNotNull { parseDateTimeValue(it, line.params["TZID"], seriesZone)?.toInstant() }
  }.toSet()

  private fun parseDateTimeValue(rawValue: String, tzid: String?, defaultZone: ZoneId): ICalDateTime? {
    val value = rawValue.trim()
    return try {
      when {
        value.endsWith("Z") -> ICalDateTime(LocalDateTime.parse(value.dropLast(1), dateTimeFormatter), ZoneOffset.UTC, isDate = false)
        value.contains("T") -> ICalDateTime(LocalDateTime.parse(value, dateTimeFormatter), resolveZone(tzid, defaultZone), isDate = false)
        else -> ICalDateTime(LocalDate.parse(value, dateFormatter).atStartOfDay(), ZoneOffset.UTC, isDate = true)
      }
    } catch (e: DateTimeParseException) {
      null
    }
  }

  /** IANA id, known Windows name, IANA id behind a path prefix (e.g. `/freeassociation.sourceforge.net/Europe/Berlin`), otherwise [defaultZone]. */
  private fun resolveZone(tzid: String?, defaultZone: ZoneId): ZoneId {
    if (tzid.isNullOrBlank()) return defaultZone
    val id = tzid.trim()
    val segments = id.split('/').filter { it.isNotBlank() }
    return zoneOrNull(id)
      ?: windowsZoneIds[id]?.let(::zoneOrNull)
      ?: (2..3).firstNotNullOfOrNull { count -> if (segments.size > count) zoneOrNull(segments.takeLast(count).joinToString("/")) else null }
      ?: defaultZone
  }

  private fun zoneOrNull(id: String): ZoneId? = try {
    ZoneId.of(id)
  } catch (e: DateTimeException) {
    null
  }
}
