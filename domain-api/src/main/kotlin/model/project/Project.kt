package de.chrgroth.familywall.domain.model.project

import de.chrgroth.familywall.domain.model.user.UserId

@JvmInline
value class ProjectId(val value: String)

enum class ProjectStatus {
  ACTIVE,
  ARCHIVED,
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
