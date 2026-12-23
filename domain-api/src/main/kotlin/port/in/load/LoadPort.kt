package de.chrgroth.familywall.domain.port.`in`.load

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.load.DayLoad
import java.time.LocalDate

/** Load per day (today up to four weeks ahead) with the weekday baselines from the stored history. */
interface LoadPort {
  fun getLoad(username: String, from: LocalDate, to: LocalDate): Either<DomainError, List<DayLoad>>
}

/** Keeps the load history (`load_snapshot`) of connected users complete; both operations only add missing days and never overwrite. */
interface LoadHistoryPort {
  /** Fills the missing days of the last [de.chrgroth.familywall.domain.model.load.LOAD_HISTORY_WEEKS] weeks for one user, returns the number of stored days. */
  fun fillHistory(username: String): Either<DomainError, Int>

  /** Runs [fillHistory] for every user with a connected Nextcloud, returns the number of stored days; failures are reported, never thrown. */
  fun fillHistoryForAll(): Int

  /** One-time background fill of a user without history, returns the number of stored days; a failure is reported, never thrown. */
  fun bootstrapHistory(username: String): Int
}
