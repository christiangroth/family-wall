package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StageGoal
import de.chrgroth.familywall.domain.model.planning.StageGoalId
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.planning.StagePlanRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDate

@ApplicationScoped
class StagePlanRepositoryAdapter(
  private val stagePlanDocumentRepository: StagePlanDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : StagePlanRepositoryPort {

  override fun findByOwnerId(ownerId: UserId): List<StagePlan> =
    mongoQueryMetrics.timed("stagePlan.findByOwnerId") {
      stagePlanDocumentRepository.find(OWNER_ID_FIELD, ownerId.value).list().map { it.toDomain() }
    }

  override fun save(plan: StagePlan) {
    mongoQueryMetrics.timed("stagePlan.save") {
      val doc = plan.toDocument()
      stagePlanDocumentRepository.mongoCollection().replaceOne(Filters.eq(ID_FIELD, doc.id), doc, ReplaceOptions().upsert(true))
    }
  }

  private fun StagePlanDocument.toDomain() = StagePlan(
    ownerId = UserId(ownerId),
    stage = Stage(LocalDate.parse(stageStart), LocalDate.parse(stageEndExclusive)),
    entries = entries.orEmpty().map { entry ->
      StagePlanEntry(
        projectId = ProjectId(entry.projectId),
        goals = entry.goals.orEmpty().map { StageGoal(StageGoalId(it.id), it.text) },
      )
    },
  )

  private fun StagePlan.toDocument() = StagePlanDocument().also { doc ->
    doc.id = "${ownerId.value}_${stage.start}"
    doc.ownerId = ownerId.value
    doc.stageStart = stage.start.toString()
    doc.stageEndExclusive = stage.endExclusive.toString()
    doc.entries = entries.map { entry ->
      StagePlanEntryDocument().also { entryDoc ->
        entryDoc.projectId = entry.projectId.value
        entryDoc.goals = entry.goals.map { goal ->
          StageGoalDocument().also {
            it.id = goal.id.value
            it.text = goal.text
          }
        }
      }
    }
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val OWNER_ID_FIELD = "ownerId"
  }
}
