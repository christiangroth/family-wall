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

  /** One VTODO component as written in the feed; overrides of single occurrences carry a [recurrenceId] and share the [uid] of their series. */
  private data class TodoComponent(
    val uid: String?,
    val recurrenceId: ICalDateTime?,
    val title: String?,
    val start: ICalDateTime?,
    val due: ICalDateTime?,
    val rruleLine: String?,
    val exdateLines: List<ContentLine>,
    val isCancelled: Boolean,
    val isCompletedStatus: Boolean,
    val completed: Instant?,
    val description: String?,
    val url: String?,
    val isPrivate: Boolean,
  ) {
    val isAllDay: Boolean get() = (due ?: start)?.isDate ?: false

    /** Closed without a date to show it on: cancelled, or completed without a COMPLETED timestamp. */
    val isClosedUndated: Boolean get() = isCancelled || (isCompletedStatus && completed == null)
  }

  /**
   * Parses VTODOs. Non-recurring tasks: CANCELLED ones and ones completed without a COMPLETED timestamp are skipped, completed ones are returned once with
   * their completion (done-day semantics), open ones once. Tasks without any date are returned once, undated.
   *
   * Recurring tasks (RRULE) are expanded like events, anchored on DUE (or DTSTART when there is no DUE), and keep producing occurrences however they were
   * completed:
   * - A COMPLETED timestamp on the series itself (as the Nextcloud Tasks app writes it) completes only the occurrence due on the completion date; earlier
   *   occurrences count as handled and are dropped, later ones stay open. Without an occurrence on that date, a single undated done entry carries the
   *   completion, so the routine still shows as done on that day.
   * - Clients that advance DUE/DTSTART on completion simply expand from the new anchor.
   * - VTODO components with the same UID and a RECURRENCE-ID replace the matching occurrence (moved, completed or cancelled) instead of being listed as
   *   separate tasks. An override whose occurrence is not expanded is still returned when its own date or completion lies within the window.
   */
  fun parseTasks(icalContent: String, now: Instant = Instant.now(), window: FetchWindow? = null, defaultZone: ZoneId = ZoneId.systemDefault()): List<FetchedICalTask> {
    val effectiveWindow = window ?: defaultWindow(now)
    val components = parseTodoComponents(icalContent, defaultZone)
    val groups = components.withIndex().groupBy({ it.value.uid ?: "#${it.index}" }, { it.value })
    return groups.values.flatMap { group ->
      val master = group.firstOrNull { it.recurrenceId == null }
      val overrides = group.filter { it.recurrenceId != null }
      when {
        master == null -> overrides.flatMap { singleTask(it, recurring = true) }
        master.rruleLine == null -> group.flatMap { singleTask(it, recurring = false) }
        else -> recurringTasks(master, overrides, effectiveWindow, defaultZone)
      }
    }
  }

  private fun parseTodoComponents(icalContent: String, defaultZone: ZoneId): List<TodoComponent> {
    val components = mutableListOf<TodoComponent>()
    var current: TodoComponent? = null
    var nestedDepth = 0

    unfoldLines(icalContent).forEach { line ->
      val todo = current
      when {
        line == "BEGIN:VTODO" -> {
          current = TodoComponent(null, null, null, null, null, null, emptyList(), false, false, null, null, null, false)
          nestedDepth = 0
        }
        todo == null -> Unit
        line == "END:VTODO" -> {
          components += todo
          current = null
        }
        // Nested components (e.g. VALARM) carry their own DESCRIPTION/SUMMARY, which must not overwrite the task's.
        line.startsWith("BEGIN:") -> nestedDepth++
        line.startsWith("END:") -> nestedDepth--
        nestedDepth > 0 -> Unit
        else -> current = todo.withProperty(line, defaultZone)
      }
    }
    return components
  }

  private fun TodoComponent.withProperty(line: String, defaultZone: ZoneId): TodoComponent = when {
    line.startsWith("UID") -> copy(uid = valueOf(line))
    line.startsWith("RECURRENCE-ID") -> copy(recurrenceId = parseDateTime(line, defaultZone))
    line.startsWith("SUMMARY") -> copy(title = valueOf(line))
    line.startsWith("DTSTART") -> copy(start = parseDateTime(line, defaultZone))
    line.startsWith("DUE") -> copy(due = parseDateTime(line, defaultZone))
    line.startsWith("STATUS") -> valueOf(line).let { status ->
      copy(isCancelled = isCancelled || status == "CANCELLED", isCompletedStatus = isCompletedStatus || status == "COMPLETED")
    }
    line.startsWith("COMPLETED") -> copy(isCompletedStatus = true, completed = parseDateTime(line, defaultZone)?.toInstant())
    line.startsWith("DESCRIPTION") -> copy(description = valueOf(line))
    line.startsWith("URL") -> copy(url = valueOf(line))
    line.startsWith("CLASS") -> copy(isPrivate = valueOf(line).uppercase() in setOf("PRIVATE", "CONFIDENTIAL"))
    line.startsWith("RRULE") -> copy(rruleLine = line)
    line.startsWith("EXDATE") -> copy(exdateLines = exdateLines + parseContentLine(line))
    else -> this
  }

  private fun singleTask(todo: TodoComponent, recurring: Boolean, fallback: TodoComponent? = null): List<FetchedICalTask> {
    val title = todo.title ?: fallback?.title
    if (title == null || todo.isClosedUndated) return emptyList()
    return listOf(
      FetchedICalTask(
        title = title,
        start = todo.start?.toInstant(),
        due = todo.due?.toInstant(),
        hasRecurrenceRule = recurring,
        isAllDay = todo.isAllDay,
        description = todo.description ?: fallback?.description,
        url = todo.url ?: fallback?.url,
        isPrivate = todo.isPrivate || fallback?.isPrivate == true,
        completed = todo.completed,
      ),
    )
  }

  private fun recurringTasks(master: TodoComponent, overrides: List<TodoComponent>, window: FetchWindow, defaultZone: ZoneId): List<FetchedICalTask> {
    val title = master.title
    if (title == null || master.isCancelled) return overrides.flatMap { singleTask(it, recurring = true) }
    val template = FetchedICalTask(title, null, null, true, master.isAllDay, master.description, master.url, master.isPrivate)
    val anchor = master.due ?: master.start
    if (anchor == null) {
      return if (master.isCompletedStatus && master.completed == null) emptyList() else listOf(template.copy(completed = master.completed))
    }

    val occurrences = taskOccurrences(template, master.start, master.due, master.rruleLine, master.exdateLines, window)
    val overridden = overrides.associateWith { override -> occurrences.firstOrNull { it.matches(override.recurrenceId) } }
    val regular = completeOccurrences(occurrences - overridden.values.filterNotNull().toSet(), master.completed, defaultZone)
    val replaced = overridden.filter { (override, occurrence) -> occurrence != null || override.liesWithin(window) }.keys
      .flatMap { singleTask(it, recurring = true, fallback = master) }
    return (regular + replaced).sortedBy { it.due ?: it.start ?: it.completed }
  }

  /** Applies a completion of the whole series (see [parseTasks]) to its expanded [occurrences]. */
  private fun completeOccurrences(occurrences: List<FetchedICalTask>, completed: Instant?, defaultZone: ZoneId): List<FetchedICalTask> {
    if (completed == null) return occurrences
    val completionDate = completed.atZone(defaultZone).toLocalDate()
    val remaining = occurrences.filterNot { it.date(defaultZone)?.isBefore(completionDate) == true }
    val (onCompletionDate, later) = remaining.partition { it.date(defaultZone) == completionDate }
    val done = onCompletionDate.map { it.copy(completed = completed) }
      .ifEmpty { occurrences.firstOrNull()?.let { listOf(it.copy(start = null, due = null, isAllDay = false, completed = completed)) }.orEmpty() }
    return done + later
  }

  /** The local date an occurrence is due on; all-day values are UTC midnight and keep their calendar date. */
  private fun FetchedICalTask.date(defaultZone: ZoneId): LocalDate? = (due ?: start)?.atZone(if (isAllDay) ZoneOffset.UTC else defaultZone)?.toLocalDate()

  /** RECURRENCE-ID refers to the original DTSTART (or DUE, as some clients write it) of the occurrence it replaces. */
  private fun FetchedICalTask.matches(recurrenceId: ICalDateTime?): Boolean {
    val id = recurrenceId ?: return false
    if (id.isDate) {
      val idDate = id.local.toLocalDate()
      return listOfNotNull(due, start).any { it.atZone(ZoneOffset.UTC).toLocalDate() == idDate }
    }
    return id.toInstant().let { it == due || it == start }
  }

  private fun TodoComponent.liesWithin(window: FetchWindow): Boolean =
    listOfNotNull(due?.toInstant(), start?.toInstant(), completed).any { !it.isBefore(window.from) && !it.isAfter(window.to) }

  private fun taskOccurrences(
    template: FetchedICalTask,
    start: ICalDateTime?,
    due: ICalDateTime?,
    rruleLine: String?,
    exdateLines: List<ContentLine>,
    window: FetchWindow,
  ): List<FetchedICalTask> {
    val anchor = due ?: start
    if (rruleLine == null || anchor == null) {
      return listOf(template.copy(start = start?.toInstant(), due = due?.toInstant()))
    }

    val anchorInstant = anchor.toInstant()
    val rule = parseRecurrenceRule(rruleLine)
    val excluded = excludedInstants(exdateLines, anchor.zone)
    val anchors = rule?.let { expandOccurrences(it, anchor, excluded, window.from, window.to) }.orEmpty().ifEmpty { listOf(anchorInstant) }
    val startOffset = start?.let { Duration.between(anchorInstant, it.toInstant()) }
    return anchors.map { occurrence -> template.copy(start = startOffset?.let { occurrence.plus(it) }, due = due?.let { occurrence }) }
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
