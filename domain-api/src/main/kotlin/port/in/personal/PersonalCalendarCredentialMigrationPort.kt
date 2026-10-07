package de.chrgroth.familywall.domain.port.`in`.personal

interface PersonalCalendarCredentialMigrationPort {

  /**
   * Encrypts every calendar password still stored in plain text (written before passwords were encrypted).
   * Idempotent: already encrypted passwords are not touched. Returns the number of migrated calendars.
   */
  fun encryptPlaintextPasswords(): Int
}
