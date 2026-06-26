package de.chrgroth.familywall.domain.port.out.family

import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId

interface FamilyRepositoryPort {
  fun findById(id: FamilyId): Family?
  fun findByMemberUserId(userId: UserId): List<Family>
  fun save(family: Family)
  fun delete(id: FamilyId)
}
