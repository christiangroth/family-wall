package __BASE_PACKAGE__.domain.port.`in`.user

import arrow.core.Either
import __BASE_PACKAGE__.domain.error.DomainError
import __BASE_PACKAGE__.domain.model.user.User

interface LoginServicePort {
  fun login(username: String, password: String): Either<DomainError, User>
}
