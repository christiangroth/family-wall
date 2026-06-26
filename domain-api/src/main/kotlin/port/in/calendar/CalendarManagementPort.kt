package de.chrgroth.familywall.domain.port.`in`.calendar

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar

data class CalendarInput(
  val name: String,
  val icalUrl: String,
  val color: String,
  val authUsername: String?,
  val authPassword: String?,
  val filterRules: List<CalendarFilterRule>,
)

interface CalendarManagementPort {
  fun listCalendars(familyId: String, username: String): Either<DomainError, List<FamilyCalendar>>
  fun addCalendar(familyId: String, username: String, input: CalendarInput): Either<DomainError, FamilyCalendar>
  fun updateCalendar(familyId: String, username: String, calendarId: String, input: CalendarInput): Either<DomainError, FamilyCalendar>
  fun deleteCalendar(familyId: String, username: String, calendarId: String): Either<DomainError, Unit>
  fun getEvents(familyId: String, username: String, memberOnly: Boolean): Either<DomainError, List<CalendarEvent>>
  fun pollCalendar(calendarId: String): Either<DomainError, Unit>
  fun pollAllCalendars()
  fun testConnection(familyId: String, username: String, icalUrl: String): Either<DomainError, CalendarConnectionTestResult>
}
