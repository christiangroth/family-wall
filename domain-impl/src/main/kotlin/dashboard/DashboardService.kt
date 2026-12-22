package de.chrgroth.familywall.domain.dashboard

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.calendar.Agenda
import de.chrgroth.familywall.domain.model.dashboard.DashboardAllDayEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.dashboard.DashboardEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodo
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodoList
import de.chrgroth.familywall.domain.model.dashboard.DASHBOARD_MAX_DAYS
import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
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
 * The focus comes from the user's own planning ([DashboardFocusPort]). With a connected Nextcloud, events and TODO lists come from the
 * [AgendaPort]; without a connection the sample agenda stays, and a failing fetch shows empty days (never sample entries) and sets [DashboardSnapshot.agendaUnavailable].
 */
@ApplicationScoped
class DashboardService @Inject constructor(
  private val users: UserRepositoryPort,
  private val data: DashboardDataPort,
  private val weather: WeatherQueryPort,
  private val focus: DashboardFocusPort,
  private val agenda: AgendaPort,
) : DashboardPort {
  private var clock: Clock = Clock.systemDefaultZone()

  internal constructor(users: UserRepositoryPort, data: DashboardDataPort, weather: WeatherQueryPort, focus: DashboardFocusPort, agenda: AgendaPort, clock: Clock) :
    this(users, data, weather, focus, agenda) {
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
    val agendaResult = runCatching { agenda.getAgenda(username, from, to) }.getOrNull()
    val agendaUnavailable = agendaResult == null || agendaResult.leftOrNull()?.let { it != NextcloudError.NOT_CONNECTED } == true
    val baselines = source.days.associate { it.date to it.baseline }
    val connectedAgenda = agendaResult?.getOrNull()
    val days = when {
      connectedAgenda != null -> mapAgenda(connectedAgenda, baselines)
      agendaUnavailable -> emptyDays(from, to, baselines)
      else -> source.days
    }
    return DashboardSnapshot(
      now = now,
      from = from,
      to = to,
      days = days.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy(DashboardDay::date).map(DashboardDay::stripped),
      weather = weatherFor(username, source.sampleWeather),
      focus = focus.getFocus(username, now.toLocalDate()).getOrNull(),
      birthdays = source.birthdays.filter { ChronoUnit.DAYS.between(now.toLocalDate(), it.date) in 0 until DASHBOARD_MAX_DAYS }.sortedBy { it.date },
      systems = source.systems,
      agendaUnavailable = agendaUnavailable,
    ).right()
  }

  private fun weatherFor(username: String, sample: WeatherForecast?): WeatherForecast? =
    weather.getWeather(username).fold(
      ifLeft = { error -> if (error == WeatherError.LOCATION_NOT_CONFIGURED) sample else null },
      ifRight = { it },
    )

  private fun mapAgenda(agenda: Agenda, baselines: Map<LocalDate, DashboardBaseline>): List<DashboardDay> {
    val zone = clock.zone
    return agenda.days.map { day ->
      val allDay = day.events.filter { it.allDay }.map { DashboardAllDayEvent(it.title, it.calendarName, it.privateItem) }
      val events = day.events.filterNot { it.allDay }.map { event ->
        DashboardEvent(
          start = event.start.atZone(zone).toLocalTime(),
          end = event.end.atZone(zone).toLocalTime(),
          title = event.title,
          calendar = event.calendarName,
          private = event.privateItem,
          description = event.description,
          location = event.location,
          url = event.url,
        )
      }
      val lists = day.todoLists.map { list ->
        DashboardTodoList(list.name, list.optional, list.todos.map { todo ->
          DashboardTodo(
            title = todo.title,
            due = todo.due?.atZone(zone)?.toLocalTime(),
            done = todo.doneOnThatDay,
            private = todo.privateItem,
            recurring = if (todo.recurring) RECURRING_LABEL else null,
            overdue = if (todo.overdue) OVERDUE_LABEL else null,
            description = todo.description,
            url = todo.url,
          )
        })
      }
      DashboardDay(day.date, allDay, events, lists, baselines[day.date] ?: DashboardBaseline(0, 0, 0))
    }
  }

  private fun emptyDays(from: LocalDate, to: LocalDate, baselines: Map<LocalDate, DashboardBaseline>): List<DashboardDay> =
    (0..ChronoUnit.DAYS.between(from, to)).map { offset ->
      val date = from.plusDays(offset)
      DashboardDay(date, emptyList(), emptyList(), emptyList(), baselines[date] ?: DashboardBaseline(0, 0, 0))
    }

  private companion object {
    const val RECURRING_LABEL = "wiederkehrend"
    const val OVERDUE_LABEL = "überfällig"
  }
}
