package de.chrgroth.familywall.domain.port.out.dashboard

import de.chrgroth.familywall.domain.model.dashboard.DashboardSourceData
import java.time.LocalDate
import java.time.LocalDateTime

/** Source of the dashboard content (appointments, TODOs, birthdays, systems; the focus comes from the own planning). Delivers one [DashboardSourceData.days] entry per day in `from..to`. */
interface DashboardDataPort {
  fun load(username: String, from: LocalDate, to: LocalDate, now: LocalDateTime): DashboardSourceData
}
