package de.chrgroth.familywall.domain.personal

import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarCredentialMigrationPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging

@ApplicationScoped
@Suppress("Unused")
class PersonalCalendarCredentialMigrationService(
  private val calendarRepository: PersonalCalendarRepositoryPort,
  private val credentialEncryption: CalendarCredentialEncryption,
) : PersonalCalendarCredentialMigrationPort {

  override fun encryptPlaintextPasswords(): Int {
    val plaintextCalendars = calendarRepository.findAll().filter { it.authCredentials?.password is StoredPassword.LegacyPlaintext }
    var migrated = 0
    plaintextCalendars.forEach { calendar ->
      val credentials = calendar.authCredentials ?: return@forEach
      credentialEncryption.ensureEncrypted(credentials).fold(
        { error -> logger.warn { "Encrypting password of personal calendar ${calendar.id.value} failed: ${error.code}" } },
        { encrypted ->
          calendarRepository.save(calendar.copy(authCredentials = encrypted))
          migrated++
        },
      )
    }
    logger.info { "Calendar password encryption finished: $migrated of ${plaintextCalendars.size} migrated" }
    return migrated
  }

  companion object : KLogging()
}
