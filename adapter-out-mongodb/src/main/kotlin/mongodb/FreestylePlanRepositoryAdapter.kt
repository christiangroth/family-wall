package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.plan.FreestylePlan
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluation
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvaluationMatchType
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEvent
import de.chrgroth.familywall.domain.model.plan.FreestylePlanEventId
import de.chrgroth.familywall.domain.model.plan.FreestylePlanId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.plan.FreestylePlanRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.DayOfWeek
import java.time.LocalTime

@ApplicationScoped
class FreestylePlanRepositoryAdapter(
  private val planDocumentRepository: FreestylePlanDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : FreestylePlanRepositoryPort {

  override fun findById(id: FreestylePlanId): FreestylePlan? =
    mongoQueryMetrics.timed("freestylePlan.findById") {
      planDocumentRepository.findById(id.value)?.toDomain()
    }

  override fun findByFamilyId(familyId: FamilyId): List<FreestylePlan> =
    mongoQueryMetrics.timed("freestylePlan.findByFamilyId") {
      planDocumentRepository.find(FAMILY_ID_FIELD, familyId.value).list().map { it.toDomain() }
    }

  override fun save(plan: FreestylePlan) {
    mongoQueryMetrics.timed("freestylePlan.save") {
      val doc = plan.toDocument()
      planDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, plan.id.value),
        doc,
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun delete(id: FreestylePlanId) {
    mongoQueryMetrics.timed("freestylePlan.delete") {
      planDocumentRepository.mongoCollection().deleteOne(Filters.eq(ID_FIELD, id.value))
    }
  }

  private fun FreestylePlanDocument.toDomain() = FreestylePlan(
    id = FreestylePlanId(id),
    familyId = FamilyId(familyId),
    name = name,
    weekCount = weekCount,
    dailyStart = LocalTime.parse(dailyStart),
    dailyEnd = LocalTime.parse(dailyEnd),
    weekdays = weekdays.map { DayOfWeek.valueOf(it) },
    events = events.map { it.toDomain() },
    evaluations = evaluations.map { it.toDomain() },
  )

  private fun FreestylePlanEventDocument.toDomain() = FreestylePlanEvent(
    id = FreestylePlanEventId(id),
    weekIndex = weekIndex,
    dayOfWeek = DayOfWeek.valueOf(dayOfWeek),
    start = LocalTime.parse(start),
    end = LocalTime.parse(end),
    title = title,
    color = color,
    memberIds = memberIds.map { UserId(it) },
  )

  private fun FreestylePlanEvaluationDocument.toDomain() = FreestylePlanEvaluation(
    id = FreestylePlanEvaluationId(id),
    label = label ?: title.orEmpty(),
    matchType = matchType?.let { FreestylePlanEvaluationMatchType.valueOf(it) } ?: FreestylePlanEvaluationMatchType.TEXT,
    matchValue = matchValue ?: title.orEmpty(),
  )

  private fun FreestylePlan.toDocument() = FreestylePlanDocument().also { doc ->
    doc.id = id.value
    doc.familyId = familyId.value
    doc.name = name
    doc.weekCount = weekCount
    doc.dailyStart = dailyStart.toString()
    doc.dailyEnd = dailyEnd.toString()
    doc.weekdays = weekdays.map { it.name }
    doc.events = events.map { it.toDocument() }
    doc.evaluations = evaluations.map { it.toDocument() }
  }

  private fun FreestylePlanEvent.toDocument() = FreestylePlanEventDocument().also { doc ->
    doc.id = id.value
    doc.weekIndex = weekIndex
    doc.dayOfWeek = dayOfWeek.name
    doc.start = start.toString()
    doc.end = end.toString()
    doc.title = title
    doc.color = color
    doc.memberIds = memberIds.map { it.value }
  }

  private fun FreestylePlanEvaluation.toDocument() = FreestylePlanEvaluationDocument().also { doc ->
    doc.id = id.value
    doc.label = label
    doc.matchType = matchType.name
    doc.matchValue = matchValue
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val FAMILY_ID_FIELD = "familyId"
  }
}
