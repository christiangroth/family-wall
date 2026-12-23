package de.chrgroth.familywall.domain.model.project

import de.chrgroth.familywall.domain.model.user.UserId
import java.time.Instant
import java.time.LocalDate

@JvmInline
value class ProjectId(val value: String)

enum class ProjectStatus {
  ACTIVE,
  ARCHIVED,
}

/** Outcome of deleting a project: projects already planned in a current or past stage are archived instead, to keep the stage history intact. */
enum class ProjectDeletion {
  DELETED,
  ARCHIVED,
}

@JvmInline
value class ProjectGoalId(val value: String)

enum class ProjectGoalStatus {
  OPEN,
  DONE,
}

/**
 * A single-line goal of a project (no "wall of text"), optionally with a due date. [doneAt] is the moment the goal was ticked done; it is null for open goals
 * and for goals completed before the completion moment was recorded. The due date is independent of the done state.
 */
data class ProjectGoal(
  val id: ProjectGoalId,
  val text: String,
  val dueDate: LocalDate? = null,
  val status: ProjectGoalStatus = ProjectGoalStatus.OPEN,
  val doneAt: Instant? = null,
) {
  val isDone: Boolean get() = status == ProjectGoalStatus.DONE

  /** Ticking a goal done records [now] as completion moment, un-ticking clears it; setting the current status again changes nothing. */
  fun withStatus(status: ProjectGoalStatus, now: Instant): ProjectGoal = when {
    status == this.status -> this
    status == ProjectGoalStatus.DONE -> copy(status = status, doneAt = now)
    else -> copy(status = status, doneAt = null)
  }
}

/**
 * A node in a user's personal project hierarchy, e.g. `IT > Coding > Family-Wall`. Root projects have no [parentId].
 * Projects are private to their [ownerId].
 */
data class Project(
  val id: ProjectId,
  val ownerId: UserId,
  val parentId: ProjectId?,
  val name: String,
  val status: ProjectStatus = ProjectStatus.ACTIVE,
  val goals: List<ProjectGoal> = emptyList(),
)

/** Ids of all projects below [projectId] (children, grandchildren, ...), excluding [projectId] itself. */
fun List<Project>.descendantIdsOf(projectId: ProjectId): Set<ProjectId> {
  val childrenByParent = groupBy { it.parentId }
  val descendants = mutableSetOf<ProjectId>()
  val pending = ArrayDeque(listOf(projectId))
  while (pending.isNotEmpty()) {
    childrenByParent[pending.removeFirst()].orEmpty().forEach { child ->
      if (descendants.add(child.id)) {
        pending.addLast(child.id)
      }
    }
  }
  return descendants
}
