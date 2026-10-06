package de.chrgroth.familywall.domain.calendar

import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.LegacyFamilyCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarMigrationPort
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class CalendarMigrationService(
  private val calendarRepository: FamilyCalendarRepositoryPort,
  private val personalCalendarRepository: PersonalCalendarRepositoryPort,
  private val eventRepository: CalendarEventRepositoryPort,
  private val familyRepository: FamilyRepositoryPort,
) : CalendarMigrationPort {

  override fun migrateLegacyFamilyCalendars(): Int {
    val legacyCalendars = calendarRepository.findLegacyCalendars()
    var migrated = 0
    legacyCalendars.forEach { legacy ->
      val family = familyRepository.findById(legacy.familyId)
      if (family == null) {
        logger.warn { "Dropping legacy calendar ${legacy.id.value}: family ${legacy.familyId.value} no longer exists" }
        calendarRepository.delete(legacy.id)
        eventRepository.deleteByCalendarId(legacy.id)
        return@forEach
      }

      val source = findOrCreatePersonalCalendar(legacy, family.ownerId)
      // Same id as before, so events already polled for this calendar keep pointing to it.
      calendarRepository.save(
        FamilyCalendar(
          id = legacy.id,
          familyId = legacy.familyId,
          personalCalendarId = source.id,
          color = legacy.color.takeIf { it != source.color },
          filterRules = legacy.filterRules,
        ),
      )
      migrated++
      logger.info { "Migrated legacy calendar ${legacy.id.value} of family ${legacy.familyId.value} to personal calendar ${source.id.value}" }
    }
    logger.info { "Legacy family calendar migration finished: $migrated of ${legacyCalendars.size} migrated" }
    return migrated
  }

  // Reuses a personal calendar the owner already linked with the same URL and credentials instead of duplicating it.
  private fun findOrCreatePersonalCalendar(legacy: LegacyFamilyCalendar, ownerId: UserId): PersonalCalendar {
    val existing = personalCalendarRepository.findByOwnerId(ownerId).find {
      it.kind == PersonalCalendarKind.EVENTS && it.icalUrl == legacy.icalUrl && it.authCredentials == legacy.authCredentials
    }
    if (existing != null) {
      return existing
    }

    val created = PersonalCalendar(
      id = PersonalCalendarId(UUID.randomUUID().toString()),
      ownerId = ownerId,
      name = legacy.name,
      icalUrl = legacy.icalUrl,
      color = legacy.color,
      authCredentials = legacy.authCredentials,
      kind = PersonalCalendarKind.EVENTS,
    )
    personalCalendarRepository.save(created)
    return created
  }

  companion object : KLogging()
}
