package de.chrgroth.familywall.domain.port.out.user

import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.Username

interface UserRepositoryPort {
  fun findById(id: UserId): User?
  fun findByUsername(username: Username): User?
  fun findAll(): List<User>
  fun save(user: User)
  fun delete(id: UserId)
  fun backfillCreatedAtAndActive()
  fun backfillUserIds()
}
