package de.chrgroth.familywall.domain.port.out.planning

import de.chrgroth.familywall.domain.model.planning.StagePlan
import de.chrgroth.familywall.domain.model.user.UserId

/** Stage plans are identified by owner and stage start. */
interface StagePlanRepositoryPort {
  fun findByOwnerId(ownerId: UserId): List<StagePlan>
  fun save(plan: StagePlan)
}
