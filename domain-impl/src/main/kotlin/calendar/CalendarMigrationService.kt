package de.chrgroth.familywall.domain.calendar

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.LegacyFamilyCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.personal.CalendarCredentialEncryption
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
  private val credentialEncryption: CalendarCredentialEncryption,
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

      val source = findOrCreatePersonalCalendar(legacy, family.ownerId).getOrElse { error ->
        logger.warn { "Skipping legacy calendar ${legacy.id.value}: credentials could not be encrypted (${error.code})" }
        return@forEach
      }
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
  private fun findOrCreatePersonalCalendar(legacy: LegacyFamilyCalendar, ownerId: UserId): Either<DomainError, PersonalCalendar> {
    val existing = personalCalendarRepository.findByOwnerId(ownerId).find {
      it.kind == PersonalCalendarKind.EVENTS && it.icalUrl == legacy.icalUrl && it.hasCredentials(legacy.authCredentials)
    }
    if (existing != null) {
      return existing.right()
    }

    val created = PersonalCalendar(
      id = PersonalCalendarId(UUID.randomUUID().toString()),
      ownerId = ownerId,
      name = legacy.name,
      icalUrl = legacy.icalUrl,
      color = legacy.color,
      authCredentials = legacy.authCredentials?.let { credentialEncryption.encrypt(it).getOrElse { error -> return error.left() } },
      kind = PersonalCalendarKind.EVENTS,
    )
    personalCalendarRepository.save(created)
    return created.right()
  }

  // Stored passwords are encrypted with a random IV, so credentials can only be compared after decrypting them.
  private fun PersonalCalendar.hasCredentials(expected: CalendarAuthCredentials?): Boolean =
    authCredentials?.let { stored -> credentialEncryption.decrypt(stored).fold({ false }, { it == expected }) } ?: (expected == null)

  companion object : KLogging()
}
