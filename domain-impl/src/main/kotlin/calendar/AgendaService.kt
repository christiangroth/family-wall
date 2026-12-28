package de.chrgroth.familywall.domain.calendar

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.*
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@ApplicationScoped
class AgendaService(
  private val users: UserRepositoryPort,
  private val connections: NextcloudRepositoryPort,
  private val calendars: CalendarObjectsPort,
) : AgendaPort {
  override fun getAgenda(username: String, from: LocalDate, to: LocalDate): Either<DomainError, Agenda> {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    if (from.isAfter(to) || from.isBefore(today) || to.isAfter(today.plusDays(MAX_DAYS_AHEAD))) return NextcloudError.INVALID_AGENDA_RANGE.left()
    val user = users.findByUsername(Username(username)) ?: return NextcloudError.USER_NOT_FOUND.left()
    val connection = connections.find(user.id) ?: return NextcloudError.NOT_CONNECTED.left()
    val range = FetchWindow(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant())
    val assignments = connection.calendars.filter { it.role in INCLUDED_ROLES }
    val requests = assignments.associateWith { assignment ->
      FetchRequest(assignment.calendar.uri, if (assignment.role == CalendarRole.EVENTS) CalendarObjectKind.VEVENT else CalendarObjectKind.VTODO, range)
    }
    val loaded = when (val result = calendars.fetchAll(connection, requests.values.distinct())) {
      is Either.Left -> return result
      is Either.Right -> result.value
    }
    val fetched = requests.mapValues { (_, request) -> loaded[request].orEmpty() }
    val days = (0..from.until(to).days).map { offset ->
      val date = from.plusDays(offset.toLong())
      val events = mutableListOf<AgendaEvent>()
      val todos = mutableListOf<AgendaTodoList>()
      fetched.forEach { (assignment, objects) ->
        val privateCalendar = assignment.alwaysPrivate
        when (assignment.role) {
          CalendarRole.EVENTS -> objects.filterIsInstance<CalendarObject.Event>().map { it.value }
            .filter { it.occursOn(date, zone) }
            .forEach { event ->
              val privateItem = privateCalendar || event.isPrivate
              events += AgendaEvent(event.start, event.end, event.isAllDay, event.title.takeUnless { privateItem }, event.description.takeUnless { privateItem }, event.location.takeUnless { privateItem }, event.url.takeUnless { privateItem }, assignment.calendar.name, assignment.calendar.color, privateItem, event.hasRecurrenceRule)
            }
          CalendarRole.TODOS, CalendarRole.TODOS_OPTIONAL -> {
            val optional = assignment.role == CalendarRole.TODOS_OPTIONAL
            val items = objects.filterIsInstance<CalendarObject.Task>().map { it.value }
              .filter { task -> task.showsOn(date, today, zone) }
              .map { task ->
                val privateItem = privateCalendar || task.isPrivate
                AgendaTodo(task.title.takeUnless { privateItem }, task.due ?: task.start, task.hasRecurrenceRule, task.completed?.atZone(zone)?.toLocalDate() == date, date == today && task.due?.atZone(zone)?.toLocalDate()?.isBefore(today) == true && task.completed == null, task.description.takeUnless { privateItem }, task.url.takeUnless { privateItem }, assignment.calendar.name, optional, privateItem, task.isAllDay)
              }
            if (items.isNotEmpty()) todos += AgendaTodoList(assignment.calendar.name, optional, items, assignment.calendar.color)
          }
          else -> Unit
        }
      }
      AgendaDay(date, events, todos)
    }
    return Agenda(from, to, days).right()
  }

  // A completed task only shows on the day it was completed, never as open on its due day: iOS writes the completed copy of a recurring
  // reminder with the next due date, which would otherwise show the routine as open again on that day.
  private fun FetchedICalTask.showsOn(date: LocalDate, today: LocalDate, zone: ZoneId): Boolean {
    completed?.let { return it.atZone(zone).toLocalDate() == date }
    val dueDate = due?.atZone(zone)?.toLocalDate()
    return dueDate == date || (due == null && start?.atZone(zone)?.toLocalDate() == date) || (date == today && dueDate?.isBefore(today) == true)
  }

  // All-day events carry their dates as UTC midnight and an exclusive end (RFC 5545): compare dates, not instants, otherwise the
  // end date ("DTEND;VALUE=DATE:20261227" for an event up to the 26th) leaks into the next local day as 01:00.
  private fun FetchedICalEvent.occursOn(date: LocalDate, zone: ZoneId): Boolean =
    if (isAllDay) {
      val first = start.atZone(ZoneOffset.UTC).toLocalDate()
      val endExclusive = end.atZone(ZoneOffset.UTC).toLocalDate().let { if (it.isAfter(first)) it else first.plusDays(1) }
      !date.isBefore(first) && date.isBefore(endExclusive)
    } else {
      start < date.plusDays(1).atStartOfDay(zone).toInstant() && end > date.atStartOfDay(zone).toInstant()
    }

  private companion object {
    const val MAX_DAYS_AHEAD = 28L
    val INCLUDED_ROLES = setOf(CalendarRole.EVENTS, CalendarRole.TODOS, CalendarRole.TODOS_OPTIONAL)
  }
}
