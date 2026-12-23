package de.chrgroth.familywall.domain.dashboard

import de.chrgroth.familywall.domain.error.GrafanaError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardBirthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystem
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatusView
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.port.grafana.GetSystemStatusForUserPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject

/** The systems tile: the systems to show and whether the status could not be loaded (the page then shows a calm hint instead of "alle ok"). */
data class DashboardSystems(val systems: List<DashboardSystem>, val unavailable: Boolean = false)

/**
 * The side tiles of the dashboard that come from their own connections: weather (configured location), systems (Grafana) and birthdays
 * (Nextcloud calendars with the role BIRTHDAYS). Each tile falls back to the sample data only while its connection is not set up; a failing
 * connection never shows sample data, the tile stays empty (systems: flagged as unavailable) and the rest of the dashboard still renders.
 */
@ApplicationScoped
class DashboardWidgets @Inject constructor(
  private val weather: WeatherQueryPort,
  private val systemStatus: GetSystemStatusForUserPort,
  private val birthdays: BirthdaysPort,
) {
  fun weather(username: String, sample: WeatherForecast?): WeatherForecast? =
    runCatching { weather.getWeather(username) }.getOrNull()?.fold(
      ifLeft = { error -> if (error == WeatherError.LOCATION_NOT_CONFIGURED) sample else null },
      ifRight = { it },
    )

  fun systems(username: String, sample: List<DashboardSystem>): DashboardSystems {
    val result = runCatching { systemStatus.getSystemStatus(username) }.getOrElse { return DashboardSystems(emptyList(), true) }
    return result.fold(
      ifLeft = { error -> if (error == GrafanaError.NOT_CONNECTED) DashboardSystems(sample) else DashboardSystems(emptyList(), true) },
      ifRight = { views -> DashboardSystems(views.map(::toDashboardSystem)) },
    )
  }

  fun birthdays(username: String, sample: List<DashboardBirthday>): List<DashboardBirthday> {
    val result = runCatching { birthdays.getBirthdays(username) }.getOrElse { return emptyList() }
    return result.fold(
      ifLeft = { error -> if (error == NextcloudError.NOT_CONNECTED) sample else emptyList() },
      ifRight = { list -> list.map(::toDashboardBirthday) },
    )
  }

  internal companion object {
    /** A status that could not be determined is shown as a hint (warn), so it is never hidden behind "alle ok". */
    fun toDashboardSystem(view: SystemStatusView): DashboardSystem = DashboardSystem(
      name = view.name,
      status = when (view.status) {
        SystemStatus.OK -> DashboardSystemStatus.OK
        SystemStatus.WARN, SystemStatus.UNKNOWN -> DashboardSystemStatus.WARN
        SystemStatus.DOWN -> DashboardSystemStatus.DOWN
      },
      metric = view.keyFigure,
      label = view.label,
      detail = view.detail,
    )

    fun toDashboardBirthday(birthday: Birthday): DashboardBirthday = DashboardBirthday(birthday.date, birthday.name, birthday.age)
  }
}
