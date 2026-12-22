package de.chrgroth.familywall.domain.port.`in`.dashboard

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import java.time.LocalDate

interface DashboardPort {
  fun getDashboard(username: String, from: LocalDate, to: LocalDate): Either<DomainError, DashboardSnapshot>
}
