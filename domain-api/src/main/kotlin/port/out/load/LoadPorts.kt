package de.chrgroth.familywall.domain.port.out.load

import de.chrgroth.familywall.domain.model.load.LoadSnapshot
import de.chrgroth.familywall.domain.model.user.UserId
import java.time.LocalDate

interface LoadSnapshotRepositoryPort {
  /** Snapshots of one user with a date in [from]..[to] (both inclusive). */
  fun find(ownerId: UserId, from: LocalDate, to: LocalDate): List<LoadSnapshot>

  /** Stores the snapshots, replacing an existing one of the same user and date. */
  fun saveAll(snapshots: List<LoadSnapshot>)

  fun deleteAll(ownerId: UserId)
}

/** Runs the history fill of a user in the background, at most once at a time per user. */
interface LoadHistoryTriggerPort {
  fun requestFill(username: String)
}
