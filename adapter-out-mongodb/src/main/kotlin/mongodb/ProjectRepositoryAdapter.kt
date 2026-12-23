package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.Instant
import java.time.LocalDate

@ApplicationScoped
class ProjectRepositoryAdapter(
  private val projectDocumentRepository: ProjectDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : ProjectRepositoryPort {

  override fun findById(id: ProjectId): Project? =
    mongoQueryMetrics.timed("project.findById") {
      projectDocumentRepository.findById(id.value)?.toDomain()
    }

  override fun findByOwnerId(ownerId: UserId): List<Project> =
    mongoQueryMetrics.timed("project.findByOwnerId") {
      projectDocumentRepository.find(OWNER_ID_FIELD, ownerId.value).list().map { it.toDomain() }
    }

  override fun save(project: Project) {
    mongoQueryMetrics.timed("project.save") {
      projectDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, project.id.value),
        project.toDocument(),
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun deleteAll(ids: Collection<ProjectId>) {
    mongoQueryMetrics.timed("project.deleteAll") {
      projectDocumentRepository.mongoCollection().deleteMany(Filters.`in`(ID_FIELD, ids.map { it.value }))
    }
  }

  private fun ProjectDocument.toDomain() = Project(
    id = ProjectId(id),
    ownerId = UserId(ownerId),
    parentId = parentId?.let { ProjectId(it) },
    name = name,
    status = ProjectStatus.valueOf(status),
    goals = goals.orEmpty().map { goal ->
      ProjectGoal(
        id = ProjectGoalId(goal.id),
        text = goal.text,
        dueDate = goal.dueDate?.let { LocalDate.parse(it) },
        status = ProjectGoalStatus.valueOf(goal.status),
        doneAt = goal.doneAt?.let { Instant.parse(it) },
      )
    },
  )

  private fun Project.toDocument() = ProjectDocument().also { doc ->
    doc.id = id.value
    doc.ownerId = ownerId.value
    doc.parentId = parentId?.value
    doc.name = name
    doc.status = status.name
    doc.goals = goals.map { goal ->
      ProjectGoalDocument().also {
        it.id = goal.id.value
        it.text = goal.text
        it.dueDate = goal.dueDate?.toString()
        it.status = goal.status.name
        it.doneAt = goal.doneAt?.toString()
      }
    }
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val OWNER_ID_FIELD = "ownerId"
  }
}
