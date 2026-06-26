package de.chrgroth.familywall.adapter.`in`.web.family

import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort

data class FamilyMemberView(val username: String, val emoji: String?, val status: String, val owner: Boolean)

data class FamilyView(val id: String, val name: String, val members: List<FamilyMemberView>, val currentUserIsOwner: Boolean)

data class InvitationView(val familyId: String, val familyName: String, val invitedBy: String)

fun Family.toView(userRepository: UserRepositoryPort, currentUsername: String): FamilyView {
  val ownerUsername = userRepository.findById(ownerId)?.username?.value ?: "?"
  return FamilyView(
    id = id.value,
    name = name,
    members = members.map { member ->
      val username = userRepository.findById(member.userId)?.username?.value ?: "?"
      FamilyMemberView(username, member.emoji, member.status.name, member.userId == ownerId)
    },
    currentUserIsOwner = ownerUsername == currentUsername,
  )
}

fun Family.toInvitationView(userRepository: UserRepositoryPort): InvitationView {
  val ownerUsername = userRepository.findById(ownerId)?.username?.value ?: "?"
  return InvitationView(familyId = id.value, familyName = name, invitedBy = ownerUsername)
}
