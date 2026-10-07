package de.chrgroth.familywall.adapter.`in`.starter

import de.chrgroth.familywall.domain.port.`in`.personal.PersonalCalendarCredentialMigrationPort
import de.chrgroth.quarkus.starters.domain.Starter
import jakarta.enterprise.context.ApplicationScoped

/** One-time migration of calendar Basic-Auth passwords stored in plain text into their encrypted form (#104). */
@ApplicationScoped
@Suppress("Unused")
class CalendarPasswordEncryptionStarter(
  private val credentialMigration: PersonalCalendarCredentialMigrationPort,
) : Starter {

  override val id: String = "2026-10-encrypt-calendar-passwords"

  override fun execute() {
    credentialMigration.encryptPlaintextPasswords()
  }
}
