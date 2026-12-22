package de.chrgroth.familywall.domain.port.out.dashboard

import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import java.time.LocalDate

interface DashboardDataPort {
  fun load(from: LocalDate, to: LocalDate): DashboardSnapshot
}
