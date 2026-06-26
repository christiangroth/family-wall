package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class FamilyRepositoryAdapter(
  private val familyDocumentRepository: FamilyDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : FamilyRepositoryPort {

  override fun findById(id: FamilyId): Family? =
    mongoQueryMetrics.timed("family.findById") {
      familyDocumentRepository.findById(id.value)?.toDomain()
    }

  override fun findByMemberUserId(userId: UserId): List<Family> =
    mongoQueryMetrics.timed("family.findByMemberUserId") {
      familyDocumentRepository.find(MEMBERS_USER_ID_FIELD, userId.value).list().map { it.toDomain() }
    }

  override fun save(family: Family) {
    mongoQueryMetrics.timed("family.save") {
      val doc = family.toDocument()
      familyDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, family.id.value),
        doc,
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun delete(id: FamilyId) {
    mongoQueryMetrics.timed("family.delete") {
      familyDocumentRepository.mongoCollection().deleteOne(Filters.eq(ID_FIELD, id.value))
    }
  }

  private fun FamilyDocument.toDomain() = Family(
    id = FamilyId(id),
    name = name,
    ownerId = UserId(ownerId),
    members = members.map { FamilyMember(UserId(it.userId), it.emoji, FamilyMemberStatus.valueOf(it.status)) },
  )

  private fun Family.toDocument() = FamilyDocument().also { doc ->
    doc.id = id.value
    doc.name = name
    doc.ownerId = ownerId.value
    doc.members = members.map { member ->
      FamilyMemberDocument().also {
        it.userId = member.userId.value
        it.emoji = member.emoji
        it.status = member.status.name
      }
    }
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val MEMBERS_USER_ID_FIELD = "members.userId"
  }
}
