package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.DayOfWeek
import java.time.LocalDate

@ApplicationScoped
class PlanningRhythmRepositoryAdapter(
  private val rhythmDocumentRepository: PlanningRhythmDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : PlanningRhythmRepositoryPort {

  override fun findByOwnerId(ownerId: UserId): PlanningRhythm? =
    mongoQueryMetrics.timed("planningRhythm.findByOwnerId") {
      rhythmDocumentRepository.findById(ownerId.value)?.toDomain()
    }

  override fun save(rhythm: PlanningRhythm) {
    mongoQueryMetrics.timed("planningRhythm.save") {
      rhythmDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, rhythm.ownerId.value),
        rhythm.toDocument(),
        ReplaceOptions().upsert(true),
      )
    }
  }

  private fun PlanningRhythmDocument.toDomain() = PlanningRhythm(
    ownerId = UserId(ownerId),
    unit = PlanningRhythmUnit.valueOf(unit),
    length = length,
    anchorDate = LocalDate.parse(anchorDate),
    startDay = DayOfWeek.valueOf(startDay),
    rules = PlanningRules(maxProjects = maxProjects, maxGoalsPerProject = maxGoalsPerProject),
  )

  private fun PlanningRhythm.toDocument() = PlanningRhythmDocument().also { doc ->
    doc.ownerId = ownerId.value
    doc.unit = unit.name
    doc.length = length
    doc.anchorDate = anchorDate.toString()
    doc.startDay = startDay.name
    doc.maxProjects = rules.maxProjects
    doc.maxGoalsPerProject = rules.maxGoalsPerProject
  }

  companion object {
    internal const val ID_FIELD = "_id"
  }
}
