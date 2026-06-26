package de.chrgroth.familywall.domain.port.out.calendar

import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.family.FamilyId
import java.time.Instant

interface CalendarEventRepositoryPort {
  fun findByFamilyId(familyId: FamilyId): List<CalendarEvent>
  fun replaceEventsForCalendar(calendarId: CalendarId, events: List<CalendarEvent>)
  fun deleteByCalendarId(calendarId: CalendarId)
  fun deleteEventsEndingBefore(cutoff: Instant)
}
