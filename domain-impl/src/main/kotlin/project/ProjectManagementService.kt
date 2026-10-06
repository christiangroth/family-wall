package de.chrgroth.familywall.domain.project

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.ProjectError
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import de.chrgroth.familywall.domain.model.project.descendantIdsOf
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.project.ProjectManagementPort
import de.chrgroth.familywall.domain.port.out.project.ProjectRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.util.UUID

@ApplicationScoped
@Suppress("Unused")
class ProjectManagementService(
  private val projectRepository: ProjectRepositoryPort,
  private val userRepository: UserRepositoryPort,
) : ProjectManagementPort {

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
    val project = findOwnedProject(user, projectId) ?: return ProjectError.PROJECT_NOT_FOUND.left()
    return save(project.copy(status = status)).right()
  }

  override fun deleteProject(username: String, projectId: String): Either<DomainError, Unit> {
    val user = findUser(username) ?: return ProjectError.USER_NOT_FOUND.left()
    val projects = projectRepository.findByOwnerId(user.id)
    val project = projects.find { it.id.value == projectId } ?: return ProjectError.PROJECT_NOT_FOUND.left()

    val subtree = projects.descendantIdsOf(project.id) + project.id
    projectRepository.deleteAll(subtree)
    logger.info { "Project deleted: $projectId incl. ${subtree.size - 1} sub projects by $username" }
    return Unit.right()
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
  }
}
