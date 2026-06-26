package de.chrgroth.familywall.domain.port.`in`.family

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.family.Family

interface FamilyManagementPort {
  fun listFamilies(username: String): List<Family>
  fun listInvitations(username: String): List<Family>
  fun getFamily(familyId: String, username: String): Either<DomainError, Family>
  fun createFamily(name: String, username: String): Either<DomainError, Family>
  fun deleteFamily(familyId: String, username: String): Either<DomainError, Unit>
  fun inviteMember(familyId: String, username: String, inviteeUsername: String): Either<DomainError, Family>
  fun removeMember(familyId: String, username: String, memberUsername: String): Either<DomainError, Family>
  fun leaveFamily(familyId: String, username: String): Either<DomainError, Unit>
  fun acceptInvitation(familyId: String, username: String): Either<DomainError, Family>
  fun declineInvitation(familyId: String, username: String): Either<DomainError, Unit>
  fun setMemberEmoji(familyId: String, username: String, emoji: String?): Either<DomainError, Family>
}
