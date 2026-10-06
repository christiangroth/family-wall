package de.chrgroth.familywall.domain.port.out.calendar

import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.LegacyFamilyCalendar
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId

/** Only returns calendars in the reference shape; [findLegacyCalendars] exposes not yet migrated ones. */
interface FamilyCalendarRepositoryPort {
  fun findById(id: CalendarId): FamilyCalendar?
  fun findByFamilyId(familyId: FamilyId): List<FamilyCalendar>
  fun findByPersonalCalendarId(personalCalendarId: PersonalCalendarId): List<FamilyCalendar>
  fun findAll(): List<FamilyCalendar>
  fun findLegacyCalendars(): List<LegacyFamilyCalendar>
  fun save(calendar: FamilyCalendar)
  fun delete(id: CalendarId)
}
