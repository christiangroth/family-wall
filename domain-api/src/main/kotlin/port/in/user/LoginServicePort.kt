package de.chrgroth.familywall.domain.port.`in`.user

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.user.User

interface LoginServicePort {
  fun login(username: String, password: String): Either<DomainError, User>
}
