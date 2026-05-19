package __BASE_PACKAGE__.domain.port.`in`.user

import arrow.core.Either
import __BASE_PACKAGE__.domain.error.DomainError
import __BASE_PACKAGE__.domain.model.user.User

interface UserProfileServicePort {
  fun getProfile(username: String): Either<DomainError, User>
  fun changeUsername(currentUsername: String, newUsername: String): Either<DomainError, User>
  fun changePassword(username: String, currentPassword: String, newPassword: String): Either<DomainError, User>
}
