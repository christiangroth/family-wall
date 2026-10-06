package de.chrgroth.familywall.domain.family

import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.model.event.FamilyDeleted
import de.chrgroth.familywall.domain.model.event.FamilyMemberRemoved
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import jakarta.enterprise.event.Event
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class FamilyManagementServiceTests {

  private val familyRepository: FamilyRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val familyMemberRemoved: Event<FamilyMemberRemoved> = mockk(relaxed = true)
  private val familyDeleted: Event<FamilyDeleted> = mockk(relaxed = true)
  private val service = FamilyManagementService(familyRepository, userRepository, familyMemberRemoved, familyDeleted)

  private fun user(username: String) = User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  )

  private val owner = user("owner")
  private val member = user("member")
  private val stranger = user("stranger")

  private fun family(
    id: FamilyId = FamilyId(UUID.randomUUID().toString()),
    name: String = "Schmidt",
    ownerId: UserId = owner.id,
    members: List<FamilyMember> = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)),
  ) = Family(id = id, name = name, ownerId = ownerId, members = members)

  private fun mockUsers(vararg users: User) {
    users.forEach { every { userRepository.findByUsername(it.username) } returns it }
  }

  @Test
  fun `listFamilies returns only families where user is active member`() {
    val activeFamily = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)))
    val invitedFamily = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.INVITED)))
    mockUsers(owner)
    every { familyRepository.findByMemberUserId(owner.id) } returns listOf(activeFamily, invitedFamily)

    val result = service.listFamilies("owner")

    assertThat(result).containsExactly(activeFamily)
  }

  @Test
  fun `listInvitations returns only families where user is invited`() {
    val activeFamily = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE)))
    val invitedFamily = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.INVITED)))
    mockUsers(owner)
    every { familyRepository.findByMemberUserId(owner.id) } returns listOf(activeFamily, invitedFamily)

    val result = service.listInvitations("owner")

    assertThat(result).containsExactly(invitedFamily)
  }

  @Test
  fun `getFamily succeeds for active member`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.getFamily(f.id.value, "owner")

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()).isEqualTo(f)
  }

  @Test
  fun `getFamily fails when family not found`() {
    mockUsers(owner)
    every { familyRepository.findById(any()) } returns null

    val result = service.getFamily("unknown-id", "owner")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.FAMILY_NOT_FOUND)
  }

  @Test
  fun `getFamily fails when caller is not a member`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.getFamily(f.id.value, "stranger")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.NOT_MEMBER)
  }

  @Test
  fun `createFamily fails with blank name`() {
    val result = service.createFamily("   ", "owner")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.BLANK_INPUT)
  }

  @Test
  fun `createFamily succeeds and seeds owner as active member`() {
    mockUsers(owner)
    justRun { familyRepository.save(any()) }

    val result = service.createFamily("Schmidt", "owner")

    assertThat(result.isRight()).isTrue()
    val created = result.getOrNull()!!
    assertThat(created.name).isEqualTo("Schmidt")
    assertThat(created.ownerId).isEqualTo(owner.id)
    assertThat(created.members).containsExactly(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE))
    verify { familyRepository.save(created) }
  }

  @Test
  fun `deleteFamily fails when caller is not owner`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.deleteFamily(f.id.value, "stranger")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.NOT_OWNER)
  }

  @Test
  fun `deleteFamily succeeds for owner`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.delete(f.id) }

    val result = service.deleteFamily(f.id.value, "owner")

    assertThat(result.isRight()).isTrue()
    verify { familyRepository.delete(f.id) }
    verify { familyDeleted.fire(FamilyDeleted(f.id)) }
  }

  @Test
  fun `inviteMember fails when caller is not owner`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.inviteMember(f.id.value, "stranger", "member")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.NOT_OWNER)
  }

  @Test
  fun `inviteMember fails with blank invitee username`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.inviteMember(f.id.value, "owner", "  ")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.BLANK_INPUT)
  }

  @Test
  fun `inviteMember fails when invitee already a member`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE), FamilyMember(userId = member.id, status = FamilyMemberStatus.ACTIVE)))
    mockUsers(owner, member)
    every { familyRepository.findById(f.id) } returns f

    val result = service.inviteMember(f.id.value, "owner", "member")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.ALREADY_MEMBER)
  }

  @Test
  fun `inviteMember succeeds and adds invited member`() {
    val f = family()
    mockUsers(owner, member)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.inviteMember(f.id.value, "owner", "member")

    assertThat(result.isRight()).isTrue()
    val updated = result.getOrNull()!!
    assertThat(updated.members).anyMatch { it.userId == member.id && it.status == FamilyMemberStatus.INVITED }
  }

  @Test
  fun `removeMember fails for owner target`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.removeMember(f.id.value, "owner", "owner")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.CANNOT_REMOVE_OWNER)
  }

  @Test
  fun `removeMember fails when target is not a member`() {
    val f = family()
    mockUsers(owner, stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.removeMember(f.id.value, "owner", "stranger")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.MEMBER_NOT_FOUND)
  }

  @Test
  fun `removeMember succeeds for owner removing active member`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE), FamilyMember(userId = member.id, status = FamilyMemberStatus.ACTIVE)))
    mockUsers(owner, member)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.removeMember(f.id.value, "owner", "member")

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.members).noneMatch { it.userId == member.id }
    verify { familyMemberRemoved.fire(FamilyMemberRemoved(f.id, member.id)) }
  }

  @Test
  fun `leaveFamily fails for owner`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.leaveFamily(f.id.value, "owner")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.OWNER_CANNOT_LEAVE)
  }

  @Test
  fun `leaveFamily fails when caller is not a member`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.leaveFamily(f.id.value, "stranger")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.MEMBER_NOT_FOUND)
  }

  @Test
  fun `leaveFamily succeeds for non-owner member`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE), FamilyMember(userId = member.id, status = FamilyMemberStatus.ACTIVE)))
    mockUsers(member)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.leaveFamily(f.id.value, "member")

    assertThat(result.isRight()).isTrue()
    verify { familyRepository.save(match { updated -> updated.members.none { it.userId == member.id } }) }
    verify { familyMemberRemoved.fire(FamilyMemberRemoved(f.id, member.id)) }
  }

  @Test
  fun `acceptInvitation fails when no pending invitation`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.acceptInvitation(f.id.value, "stranger")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.NOT_INVITED)
  }

  @Test
  fun `acceptInvitation succeeds for invited member`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE), FamilyMember(userId = member.id, status = FamilyMemberStatus.INVITED)))
    mockUsers(member)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.acceptInvitation(f.id.value, "member")

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.members).anyMatch { it.userId == member.id && it.status == FamilyMemberStatus.ACTIVE }
  }

  @Test
  fun `declineInvitation fails when no pending invitation`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.declineInvitation(f.id.value, "stranger")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.NOT_INVITED)
  }

  @Test
  fun `declineInvitation succeeds for invited member`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE), FamilyMember(userId = member.id, status = FamilyMemberStatus.INVITED)))
    mockUsers(member)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.declineInvitation(f.id.value, "member")

    assertThat(result.isRight()).isTrue()
    verify { familyRepository.save(match { updated -> updated.members.none { it.userId == member.id } }) }
  }

  @Test
  fun `setMemberEmoji clears emoji on blank input`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, emoji = "😀", status = FamilyMemberStatus.ACTIVE)))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.setMemberEmoji(f.id.value, "owner", " ")

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.members.first { it.userId == owner.id }.emoji).isNull()
  }

  @Test
  fun `setMemberEmoji fails when caller is not an active member`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.setMemberEmoji(f.id.value, "stranger", "😀")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.NOT_MEMBER)
  }

  @Test
  fun `setMemberEmoji updates only the caller's own emoji`() {
    val f = family(members = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE), FamilyMember(userId = member.id, status = FamilyMemberStatus.ACTIVE)))
    mockUsers(member)
    every { familyRepository.findById(f.id) } returns f
    justRun { familyRepository.save(any()) }

    val result = service.setMemberEmoji(f.id.value, "member", "😀")

    assertThat(result.isRight()).isTrue()
    val updated = result.getOrNull()!!
    assertThat(updated.members.first { it.userId == member.id }.emoji).isEqualTo("😀")
    assertThat(updated.members.first { it.userId == owner.id }.emoji).isNull()
  }
}
