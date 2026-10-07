package de.chrgroth.familywall.domain.port.out.personal

import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.user.UserId

interface PersonalCalendarRepositoryPort {
  fun findById(id: PersonalCalendarId): PersonalCalendar?
  fun findByOwnerId(ownerId: UserId): List<PersonalCalendar>
  fun findAll(): List<PersonalCalendar>
  fun save(calendar: PersonalCalendar)
  fun delete(id: PersonalCalendarId)
}
