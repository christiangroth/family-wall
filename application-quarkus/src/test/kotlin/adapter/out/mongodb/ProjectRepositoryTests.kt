package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.util.UUID

@QuarkusTest
class ProjectRepositoryTests {

  @Inject
  lateinit var projectRepository: ProjectRepositoryPort

  private fun project(ownerId: UserId, parentId: ProjectId? = null) =
    Project(ProjectId(UUID.randomUUID().toString()), ownerId, parentId, "Projekt-${UUID.randomUUID()}", ProjectStatus.ACTIVE)

  @Test
  fun `save and findById keep parent and status`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val parent = project(ownerId)
    val child = project(ownerId, parent.id).copy(
      status = ProjectStatus.ARCHIVED,
      goals = listOf(
        ProjectGoal(ProjectGoalId("g1"), "Release 1.0", LocalDate.parse("2026-12-31")),
        ProjectGoal(ProjectGoalId("g2"), "Doku", null, ProjectGoalStatus.DONE),
      ),
    )

    projectRepository.save(parent)
    projectRepository.save(child)

    assertThat(projectRepository.findById(parent.id)).isEqualTo(parent)
    assertThat(projectRepository.findById(child.id)).isEqualTo(child)
  }

  @Test
  fun `findByOwnerId returns only projects of that owner`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val own = project(ownerId)
    projectRepository.save(own)
    projectRepository.save(project(UserId(UUID.randomUUID().toString())))

    assertThat(projectRepository.findByOwnerId(ownerId)).containsExactly(own)
  }

  @Test
  fun `deleteAll removes exactly the given projects`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val first = project(ownerId)
    val second = project(ownerId)
    val kept = project(ownerId)
    listOf(first, second, kept).forEach { projectRepository.save(it) }

    projectRepository.deleteAll(listOf(first.id, second.id))

    assertThat(projectRepository.findByOwnerId(ownerId)).containsExactly(kept)
  }
}
