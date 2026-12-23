package de.chrgroth.familywall.adapter.out.sample

import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardSourceData
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Delivers the dashboard content for users without a connected source (Nextcloud, Grafana Cloud, weather location): empty days, no birthdays,
 * no systems and no weather. The dashboard never shows fabricated example data.
 */
@ApplicationScoped
class DashboardSampleAdapter : DashboardDataPort {

  override fun load(username: String, from: LocalDate, to: LocalDate, now: LocalDateTime): DashboardSourceData {
    val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { DashboardDay(it, emptyList(), emptyList(), emptyList(), null) }.toList()
    return DashboardSourceData(days = days, birthdays = emptyList(), systems = emptyList(), sampleWeather = null)
  }
}
