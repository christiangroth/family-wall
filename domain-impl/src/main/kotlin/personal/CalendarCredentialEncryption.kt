package de.chrgroth.familywall.domain.personal

import arrow.core.Either
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import jakarta.enterprise.context.ApplicationScoped

/**
 * Keeps calendar Basic-Auth passwords encrypted at rest: passwords are encrypted before a personal calendar is stored and only
 * decrypted right before a calendar is fetched. Passwords stored before encryption was introduced are read as they are until
 * the one-time migration has encrypted them.
 */
@ApplicationScoped
class CalendarCredentialEncryption(
  private val tokenEncryption: TokenEncryptionPort,
) {

  fun encrypt(credentials: CalendarAuthCredentials): Either<DomainError, PersonalCalendarAuthCredentials> =
    tokenEncryption.encrypt(credentials.password).map { PersonalCalendarAuthCredentials(credentials.username, StoredPassword.Encrypted(it)) }

  /** Encrypts a legacy plaintext password; already encrypted credentials are returned unchanged. */
  fun ensureEncrypted(credentials: PersonalCalendarAuthCredentials): Either<DomainError, PersonalCalendarAuthCredentials> =
    when (val password = credentials.password) {
      is StoredPassword.Encrypted -> credentials.right()
      is StoredPassword.LegacyPlaintext -> encrypt(CalendarAuthCredentials(credentials.username, password.plaintext))
    }

  fun decrypt(credentials: PersonalCalendarAuthCredentials): Either<DomainError, CalendarAuthCredentials> =
    when (val password = credentials.password) {
      is StoredPassword.Encrypted -> tokenEncryption.decrypt(password.ciphertext).map { CalendarAuthCredentials(credentials.username, it) }
      is StoredPassword.LegacyPlaintext -> CalendarAuthCredentials(credentials.username, password.plaintext).right()
    }

  /** Decrypts optional credentials; `null` (no authentication) stays `null`. */
  fun decryptOptional(credentials: PersonalCalendarAuthCredentials?): Either<DomainError, CalendarAuthCredentials?> =
    credentials?.let { decrypt(it) } ?: null.right()
}
