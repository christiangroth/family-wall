package de.chrgroth.familywall.domain.port.`in`.calendar

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityFilter
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendarOverview
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar

/**
 * [personalCalendarId] is only used when adding a reference; it cannot change afterwards. A blank [color] uses the
 * color of the personal calendar.
 */
data class CalendarInput(
  val personalCalendarId: String?,
  val color: String?,
  val visibilityFilters: List<CalendarVisibilityFilter>,
  val filterRules: List<CalendarFilterRule>,
)

interface CalendarManagementPort {
  fun listCalendars(familyId: String, username: String): Either<DomainError, List<FamilyCalendarOverview>>

  /** Personal calendars of the caller that can still be linked to the family. */
  fun listLinkableCalendars(familyId: String, username: String): Either<DomainError, List<PersonalCalendar>>
  fun addCalendar(familyId: String, username: String, input: CalendarInput): Either<DomainError, FamilyCalendar>
  fun updateCalendar(familyId: String, username: String, calendarId: String, input: CalendarInput): Either<DomainError, FamilyCalendar>
  fun deleteCalendar(familyId: String, username: String, calendarId: String): Either<DomainError, Unit>
  fun getEvents(familyId: String, username: String, memberOnly: Boolean): Either<DomainError, List<CalendarEvent>>

  /** Fetches the personal calendar once and distributes its events to every family referencing it. */
  fun pollPersonalCalendar(personalCalendarId: String): Either<DomainError, Unit>
  fun pollAllCalendars()
}
