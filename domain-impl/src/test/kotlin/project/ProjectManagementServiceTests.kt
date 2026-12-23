package de.chrgroth.familywall.domain.project

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.project.descendantIdsOf
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.planning.StagePlanEntry
import de.chrgroth.familywall.domain.model.project.ProjectDeletion
import de.chrgroth.familywall.domain.port.out.planning.StagePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class ProjectManagementServiceTests {

  private val projectRepository: ProjectRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val stagePlanRepository: StagePlanRepositoryPort = mockk()
  private val now = Instant.parse("2026-10-07T18:30:00Z")
  private val service = ProjectManagementService(projectRepository, userRepository, stagePlanRepository, Clock.fixed(now, ZoneOffset.UTC))
  private val today = LocalDate.parse("2026-10-07")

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
    every { stagePlanRepository.findByOwnerId(any()) } returns emptyList()
    justRun { stagePlanRepository.save(any()) }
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
  fun `should archive and restore the whole subtree`() {
    val changed = mutableListOf<Project>()
    justRun { projectRepository.save(capture(changed)) }

    service.setProjectStatus("owner", it.id.value, ProjectStatus.ARCHIVED)

    assertThat(changed.map { it.id }).containsExactlyInAnyOrder(it.id, coding.id, familyWall.id, server.id)
    assertThat(changed).allMatch { it.status == ProjectStatus.ARCHIVED }

    changed.clear()
    every { projectRepository.findByOwnerId(owner.id) } returns projects.map { project -> if (project.id == music.id) project else project.copy(status = ProjectStatus.ARCHIVED) }

    service.setProjectStatus("owner", coding.id.value, ProjectStatus.ACTIVE)

    assertThat(changed.map { it.id }).containsExactlyInAnyOrder(coding.id, familyWall.id)
    assertThat(changed).allMatch { it.status == ProjectStatus.ACTIVE }
  }

  @Test
  fun `should delete project together with its subtree`() {
    val deleted = slot<Collection<ProjectId>>()
    justRun { projectRepository.deleteAll(capture(deleted)) }

    assertThat(service.deleteProject("owner", it.id.value, today)).isEqualTo(ProjectDeletion.DELETED.right())

    assertThat(deleted.captured).containsExactlyInAnyOrder(it.id, coding.id, familyWall.id, server.id)
  }

  @Test
  fun `should archive instead of delete when a project of the subtree is part of the current or a past stage`() {
    val currentStage = Stage(LocalDate.parse("2026-10-05"), LocalDate.parse("2026-10-19"))
    every { stagePlanRepository.findByOwnerId(owner.id) } returns listOf(StagePlan(owner.id, currentStage, listOf(StagePlanEntry(familyWall.id))))
    val archived = mutableListOf<Project>()
    justRun { projectRepository.save(capture(archived)) }

    assertThat(service.deleteProject("owner", it.id.value, today)).isEqualTo(ProjectDeletion.ARCHIVED.right())

    assertThat(archived.map { it.id }).containsExactlyInAnyOrder(it.id, coding.id, familyWall.id, server.id)
    assertThat(archived).allMatch { it.status == ProjectStatus.ARCHIVED }
    verify(exactly = 0) { projectRepository.deleteAll(any()) }
  }

  @Test
  fun `should delete and remove the project from future stage plans`() {
    val futureStage = Stage(LocalDate.parse("2026-10-19"), LocalDate.parse("2026-11-02"))
    every { stagePlanRepository.findByOwnerId(owner.id) } returns listOf(StagePlan(owner.id, futureStage, listOf(StagePlanEntry(server.id), StagePlanEntry(music.id))))
    justRun { projectRepository.deleteAll(any()) }
    val plan = slot<StagePlan>()
    justRun { stagePlanRepository.save(capture(plan)) }

    assertThat(service.deleteProject("owner", server.id.value, today)).isEqualTo(ProjectDeletion.DELETED.right())

    assertThat(plan.captured.entries.map { it.projectId }).containsExactly(music.id)
  }

  @Test
  fun `should report projects of other users as not found`() {
    assertThat(service.renameProject("stranger", it.id.value, "Mine")).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
    assertThat(service.setProjectStatus("stranger", it.id.value, ProjectStatus.ARCHIVED)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
    assertThat(service.deleteProject("stranger", it.id.value, today)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
  }

  @Test
  fun `should list projects of the current user sorted by name`() {
    assertThat(service.listProjects("owner").getOrNull()?.map { it.name }).containsExactly("Coding", "Family-Wall", "IT", "Musik", "Server")
  }

  // -- goals ------------------------------------------------------------------------

  private val goal = ProjectGoal(ProjectGoalId("goal"), "Release 1.0", LocalDate.parse("2026-12-31"))

  private fun withGoal(): Project {
    val project = server.copy(goals = listOf(goal))
    every { projectRepository.findById(server.id) } returns project
    return project
  }

  @Test
  fun `should add trimmed goal with optional due date to a project on any level`() {
    assertThat(service.addGoal("owner", familyWall.id.value, "  Release 1.0  ", LocalDate.parse("2026-12-31")).isRight()).isTrue()

    val added = saved.captured.goals.single()
    assertThat(added.text).isEqualTo("Release 1.0")
    assertThat(added.dueDate).isEqualTo(LocalDate.parse("2026-12-31"))
    assertThat(added.status).isEqualTo(ProjectGoalStatus.OPEN)

    assertThat(service.addGoal("owner", it.id.value, "Ohne Datum", null).isRight()).isTrue()
    assertThat(saved.captured.goals.single().dueDate).isNull()
  }

  @Test
  fun `should reject blank, multi line and too long goals`() {
    assertThat(service.addGoal("owner", server.id.value, " ", null)).isEqualTo(ProjectError.BLANK_GOAL.left())
    assertThat(service.addGoal("owner", server.id.value, "a\nb", null)).isEqualTo(ProjectError.INVALID_GOAL.left())
    assertThat(service.addGoal("owner", server.id.value, "x".repeat(ProjectManagementService.MAX_GOAL_LENGTH + 1), null)).isEqualTo(ProjectError.INVALID_GOAL.left())
    assertThat(service.addGoal("owner", server.id.value, "x".repeat(ProjectManagementService.MAX_GOAL_LENGTH), null).isRight()).isTrue()
  }

  @Test
  fun `should update, complete and delete goals`() {
    withGoal()

    service.updateGoal("owner", server.id.value, goal.id.value, "Release 2.0", null)
    assertThat(saved.captured.goals.single()).isEqualTo(goal.copy(text = "Release 2.0", dueDate = null))

    service.setGoalStatus("owner", server.id.value, goal.id.value, ProjectGoalStatus.DONE)
    assertThat(saved.captured.goals.single().status).isEqualTo(ProjectGoalStatus.DONE)
    assertThat(saved.captured.goals.single().doneAt).isEqualTo(now)

    service.deleteGoal("owner", server.id.value, goal.id.value)
    assertThat(saved.captured.goals).isEmpty()
  }

  @Test
  fun `should change only the due date of a goal`() {
    withGoal()
    val due = LocalDate.parse("2026-10-20")

    service.setGoalDueDate("owner", server.id.value, goal.id.value, due)
    assertThat(saved.captured.goals.single()).isEqualTo(goal.copy(dueDate = due))

    service.setGoalDueDate("owner", server.id.value, goal.id.value, null)
    assertThat(saved.captured.goals.single()).isEqualTo(goal.copy(dueDate = null))
  }

  @Test
  fun `should report unknown goals and goals of other users projects`() {
    withGoal()

    assertThat(service.setGoalStatus("owner", server.id.value, "unknown", ProjectGoalStatus.DONE)).isEqualTo(ProjectError.GOAL_NOT_FOUND.left())
    assertThat(service.deleteGoal("owner", server.id.value, "unknown")).isEqualTo(ProjectError.GOAL_NOT_FOUND.left())
    assertThat(service.addGoal("stranger", server.id.value, "Hack", null)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
    assertThat(service.deleteGoal("stranger", server.id.value, goal.id.value)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
    assertThat(service.setGoalDueDate("owner", server.id.value, "unknown", today)).isEqualTo(ProjectError.GOAL_NOT_FOUND.left())
    assertThat(service.setGoalDueDate("stranger", server.id.value, goal.id.value, today)).isEqualTo(ProjectError.PROJECT_NOT_FOUND.left())
  }

  @Test
  fun `ticking a goal records the completion moment, un-ticking clears it, the due date stays untouched`() {
    withGoal()

    service.setGoalStatus("owner", server.id.value, goal.id.value, ProjectGoalStatus.DONE)
    assertThat(saved.captured.goals.single()).isEqualTo(goal.copy(status = ProjectGoalStatus.DONE, doneAt = now))

    every { projectRepository.findById(server.id) } returns saved.captured
    service.setGoalStatus("owner", server.id.value, goal.id.value, ProjectGoalStatus.OPEN)
    assertThat(saved.captured.goals.single()).isEqualTo(goal)
  }

  @Test
  fun `ticking an already done goal keeps its completion moment`() {
    val earlier = Instant.parse("2026-09-01T08:00:00Z")
    val done = goal.copy(status = ProjectGoalStatus.DONE, doneAt = earlier)
    val legacy = goal.copy(status = ProjectGoalStatus.DONE, doneAt = null)

    assertThat(done.withStatus(ProjectGoalStatus.DONE, now)).isEqualTo(done)
    assertThat(legacy.withStatus(ProjectGoalStatus.DONE, now)).isEqualTo(legacy)
    assertThat(goal.withStatus(ProjectGoalStatus.OPEN, now)).isEqualTo(goal)
  }

  @Test
  fun `a goal can be ticked before, on or after its due date without changing it`() {
    listOf("2026-10-06", "2026-10-07", "2026-10-08").map(LocalDate::parse).forEach { due ->
      val ticked = goal.copy(dueDate = due).withStatus(ProjectGoalStatus.DONE, now)
      assertThat(ticked.dueDate).isEqualTo(due)
      assertThat(ticked.doneAt).isEqualTo(now)
    }
    assertThat(goal.copy(dueDate = LocalDate.parse("2026-01-01")).isDone).isFalse
  }
}
