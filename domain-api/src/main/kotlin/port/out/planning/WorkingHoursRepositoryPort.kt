package de.chrgroth.familywall.domain.port.out.planning

import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.user.UserId

interface WorkingHoursRepositoryPort {
  fun findByOwnerId(ownerId: UserId): WorkingHours?
  fun save(workingHours: WorkingHours)
}
