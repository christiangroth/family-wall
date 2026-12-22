package de.chrgroth.familywall.domain.port.`in`.project

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectDeletion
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
  /** Archiving and restoring always apply to the whole subtree, so no active project hides below an archived one. */
  fun setProjectStatus(username: String, projectId: String, status: ProjectStatus): Either<DomainError, Project>

  /**
   * Deletes the project together with its whole subtree. If any of these projects is part of a stage that started on or
   * before [today], the subtree is archived instead; plans of future stages simply lose the deleted projects.
   */
  fun deleteProject(username: String, projectId: String, today: LocalDate): Either<DomainError, ProjectDeletion>

  fun addGoal(username: String, projectId: String, text: String, dueDate: LocalDate?): Either<DomainError, Project>
  fun updateGoal(username: String, projectId: String, goalId: String, text: String, dueDate: LocalDate?): Either<DomainError, Project>
  /** Changes only the due date; null removes it. */
  fun setGoalDueDate(username: String, projectId: String, goalId: String, dueDate: LocalDate?): Either<DomainError, Project>
  fun setGoalStatus(username: String, projectId: String, goalId: String, status: ProjectGoalStatus): Either<DomainError, Project>
  fun deleteGoal(username: String, projectId: String, goalId: String): Either<DomainError, Project>
}
