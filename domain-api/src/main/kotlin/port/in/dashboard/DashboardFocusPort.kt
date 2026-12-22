package de.chrgroth.familywall.domain.port.`in`.dashboard

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocus
import java.time.LocalDate

/** The user's own focus for the dashboard, taken from the projects and stages they planned. */
interface DashboardFocusPort {
  /** The stage containing [today] with its planned projects and their goals, or null when the user has not set up a planning rhythm yet. */
  fun getFocus(username: String, today: LocalDate): Either<DomainError, DashboardFocus?>
}
