package de.chrgroth.familywall.domain.dashboard

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardPort
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@ApplicationScoped
class DashboardService @Inject constructor(private val data: DashboardDataPort) : DashboardPort {
  override fun getDashboard(username: String, from: LocalDate, to: LocalDate): Either<DomainError, DashboardSnapshot> {
    if (username.isBlank() || to.isBefore(from) || ChronoUnit.DAYS.between(from, to) !in 0..28) {
      return Either.Left(DashboardError.INVALID_RANGE)
    }
    return Either.Right(data.load(from, to))
  }
}
