package de.chrgroth.familywall.domain.dashboard

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.dashboard.DASHBOARD_MAX_DAYS
import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardFocusPort
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardPort
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/**
 * Assembles the personal dashboard: validates the requested range, loads the content from the [DashboardDataPort], strips private entries
 * down to time, calendar/list and the private flag, and adds the real weather when the user configured a location (sample weather otherwise).
 * The focus comes from the user's own planning ([DashboardFocusPort]).
 */
@ApplicationScoped
class DashboardService @Inject constructor(
  private val users: UserRepositoryPort,
  private val data: DashboardDataPort,
  private val weather: WeatherQueryPort,
  private val focus: DashboardFocusPort,
) : DashboardPort {
  private var clock: Clock = Clock.systemDefaultZone()

  internal constructor(users: UserRepositoryPort, data: DashboardDataPort, weather: WeatherQueryPort, focus: DashboardFocusPort, clock: Clock) :
    this(users, data, weather, focus) {
    this.clock = clock
  }

  override fun today(): LocalDate = LocalDate.now(clock)

  override fun getDashboard(username: String, from: LocalDate, to: LocalDate): Either<DomainError, DashboardSnapshot> {
    if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= DASHBOARD_MAX_DAYS) {
      return DashboardError.INVALID_RANGE.left()
    }
    if (username.isBlank() || users.findByUsername(Username(username)) == null) {
      return DashboardError.USER_NOT_FOUND.left()
    }
    val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)
    val source = data.load(username, from, to, now)
    return DashboardSnapshot(
      now = now,
      from = from,
      to = to,
      days = source.days.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy(DashboardDay::date).map(DashboardDay::stripped),
      weather = weatherFor(username, source.sampleWeather),
      focus = focus.getFocus(username, now.toLocalDate()).getOrNull(),
      birthdays = source.birthdays.filter { ChronoUnit.DAYS.between(now.toLocalDate(), it.date) in 0 until DASHBOARD_MAX_DAYS }.sortedBy { it.date },
      systems = source.systems,
    ).right()
  }

  private fun weatherFor(username: String, sample: WeatherForecast?): WeatherForecast? =
    weather.getWeather(username).fold(
      ifLeft = { error -> if (error == WeatherError.LOCATION_NOT_CONFIGURED) sample else null },
      ifRight = { it },
    )
}
