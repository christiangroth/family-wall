package de.chrgroth.familywall.domain.port.`in`.dashboard

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import java.time.LocalDate

interface DashboardPort {
  /** Today in the dashboard's time zone, the default start of the range. */
  fun today(): LocalDate

  /** Dashboard for `from..to` (both inclusive, at most [de.chrgroth.familywall.domain.model.dashboard.DASHBOARD_MAX_DAYS] days). */
  fun getDashboard(username: String, from: LocalDate, to: LocalDate): Either<DomainError, DashboardSnapshot>
}
