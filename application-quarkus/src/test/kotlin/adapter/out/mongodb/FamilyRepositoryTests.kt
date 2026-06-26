package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

@QuarkusTest
class FamilyRepositoryTests {

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Test
  fun `findById returns null when family does not exist`() {
    assertThat(familyRepository.findById(FamilyId(UUID.randomUUID().toString()))).isNull()
  }

  @Test
  fun `save creates family and findById retrieves it`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt",
      ownerId = ownerId,
      members = listOf(FamilyMember(userId = ownerId, emoji = "🙂", status = FamilyMemberStatus.ACTIVE)),
    )

    familyRepository.save(family)

    val found = familyRepository.findById(family.id)
    assertThat(found).isNotNull()
    assertThat(found!!.name).isEqualTo("Schmidt")
    assertThat(found.ownerId).isEqualTo(ownerId)
    assertThat(found.members).containsExactly(FamilyMember(userId = ownerId, emoji = "🙂", status = FamilyMemberStatus.ACTIVE))
  }

  @Test
  fun `save updates existing family`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val memberId = UserId(UUID.randomUUID().toString())
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt",
      ownerId = ownerId,
      members = listOf(FamilyMember(userId = ownerId, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    val updated = family.copy(
      name = "Schmidt-Mueller",
      members = family.members + FamilyMember(userId = memberId, status = FamilyMemberStatus.INVITED),
    )
    familyRepository.save(updated)

    val found = familyRepository.findById(family.id)!!
    assertThat(found.name).isEqualTo("Schmidt-Mueller")
    assertThat(found.members).hasSize(2)
    assertThat(found.members).anyMatch { it.userId == memberId && it.status == FamilyMemberStatus.INVITED }
  }

  @Test
  fun `findByMemberUserId returns families containing the user as member`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val otherOwnerId = UserId(UUID.randomUUID().toString())
    val sharedMemberId = UserId(UUID.randomUUID().toString())
    val family1 = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Family One",
      ownerId = ownerId,
      members = listOf(
        FamilyMember(userId = ownerId, status = FamilyMemberStatus.ACTIVE),
        FamilyMember(userId = sharedMemberId, status = FamilyMemberStatus.INVITED),
      ),
    )
    val family2 = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Family Two",
      ownerId = otherOwnerId,
      members = listOf(FamilyMember(userId = otherOwnerId, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family1)
    familyRepository.save(family2)

    val found = familyRepository.findByMemberUserId(sharedMemberId)

    assertThat(found.map { it.id }).containsExactly(family1.id)
  }

  @Test
  fun `delete removes the family`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val family = Family(
      id = FamilyId(UUID.randomUUID().toString()),
      name = "Schmidt",
      ownerId = ownerId,
      members = listOf(FamilyMember(userId = ownerId, status = FamilyMemberStatus.ACTIVE)),
    )
    familyRepository.save(family)

    familyRepository.delete(family.id)

    assertThat(familyRepository.findById(family.id)).isNull()
  }
}
