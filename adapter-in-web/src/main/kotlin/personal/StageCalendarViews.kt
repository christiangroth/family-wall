package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.model.planning.StageCalendar
import de.chrgroth.familywall.domain.model.planning.StageCalendarEntry
import de.chrgroth.familywall.domain.model.planning.StageCalendarEntryKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

data class StageCalendarEntryView(val kind: String, val cssClass: String, val time: String, val title: String, val source: String, val color: String)

data class StageCalendarDayView(val label: String, val isWeekend: Boolean, val isToday: Boolean, val entries: List<StageCalendarEntryView>)

/**
 * [isWeekGrid] renders the days in a grid of week rows (7 columns headed by [weekdays], starting with the stage's first weekday);
 * otherwise the days form an auto-wrapping grid of tiles.
 */
data class StageCalendarView(
  val stageLabel: String,
  val isWeekGrid: Boolean,
  val weekdays: List<String>,
  val days: List<StageCalendarDayView>,
  val undatedTasks: List<StageCalendarEntryView>,
  val failedSources: String,
)

private val dayFormatter = DateTimeFormatter.ofPattern("EE dd.MM.", Locale.GERMAN)
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private const val DAY_BOUNDARY = "…"
private const val DAYS_PER_WEEK = 7L

fun StageCalendar.toView(messages: PersonalMessages, today: LocalDate): StageCalendarView = StageCalendarView(
  stageLabel = stage.toView().label,
  isWeekGrid = isWeekAligned,
  weekdays = if (isWeekAligned) (0 until DAYS_PER_WEEK).map { stage.start.dayOfWeek.plus(it).getDisplayName(TextStyle.FULL, Locale.GERMAN) } else emptyList(),
  days = days.map { day ->
    StageCalendarDayView(
      label = day.date.format(dayFormatter),
      isWeekend = day.date.dayOfWeek == DayOfWeek.SATURDAY || day.date.dayOfWeek == DayOfWeek.SUNDAY,
      isToday = day.date == today,
      entries = day.entries.map { it.toView(messages) },
    )
  },
  undatedTasks = undatedTasks.map { it.toView(messages) },
  failedSources = failedSources.joinToString(", "),
)

private fun StageCalendarEntry.toView(messages: PersonalMessages) = StageCalendarEntryView(
  kind = kind.name,
  cssClass = "app-stage-calendar-" + kind.name.lowercase().replace('_', '-'),
  time = timeLabel(messages),
  title = if (kind == StageCalendarEntryKind.WORKING_TIME) messages.stageCalendarWorkingTimeLabel() else title,
  source = sourceName,
  color = color,
)

private fun StageCalendarEntry.timeLabel(messages: PersonalMessages): String = when {
  isAllDay && kind == StageCalendarEntryKind.TASK -> messages.stageCalendarDueLabel()
  isAllDay -> messages.stageCalendarAllDayLabel()
  kind == StageCalendarEntryKind.TASK -> start?.format(timeFormatter).orEmpty()
  else -> "${start.formatOr(DAY_BOUNDARY)}–${end.formatOr(DAY_BOUNDARY)}"
}

private fun LocalTime?.formatOr(fallback: String): String = this?.format(timeFormatter) ?: fallback
