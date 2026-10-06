package de.chrgroth.familywall.domain.project

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.project.descendantIdsOf
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class ProjectManagementServiceTests {

  private val projectRepository: ProjectRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val service = ProjectManagementService(projectRepository, userRepository)

  private val owner = User(UserId("owner"), Username("owner"), "hash", setOf(UserRole.USER), Instant.now())
  private val stranger = User(UserId("stranger"), Username("stranger"), "hash", setOf(UserRole.USER), Instant.now())

  // IT > Coding > Family-Wall, IT > Server, Musik
  private val it = Project(ProjectId("it"), owner.id, null, "IT")
  private val coding = Project(ProjectId("coding"), owner.id, it.id, "Coding")
  private val familyWall = Project(ProjectId("family-wall"), owner.id, coding.id, "Family-Wall")
  private val server = Project(ProjectId("server"), owner.id, it.id, "Server")
  private val music = Project(ProjectId("music"), owner.id, null, "Musik")
  private val projects = listOf(it, coding, familyWall, server, music)

  private val saved = slot<Project>()

  init {
    every { userRepository.findByUsername(owner.username) } returns owner
    every { userRepository.findByUsername(stranger.username) } returns stranger
    every { projectRepository.findByOwnerId(owner.id) } returns projects
    every { projectRepository.findByOwnerId(stranger.id) } returns emptyList()
    projects.forEach { project -> every { projectRepository.findById(project.id) } returns project }
    justRun { projectRepository.save(capture(saved)) }
  }

  @Test
  fun `descendantIdsOf returns the whole subtree without the project itself`() {
    assertThat(projects.descendantIdsOf(it.id)).containsExactlyInAnyOrder(coding.id, familyWall.id, server.id)
    assertThat(projects.descendantIdsOf(familyWall.id)).isEmpty()
  }

  @Test
  fun `should create root and child projects with trimmed name`() {
    assertThat(service.createProject("owner", "  Sport  ", null).isRight()).isTrue()
    assertThat(saved.captured.parentId).isNull()
    assertThat(saved.captured.name).isEqualTo("Sport")
    assertThat(saved.captured.ownerId).isEqualTo(owner.id)

    assertThat(service.createProject("owner", "Template App", coding.id.value).isRight()).isTrue()
    assertThat(saved.captured.parentId).isEqualTo(coding.id)
  }

  @Test
  fun `should reject blank, multi line, too long and duplicate sibling names`() {
    assertThat(service.createProject("owner", " ", null)).isEqualTo(ProjectError.BLANK_NAME.left())
    assertThat(service.createProject("owner", "a\nb", null)).isEqualTo(ProjectError.INVALID_NAME.left())
    assertThat(service.createProject("owner", "x".repeat(ProjectManagementService.MAX_NAME_LENGTH + 1), null)).isEqualTo(ProjectError.INVALID_NAME.left())
    assertThat(service.createProject("owner", "coding", it.id.value)).isEqualTo(ProjectError.DUPLICATE_NAME.left())
    verify(exactly = 0) { projectRepository.save(any()) }
  }

  @Test
  fun `should allow equal names below different parents`() {
    assertThat(service.createProject("owner", "Coding", music.id.value).isRight()).isTrue()
  }

  @Test
  fun `should reject parents of other users`() {
    assertThat(service.createProject("stranger", "Hack", it.id.value)).isEqualTo(ProjectError.INVALID_PARENT.left())
  }

  @Test
  fun `should rename project and keep its own name valid`() {
    assertThat(service.renameProject("owner", coding.id.value, "CODING").isRight()).isTrue()
    assertThat(saved.captured.name).isEqualTo("CODING")
    assertThat(service.renameProject("owner", coding.id.value, "Server")).isEqualTo(ProjectError.DUPLICATE_NAME.left())
  }

  @Test
  fun `should move project to another parent and to the root`() {
    assertThat(service.moveProject("owner", familyWall.id.value, music.id.value).isRight()).isTrue()
    assertThat(saved.captured.parentId).isEqualTo(music.id)

    assertThat(service.moveProject("owner", coding.id.value, null).isRight()).isTrue()
    assertThat(saved.captured.parentId).isNull()
  }

  @Test
  fun `should reject moving a project into itself or its own subtree`() {
    assertThat(service.moveProject("owner", it.id.value, it.id.value)).isEqualTo(ProjectError.INVALID_PARENT.left())
    assertThat(service.moveProject("owner", it.id.value, familyWall.id.value)).isEqualTo(ProjectError.INVALID_PARENT.left())
    verify(exactly = 0) { projectRepository.save(any()) }
  }

  @Test
  fun `should reject moving when the new parent already has a child with that name`() {
    val otherVps = Project(ProjectId("other-server"), owner.id, music.id, "Server")
    every { projectRepository.findByOwnerId(owner.id) } returns projects + otherVps

    assertThat(service.moveProject("owner", otherVps.id.value, it.id.value)).isEqualTo(ProjectError.DUPLICATE_NAME.left())
  }

  @Test
  fun `should archive and restore projects`() {
    assertThat(service.setProjectStatus("owner", server.id.value, ProjectStatus.ARCHIVED).isRight()).isTrue()
    assertThat(saved.captured.status).isEqualTo(ProjectStatus.ARCHIVED)
  }

  @Test
  fun `should delete project together with its subtree`() {
    val deleted = slot<Collection<ProjectId>>()
    justRun { projectRepository.deleteAll(capture(deleted)) }

    assertThat(service.deleteProject("owner", it.id.value)).isEqualTo(Unit.right())

    assertThat(deleted.captured).containsExactlyInAnyOrder(it.id, coding.id, familyWall.id, server.id)
  }

  @Test
  fun `should report projects of other users as not found`() {
    assertThat(service.renameProject("stranger", it.id.value, "Mine")).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
    assertThat(service.setProjectStatus("stranger", it.id.value, ProjectStatus.ARCHIVED)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
    assertThat(service.deleteProject("stranger", it.id.value)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
  }

  @Test
  fun `should list projects of the current user sorted by name`() {
    assertThat(service.listProjects("owner").getOrNull()?.map { it.name }).containsExactly("Coding", "Family-Wall", "IT", "Musik", "Server")
  }
}
