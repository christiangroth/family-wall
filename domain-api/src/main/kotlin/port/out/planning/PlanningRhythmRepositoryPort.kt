package de.chrgroth.familywall.domain.port.out.planning

import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.user.UserId

/** At most one rhythm per user, identified by its owner. */
interface PlanningRhythmRepositoryPort {
  fun findByOwnerId(ownerId: UserId): PlanningRhythm?
  fun save(rhythm: PlanningRhythm)
}
