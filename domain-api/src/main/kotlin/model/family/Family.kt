package de.chrgroth.familywall.domain.model.family

import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class FamilyId(val value: String)

enum class FamilyMemberStatus {
  ACTIVE,
  INVITED,
}

data class FamilyMember(
  val userId: UserId,
  val emoji: String? = null,
  val status: FamilyMemberStatus,
)

data class Family(
  val id: FamilyId,
  val name: String,
  val ownerId: UserId,
  val members: List<FamilyMember>,
)
