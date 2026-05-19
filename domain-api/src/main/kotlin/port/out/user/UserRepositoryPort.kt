package __BASE_PACKAGE__.domain.port.out.user

import __BASE_PACKAGE__.domain.model.user.User
import __BASE_PACKAGE__.domain.model.user.UserId
import __BASE_PACKAGE__.domain.model.user.Username

interface UserRepositoryPort {
  fun findById(id: UserId): User?
  fun findByUsername(username: Username): User?
  fun findAll(): List<User>
  fun save(user: User)
  fun delete(id: UserId)
  fun backfillCreatedAtAndActive()
  fun backfillUserIds()
}
