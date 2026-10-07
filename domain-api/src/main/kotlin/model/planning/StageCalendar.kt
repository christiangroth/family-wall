package de.chrgroth.familywall.domain.model.planning

import java.time.LocalDate
import java.time.LocalTime

enum class StageCalendarEntryKind {
  EVENT,
  TASK,
  WORKING_TIME,
}

/**
 * One entry on one day of the stage calendar. [start]/[end] are null for all-day entries; for timed entries spanning
 * several days, [start] is null on following days and [end] is null on all but the last day.
 */
data class StageCalendarEntry(
  val kind: StageCalendarEntryKind,
  val title: String,
  val sourceName: String,
  val color: String,
  val isAllDay: Boolean,
  val start: LocalTime? = null,
  val end: LocalTime? = null,
)

data class StageCalendarDay(val date: LocalDate, val entries: List<StageCalendarEntry>)

/**
 * Read-only overview of a stage: everything from the personal calendars and task lists plus working hours, to judge
 * how much time is actually available. [failedSources] are the names of sources that could not be fetched.
 * [isWeekAligned] is true if the stage consists of whole weeks starting on its first day's weekday (see [PlanningRhythm.isWeekAligned]).
 */
data class StageCalendar(
  val stage: Stage,
  val days: List<StageCalendarDay>,
  val undatedTasks: List<StageCalendarEntry>,
  val failedSources: List<String>,
  val isWeekAligned: Boolean,
)
