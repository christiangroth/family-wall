package de.chrgroth.familywall.domain.personal

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.TokenError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort

/** Reversible stand-in for the AES adapter, so tests can tell encrypted from plain values at a glance. */
class FakeTokenEncryption : TokenEncryptionPort {

  override fun encrypt(plaintext: String): Either<DomainError, String> = "$PREFIX$plaintext".right()

  override fun decrypt(ciphertext: String): Either<DomainError, String> =
    if (ciphertext.startsWith(PREFIX)) ciphertext.removePrefix(PREFIX).right() else TokenError.DECRYPTION_FAILED.left()

  companion object {
    private const val PREFIX = "enc:"

    fun credentialEncryption() = CalendarCredentialEncryption(FakeTokenEncryption())

    fun encryptedCredentials(username: String, password: String) = PersonalCalendarAuthCredentials(username, StoredPassword.Encrypted("$PREFIX$password"))
  }
}
