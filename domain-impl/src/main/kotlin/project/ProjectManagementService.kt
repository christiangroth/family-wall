package de.chrgroth.familywall.domain.project

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectDeletion
import de.chrgroth.familywall.domain.model.project.ProjectGoal
import de.chrgroth.familywall.domain.model.project.ProjectGoalId
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.project.descendantIdsOf
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import de.chrgroth.familywall.domain.port.out.planning.StagePlanRepositoryPort
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import mu.KLogging
import java.time.Clock
import java.time.LocalDate
import java.util.UUID

@ApplicationScoped
@Suppress("Unused", "TooManyFunctions")
class ProjectManagementService @Inject constructor(
  private val projectRepository: ProjectRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val stagePlanRepository: StagePlanRepositoryPort,
) : ProjectManagementPort {

  private var clock: Clock = Clock.systemUTC()

  internal constructor(
    projectRepository: ProjectRepositoryPort,
    userRepository: UserRepositoryPort,
    stagePlanRepository: StagePlanRepositoryPort,
    clock: Clock,
  ) : this(projectRepository, userRepository, stagePlanRepository) {
    this.clock = clock
  }

  override fun listProjects(username: String): Either<DomainError, List<Project>> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    return projectRepository.findByOwnerId(user.id).sortedBy { it.name.lowercase() }.right()
  }

  override fun createProject(username: String, name: String, parentId: String?): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val projects = projectRepository.findByOwnerId(user.id)
    val parent = parentId?.let { id -> projects.find { it.id.value == id } ?: return ProjectError.INVALID_PARENT.left() }
    val validName = validateName(name, parent?.id, projects, ignoring = null).getOrElse { return it.left() }

    val project = Project(id = ProjectId(UUID.randomUUID().toString()), ownerId = user.id, parentId = parent?.id, name = validName)
    projectRepository.save(project)
    logger.info { "Project created: ${project.id.value} by $username" }
    return project.right()
  }

  override fun renameProject(username: String, projectId: String, name: String): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val projects = projectRepository.findByOwnerId(user.id)
    val project = projects.find { it.id.value == projectId } ?: return ProjectError.PROJECT_NOT_FOUND.left()
    val validName = validateName(name, project.parentId, projects, ignoring = project.id).getOrElse { return it.left() }

    return save(project.copy(name = validName)).right()
  }

  override fun moveProject(username: String, projectId: String, parentId: String?): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val projects = projectRepository.findByOwnerId(user.id)
    val project = projects.find { it.id.value == projectId } ?: return ProjectError.PROJECT_NOT_FOUND.left()
    val parent = parentId?.let { id -> projects.find { it.id.value == id } ?: return ProjectError.INVALID_PARENT.left() }
    if (parent != null && (parent.id == project.id || parent.id in projects.descendantIdsOf(project.id))) {
      return ProjectError.INVALID_PARENT.left()
    }
    if (siblingNameTaken(project.name, parent?.id, projects, ignoring = project.id)) {
      return ProjectError.DUPLICATE_NAME.left()
    }

    return save(project.copy(parentId = parent?.id)).right()
  }

  override fun setProjectStatus(username: String, projectId: String, status: ProjectStatus): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val projects = projectRepository.findByOwnerId(user.id)
    val project = projects.find { it.id.value == projectId } ?: return ProjectError.PROJECT_NOT_FOUND.left()

    val descendants = projects.descendantIdsOf(project.id)
    projects.filter { it.id in descendants && it.status != status }.forEach { projectRepository.save(it.copy(status = status)) }
    logger.info { "Project status $status applied to ${project.id.value} incl. ${descendants.size} sub projects by $username" }
    return save(project.copy(status = status)).right()
  }

  override fun deleteProject(username: String, projectId: String, today: LocalDate): Either<DomainError, ProjectDeletion> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val projects = projectRepository.findByOwnerId(user.id)
    val project = projects.find { it.id.value == projectId } ?: return ProjectError.PROJECT_NOT_FOUND.left()
    val subtree = projects.descendantIdsOf(project.id) + project.id

    val plans = stagePlanRepository.findByOwnerId(user.id)
    val isInStageHistory = plans.any { plan -> !plan.stage.start.isAfter(today) && plan.entries.any { it.projectId in subtree } }
    if (isInStageHistory) {
      projects.filter { it.id in subtree }.forEach { projectRepository.save(it.copy(status = ProjectStatus.ARCHIVED)) }
      logger.info { "Project archived instead of deleted (part of a stage): $projectId incl. ${subtree.size - 1} sub projects by $username" }
      return ProjectDeletion.ARCHIVED.right()
    }

    plans.filter { plan -> plan.entries.any { it.projectId in subtree } }
      .forEach { plan -> stagePlanRepository.save(plan.copy(entries = plan.entries.filterNot { it.projectId in subtree })) }
    projectRepository.deleteAll(subtree)
    logger.info { "Project deleted: $projectId incl. ${subtree.size - 1} sub projects by $username" }
    return ProjectDeletion.DELETED.right()
  }

  override fun addGoal(username: String, projectId: String, text: String, dueDate: LocalDate?): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val project = findOwnedProject(user, projectId) ?: return ProjectError.PROJECT_NOT_FOUND.left()
    val validText = validateGoalText(text).getOrElse { return it.left() }

    val goal = ProjectGoal(id = ProjectGoalId(UUID.randomUUID().toString()), text = validText, dueDate = dueDate)
    return save(project.copy(goals = project.goals + goal)).right()
  }

  override fun updateGoal(username: String, projectId: String, goalId: String, text: String, dueDate: LocalDate?): Either<DomainError, Project> {
    val validText = validateGoalText(text).getOrElse { return it.left() }
    return updateGoal(username, projectId, goalId) { it.copy(text = validText, dueDate = dueDate) }
  }

  override fun setGoalDueDate(username: String, projectId: String, goalId: String, dueDate: LocalDate?): Either<DomainError, Project> =
    updateGoal(username, projectId, goalId) { it.copy(dueDate = dueDate) }

  override fun setGoalStatus(username: String, projectId: String, goalId: String, status: ProjectGoalStatus): Either<DomainError, Project> =
    updateGoal(username, projectId, goalId) { it.withStatus(status, clock.instant()) }

  override fun deleteGoal(username: String, projectId: String, goalId: String): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val project = findOwnedProject(user, projectId) ?: return ProjectError.PROJECT_NOT_FOUND.left()
    if (project.goals.none { it.id.value == goalId }) {
      return ProjectError.GOAL_NOT_FOUND.left()
    }
    return save(project.copy(goals = project.goals.filterNot { it.id.value == goalId })).right()
  }

  private fun updateGoal(username: String, projectId: String, goalId: String, change: (ProjectGoal) -> ProjectGoal): Either<DomainError, Project> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val project = findOwnedProject(user, projectId) ?: return ProjectError.PROJECT_NOT_FOUND.left()
    if (project.goals.none { it.id.value == goalId }) {
      return ProjectError.GOAL_NOT_FOUND.left()
    }
    return save(project.copy(goals = project.goals.map { if (it.id.value == goalId) change(it) else it })).right()
  }

  private fun validateGoalText(text: String): Either<DomainError, String> {
    val trimmed = text.trim()
    return when {
      trimmed.isEmpty() -> ProjectError.BLANK_GOAL.left()
      trimmed.length > MAX_GOAL_LENGTH || trimmed.any { it == '\n' || it == '\r' } -> ProjectError.INVALID_GOAL.left()
      else -> trimmed.right()
    }
  }

  private fun save(project: Project): Project {
    projectRepository.save(project)
    logger.info { "Project updated: ${project.id.value}" }
    return project
  }

  private fun validateName(name: String, parentId: ProjectId?, projects: List<Project>, ignoring: ProjectId?): Either<DomainError, String> {
    val trimmed = name.trim()
    return when {
      trimmed.isEmpty() -> ProjectError.BLANK_NAME.left()
      trimmed.length > MAX_NAME_LENGTH || trimmed.any { it == '\n' || it == '\r' } -> ProjectError.INVALID_NAME.left()
      siblingNameTaken(trimmed, parentId, projects, ignoring) -> ProjectError.DUPLICATE_NAME.left()
      else -> trimmed.right()
    }
  }

  private fun siblingNameTaken(name: String, parentId: ProjectId?, projects: List<Project>, ignoring: ProjectId?): Boolean =
    projects.any { it.parentId == parentId && it.id != ignoring && it.name.equals(name, ignoreCase = true) }

  // Projects of other users are reported as not found, so their existence is not disclosed.
  private fun findOwnedProject(user: User, projectId: String): Project? =
    projectRepository.findById(ProjectId(projectId))?.takeIf { it.ownerId == user.id }

  private fun findUser(username: String): User? = userRepository.findByUsername(Username(username))

  companion object : KLogging() {
    const val MAX_NAME_LENGTH = 100
    const val MAX_GOAL_LENGTH = 250
  }
}
