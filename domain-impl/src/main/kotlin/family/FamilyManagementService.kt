package de.chrgroth.familywall.domain.family

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.event.FamilyDeleted
import de.chrgroth.familywall.domain.model.event.FamilyMemberRemoved
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.family.FamilyManagementPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Event
import mu.KLogging
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class FamilyManagementService(
  private val familyRepository: FamilyRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val familyMemberRemoved: Event<FamilyMemberRemoved>,
  private val familyDeleted: Event<FamilyDeleted>,
) : FamilyManagementPort {

  override fun listFamilies(username: String): List<Family> {
    val user = findUser(username) ?: return emptyList()
    return familyRepository.findByMemberUserId(user.id)
      .filter { family -> family.isActiveMember(user) }
  }

  override fun listInvitations(username: String): List<Family> {
    val user = findUser(username) ?: return emptyList()
    return familyRepository.findByMemberUserId(user.id)
      .filter { family -> family.isInvitedMember(user) }
  }

  override fun getFamily(familyId: String, username: String): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (!family.isActiveMember(user)) {
      logger.warn { "Get family failed: $username is not an active member of family $familyId" }
      return FamilyError.NOT_MEMBER.left()
    }
    return family.right()
  }

  override fun createFamily(name: String, username: String): Either<DomainError, Family> {
    if (name.isBlank()) {
      logger.warn { "Create family failed: blank input from $username" }
      return FamilyError.BLANK_INPUT.left()
    }
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = name.trim(),
      ownerId = user.id,
      members = listOf(FamilyMember(userId = user.id, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)
    logger.info { "Family created: ${family.name} by $username" }
    return family.right()
  }

  override fun deleteFamily(familyId: String, username: String): Either<DomainError, Unit> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.ownerId != user.id) {
      logger.warn { "Delete family failed: $username is not the owner of family $familyId" }
      return FamilyError.NOT_OWNER.left()
    }
    familyRepository.delete(family.id)
    logger.info { "Family deleted: $familyId by $username" }
    familyDeleted.fire(FamilyDeleted(family.id))
    return Unit.right()
  }

  override fun inviteMember(familyId: String, username: String, inviteeUsername: String): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.ownerId != user.id) {
      logger.warn { "Invite member failed: $username is not the owner of family $familyId" }
      return FamilyError.NOT_OWNER.left()
    }
    if (inviteeUsername.isBlank()) {
      logger.warn { "Invite member failed: blank invitee username from $username" }
      return FamilyError.BLANK_INPUT.left()
    }
    val invitee = findUser(inviteeUsername) ?: return FamilyError.USER_NOT_FOUND.left()
    if (family.members.any { it.userId == invitee.id }) {
      logger.warn { "Invite member failed: $inviteeUsername is already a member of family $familyId" }
      return FamilyError.ALREADY_MEMBER.left()
    }
    val updatedFamily = family.copy(members = family.members + FamilyMember(userId = invitee.id, status = FamilyMemberStatus.INVITED))
    familyRepository.save(updatedFamily)
    logger.info { "Member invited: $inviteeUsername to family $familyId by $username" }
    return updatedFamily.right()
  }

  override fun removeMember(familyId: String, username: String, memberUsername: String): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.ownerId != user.id) {
      logger.warn { "Remove member failed: $username is not the owner of family $familyId" }
      return FamilyError.NOT_OWNER.left()
    }
    val member = findUser(memberUsername) ?: return FamilyError.USER_NOT_FOUND.left()
    if (member.id == family.ownerId) {
      logger.warn { "Remove member failed: cannot remove owner from family $familyId" }
      return FamilyError.CANNOT_REMOVE_OWNER.left()
    }
    if (family.members.none { it.userId == member.id }) {
      logger.warn { "Remove member failed: $memberUsername is not a member of family $familyId" }
      return FamilyError.MEMBER_NOT_FOUND.left()
    }
    val updatedFamily = family.copy(members = family.members.filterNot { it.userId == member.id })
    familyRepository.save(updatedFamily)
    logger.info { "Member removed: $memberUsername from family $familyId by $username" }
    familyMemberRemoved.fire(FamilyMemberRemoved(family.id, member.id))
    return updatedFamily.right()
  }

  override fun leaveFamily(familyId: String, username: String): Either<DomainError, Unit> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.ownerId == user.id) {
      logger.warn { "Leave family failed: owner cannot leave family $familyId" }
      return FamilyError.OWNER_CANNOT_LEAVE.left()
    }
    if (family.members.none { it.userId == user.id }) {
      logger.warn { "Leave family failed: $username is not a member of family $familyId" }
      return FamilyError.MEMBER_NOT_FOUND.left()
    }
    val updatedFamily = family.copy(members = family.members.filterNot { it.userId == user.id })
    familyRepository.save(updatedFamily)
    logger.info { "Member left family: $username from family $familyId" }
    familyMemberRemoved.fire(FamilyMemberRemoved(family.id, user.id))
    return Unit.right()
  }

  override fun acceptInvitation(familyId: String, username: String): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    val member = family.members.find { it.userId == user.id }
    if (member == null || member.status != FamilyMemberStatus.INVITED) {
      logger.warn { "Accept invitation failed: $username has no pending invitation to family $familyId" }
      return FamilyError.NOT_INVITED.left()
    }
    val updatedFamily = family.copy(
      members = family.members.map { if (it.userId == user.id) it.copy(status = FamilyMemberStatus.ACTIVE) else it },
    )
    familyRepository.save(updatedFamily)
    logger.info { "Invitation accepted: $username joined family $familyId" }
    return updatedFamily.right()
  }

  override fun declineInvitation(familyId: String, username: String): Either<DomainError, Unit> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    val member = family.members.find { it.userId == user.id }
    if (member == null || member.status != FamilyMemberStatus.INVITED) {
      logger.warn { "Decline invitation failed: $username has no pending invitation to family $familyId" }
      return FamilyError.NOT_INVITED.left()
    }
    val updatedFamily = family.copy(members = family.members.filterNot { it.userId == user.id })
    familyRepository.save(updatedFamily)
    logger.info { "Invitation declined: $username for family $familyId" }
    return Unit.right()
  }

  override fun setMemberEmoji(familyId: String, username: String, emoji: String?): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (!family.isActiveMember(user)) {
      logger.warn { "Set emoji failed: $username is not an active member of family $familyId" }
      return FamilyError.NOT_MEMBER.left()
    }
    val normalizedEmoji = emoji?.trim()?.takeIf { it.isNotBlank() }
    val updatedFamily = family.copy(
      members = family.members.map { if (it.userId == user.id) it.copy(emoji = normalizedEmoji) else it },
    )
    familyRepository.save(updatedFamily)
    logger.info { "Emoji set for $username in family $familyId" }
    return updatedFamily.right()
  }

  private fun findUser(username: String): User? = userRepository.findByUsername(Username(username))

  private fun Family.isActiveMember(user: User): Boolean =
    members.any { it.userId == user.id && it.status == FamilyMemberStatus.ACTIVE }

  private fun Family.isInvitedMember(user: User): Boolean =
    members.any { it.userId == user.id && it.status == FamilyMemberStatus.INVITED }

  companion object : KLogging()
}
