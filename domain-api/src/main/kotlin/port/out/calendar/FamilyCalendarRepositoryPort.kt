package de.chrgroth.familywall.domain.port.out.calendar

import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.FamilyId

interface FamilyCalendarRepositoryPort {
  fun findById(id: CalendarId): FamilyCalendar?
  fun findByFamilyId(familyId: FamilyId): List<FamilyCalendar>
  fun findAll(): List<FamilyCalendar>
  fun save(calendar: FamilyCalendar)
  fun delete(id: CalendarId)
}
