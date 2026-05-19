package __BASE_PACKAGE__.domain.port.out.user

import arrow.core.Either
import __BASE_PACKAGE__.domain.error.DomainError

interface TokenEncryptionPort {
  fun encrypt(plaintext: String): Either<DomainError, String>
  fun decrypt(ciphertext: String): Either<DomainError, String>
}
