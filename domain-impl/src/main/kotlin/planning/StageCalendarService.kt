package de.chrgroth.familywall.domain.planning

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StageCalendar
import de.chrgroth.familywall.domain.model.planning.StageCalendarDay
import de.chrgroth.familywall.domain.model.planning.StageCalendarEntry
import de.chrgroth.familywall.domain.model.planning.StageCalendarEntryKind
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.personal.CalendarCredentialEncryption
import de.chrgroth.familywall.domain.port.`in`.planning.StageCalendarPort
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.out.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

@ApplicationScoped
@Suppress("Unused")
class StageCalendarService(
  private val stagePlanning: StagePlanningPort,
  private val rhythmRepository: PlanningRhythmRepositoryPort,
  private val personalCalendarRepository: PersonalCalendarRepositoryPort,
  private val workingHoursRepository: WorkingHoursRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val icalFetch: ICalFetchPort,
  private val credentialEncryption: CalendarCredentialEncryption,
) : StageCalendarPort {

  /** Entries of one source, still to be placed on days. */
  private data class SourceEntries(val events: List<FetchedICalEvent> = emptyList(), val tasks: List<FetchedICalTask> = emptyList())

  override fun getStageCalendar(username: String, stageStart: LocalDate, today: LocalDate, zone: ZoneId): Either<DomainError, StageCalendar> {
    val user = userRepository.findByUsername(Username(username)) ?: return StagePlanningError.USER_NOT_FOUND.left()
    val overview = stagePlanning.getOverview(username, today).getOrElse { return it.left() }
    val stage = listOf(overview.current.stage, overview.next.stage).find { it.start == stageStart } ?: return StagePlanningError.STAGE_NOT_EDITABLE.left()
    val isWeekAligned = rhythmRepository.findByOwnerId(user.id)?.isWeekAligned ?: return StagePlanningError.NO_RHYTHM.left()

    // one day of margin on both sides, as all-day entries are UTC midnight dates while the calendar uses the user's zone
    val window = FetchWindow(stage.start.minusDays(1).atStartOfDay(zone).toInstant(), stage.endExclusive.plusDays(1).atStartOfDay(zone).toInstant())
    val failedSources = mutableListOf<String>()
    val entriesBySource = personalCalendarRepository.findByOwnerId(user.id).associateWith { source ->
      fetch(source, window).getOrElse {
        failedSources += source.name
        SourceEntries()
      }
    }

    val workingHours = workingHoursRepository.findByOwnerId(user.id) ?: WorkingHours(user.id)
    val days = stage.days().map { date ->
      val entries = entriesBySource.flatMap { (source, entries) ->
        entries.events.flatMap { it.entriesOn(date, source, zone) } + entries.tasks.mapNotNull { it.entryOn(date, source, zone) }
      } + workingHours.entriesOn(date)
      StageCalendarDay(date, entries.sortedWith(compareBy({ !it.isAllDay }, { it.start ?: LocalTime.MIN }, { it.title.lowercase() })))
    }
    val undatedTasks = entriesBySource.flatMap { (source, entries) ->
      entries.tasks.filter { it.due == null && it.start == null }.map { it.toEntry(source, isAllDay = true, start = null) }
    }
    logger.info { "Stage calendar ${stage.start} built for $username from ${entriesBySource.size} sources (${failedSources.size} failed)" }
    return StageCalendar(stage, days, undatedTasks, failedSources, isWeekAligned).right()
  }

  private fun fetch(source: PersonalCalendar, window: FetchWindow): Either<DomainError, SourceEntries> =
    credentialEncryption.decryptOptional(source.authCredentials).flatMap { credentials ->
      val username = credentials?.username
      val password = credentials?.password
      when (source.kind) {
        PersonalCalendarKind.EVENTS -> icalFetch.fetch(source.icalUrl, username, password, window).map { SourceEntries(events = it) }
        PersonalCalendarKind.TASKS -> icalFetch.fetchTasks(source.icalUrl, username, password, window).map { SourceEntries(tasks = it) }
      }
    }.onLeft { error -> logger.warn { "Stage calendar: fetching ${source.id.value} failed: ${error.code}" } }

  private fun Stage.days(): List<LocalDate> = generateSequence(start) { it.plusDays(1) }.takeWhile { it.isBefore(endExclusive) }.toList()

  // All-day values carry no time zone (the parser reads them as UTC midnight); timed values are shown in the user's zone.
  private fun FetchedICalEvent.entriesOn(date: LocalDate, source: PersonalCalendar, zone: ZoneId): List<StageCalendarEntry> {
    if (isAllDay) {
      val firstDay = start.atZone(ZoneOffset.UTC).toLocalDate()
      val endDay = end.atZone(ZoneOffset.UTC).toLocalDate()
      val lastDay = if (endDay.isAfter(firstDay)) endDay.minusDays(1) else firstDay
      return if (date in firstDay..lastDay) listOf(eventEntry(source, isAllDay = true)) else emptyList()
    }

    val startTime = start.atZone(zone)
    val endTime = end.atZone(zone)
    val dayStart = date.atStartOfDay(zone)
    val dayEnd = date.plusDays(1).atStartOfDay(zone)
    val overlaps = startTime.isBefore(dayEnd) && (endTime.isAfter(dayStart) || (start == end && !startTime.isBefore(dayStart)))
    if (!overlaps) {
      return emptyList()
    }
    return listOf(
      eventEntry(
        source,
        isAllDay = false,
        start = startTime.takeIf { !it.isBefore(dayStart) }?.toLocalTime(),
        end = endTime.takeIf { it.isBefore(dayEnd) }?.toLocalTime(),
      ),
    )
  }

  private fun FetchedICalEvent.eventEntry(source: PersonalCalendar, isAllDay: Boolean, start: LocalTime? = null, end: LocalTime? = null) =
    StageCalendarEntry(StageCalendarEntryKind.EVENT, title, source.name, source.color, isAllDay, start, end)

  private fun FetchedICalTask.entryOn(date: LocalDate, source: PersonalCalendar, zone: ZoneId): StageCalendarEntry? {
    val dueAt: Instant = due ?: start ?: return null
    val day = if (isAllDay) dueAt.atZone(ZoneOffset.UTC).toLocalDate() else dueAt.atZone(zone).toLocalDate()
    if (day != date) {
      return null
    }
    return toEntry(source, isAllDay, start = if (isAllDay) null else dueAt.atZone(zone).toLocalTime())
  }

  private fun FetchedICalTask.toEntry(source: PersonalCalendar, isAllDay: Boolean, start: LocalTime?) =
    StageCalendarEntry(StageCalendarEntryKind.TASK, title, source.name, source.color, isAllDay, start, null)

  private fun WorkingHours.entriesOn(date: LocalDate): List<StageCalendarEntry> = rangesOn(date.dayOfWeek).map { range ->
    StageCalendarEntry(StageCalendarEntryKind.WORKING_TIME, WORKING_TIME_TITLE, "", WORKING_TIME_COLOR, isAllDay = false, start = range.start, end = range.end)
  }

  companion object : KLogging() {
    // Placeholders only: the web layer renders working time entries with its own label and style.
    private const val WORKING_TIME_TITLE = ""
    private const val WORKING_TIME_COLOR = ""
  }
}
