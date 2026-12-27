package de.chrgroth.familywall.domain.model.calendar

import java.time.Instant
import java.time.LocalDate

data class Agenda(val from: LocalDate, val to: LocalDate, val days: List<AgendaDay>)
data class AgendaDay(val date: LocalDate, val events: List<AgendaEvent>, val todoLists: List<AgendaTodoList>)
data class AgendaEvent(
  val start: Instant, val end: Instant, val allDay: Boolean, val title: String?, val description: String?,
  val location: String?, val url: String?, val calendarName: String, val calendarColor: String?, val privateItem: Boolean,
  /** The event is an occurrence of a series (RRULE). */
  val recurring: Boolean = false,
)
data class AgendaTodoList(val name: String, val optional: Boolean, val todos: List<AgendaTodo>, val color: String? = null)
data class AgendaTodo(
  val title: String?, val due: Instant?, val recurring: Boolean, val doneOnThatDay: Boolean, val overdue: Boolean,
  val description: String?, val url: String?, val listName: String, val optional: Boolean, val privateItem: Boolean,
  /** The due date has no time of day (iCal VALUE=DATE): [due] is only meaningful as a date. */
  val dueAllDay: Boolean = false,
)
