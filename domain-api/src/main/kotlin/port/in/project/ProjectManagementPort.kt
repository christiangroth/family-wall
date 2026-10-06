package de.chrgroth.familywall.domain.port.`in`.project

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectGoalStatus
import de.chrgroth.familywall.domain.model.project.ProjectStatus
import java.time.LocalDate

interface ProjectManagementPort {
  fun listProjects(username: String): Either<DomainError, List<Project>>

  /** [parentId] null creates a root project. */
  fun createProject(username: String, name: String, parentId: String?): Either<DomainError, Project>
  fun renameProject(username: String, projectId: String, name: String): Either<DomainError, Project>

  /** [parentId] null moves the project to the root level. Moving into its own subtree is rejected. */
  fun moveProject(username: String, projectId: String, parentId: String?): Either<DomainError, Project>
  fun setProjectStatus(username: String, projectId: String, status: ProjectStatus): Either<DomainError, Project>

  /** Deletes the project together with its whole subtree. */
  fun deleteProject(username: String, projectId: String): Either<DomainError, Unit>

  fun addGoal(username: String, projectId: String, text: String, dueDate: LocalDate?): Either<DomainError, Project>
  fun updateGoal(username: String, projectId: String, goalId: String, text: String, dueDate: LocalDate?): Either<DomainError, Project>
  fun setGoalStatus(username: String, projectId: String, goalId: String, status: ProjectGoalStatus): Either<DomainError, Project>
  fun deleteGoal(username: String, projectId: String, goalId: String): Either<DomainError, Project>
}
