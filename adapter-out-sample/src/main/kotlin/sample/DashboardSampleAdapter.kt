package de.chrgroth.familywall.adapter.out.sample

import de.chrgroth.familywall.domain.model.dashboard.DashboardBirthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardSourceData
import de.chrgroth.familywall.domain.model.weather.CurrentWeather
import de.chrgroth.familywall.domain.model.weather.DailyWeather
import de.chrgroth.familywall.domain.model.weather.HourlyWeather
import de.chrgroth.familywall.domain.model.weather.TodayWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Delivers FABRICATED dashboard content until the real sources (Nextcloud, Grafana Cloud) are connected. The fabricated week from
 * [DashboardSampleData] is anchored at today and repeated for every further day; repeated copies of today have no done or overdue TODOs.
 */
@ApplicationScoped
class DashboardSampleAdapter : DashboardDataPort {

  override fun load(username: String, from: LocalDate, to: LocalDate, now: LocalDateTime): DashboardSourceData {
    val today = now.toLocalDate()
    val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map { day(today, it) }.toList()
    return DashboardSourceData(days = days, birthdays = birthdays(today), systems = DashboardSampleData.SYSTEMS, sampleWeather = weather(now))
  }

  private fun day(today: LocalDate, date: LocalDate): DashboardDay {
    val offset = ChronoUnit.DAYS.between(today, date)
    val sample = DashboardSampleData.WEEK[Math.floorMod(offset, WEEK_DAYS).toInt()]
    val lists = if (offset == 0L) {
      sample.todoLists
    } else {
      sample.todoLists.map { list -> list.copy(todos = list.todos.map { it.copy(done = false, overdue = null) }) }
    }
    return DashboardDay(date, sample.allDay, sample.events, lists, sample.baseline)
  }

  private fun birthdays(today: LocalDate) = listOf(
    DashboardBirthday(today.plusDays(5), "Tante Gabi", 61),
    DashboardBirthday(today.plusDays(12), "Jonas (Patenkind)", 9),
    DashboardBirthday(today.plusDays(17), "Markus", 42),
    DashboardBirthday(today.plusDays(24), "Lena", 38),
    DashboardBirthday(today.plusDays(27), "Opa Heinz", 80),
  )

  private fun weather(now: LocalDateTime): WeatherForecast {
    val today = now.toLocalDate()
    val firstHour = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
    val hourly = listOf(3 to WeatherCondition.CLOUDY, 5 to WeatherCondition.PARTLY, 4 to WeatherCondition.PARTLY, 2 to WeatherCondition.RAIN, 1 to WeatherCondition.RAIN, 0 to WeatherCondition.CLOUDY)
      .flatMap { listOf(it, it) }
      .mapIndexed { i, (temp, condition) -> HourlyWeather(firstHour.plusHours(i.toLong()), temp.toDouble(), 0, condition, null) }
    val days = listOf(Triple(-1, 4, WeatherCondition.SUN), Triple(-2, 2, WeatherCondition.SNOW), Triple(-3, 1, WeatherCondition.PARTLY))
      .mapIndexed { i, (min, max, condition) -> DailyWeather(today.plusDays(i + 1L), min.toDouble(), max.toDouble(), 0, condition, "", null, null) }
    return WeatherForecast(
      location = WeatherLocation("Zuhause (Beispiel)", 0.0, 0.0),
      timezone = "Europe/Berlin",
      current = CurrentWeather(3.0, -1.0, 3, WeatherCondition.CLOUDY, "Bedeckt", 18.0, 20),
      today = TodayWeather(0.0, 5.0, today.atTime(8, 34), today.atTime(16, 1)),
      hourly = hourly,
      days = days,
      summary = null,
      fetchedAt = Instant.EPOCH,
    )
  }

  companion object {
    private const val WEEK_DAYS = 7L
  }
}
