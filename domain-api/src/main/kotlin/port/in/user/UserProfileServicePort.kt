package de.chrgroth.familywall.domain.port.`in`.user

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.user.DashboardTab
import de.chrgroth.familywall.domain.model.user.FontSize
import de.chrgroth.familywall.domain.model.user.User

interface UserProfileServicePort {
  fun getProfile(username: String): Either<DomainError, User>
  fun changeUsername(currentUsername: String, newUsername: String): Either<DomainError, User>
  fun changePassword(username: String, currentPassword: String, newPassword: String): Either<DomainError, User>
  fun changeDisplaySettings(username: String, visibleTabs: Set<DashboardTab>, fontSize: FontSize): Either<DomainError, User>
}
