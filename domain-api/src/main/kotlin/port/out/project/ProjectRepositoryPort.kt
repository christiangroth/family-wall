package de.chrgroth.familywall.domain.port.out.project

import de.chrgroth.familywall.domain.model.project.Project
import de.chrgroth.familywall.domain.model.project.ProjectId
import de.chrgroth.familywall.domain.model.user.UserId

interface ProjectRepositoryPort {
  fun findById(id: ProjectId): Project?
  fun findByOwnerId(ownerId: UserId): List<Project>
  fun save(project: Project)
  fun deleteAll(ids: Collection<ProjectId>)
}
