package de.chrgroth.familywall.domain.dashboard

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.Agenda
import de.chrgroth.familywall.domain.model.dashboard.DashboardAllDayEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.dashboard.DashboardEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodo
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodoList
import de.chrgroth.familywall.domain.model.dashboard.DASHBOARD_MAX_DAYS
import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import de.chrgroth.familywall.domain.model.dashboard.DashboardDayLoad
import de.chrgroth.familywall.domain.model.load.DayLoad
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardFocusPort
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardPort
import de.chrgroth.familywall.domain.port.`in`.load.LoadPort
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import mu.KLogging
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * Assembles the personal dashboard: validates the requested range, loads the content from the [DashboardDataPort], strips private entries
 * down to time, calendar/list and the private flag. Weather, systems and birthdays come from their own connections via [DashboardWidgets]
 * (sample data only while a connection is not set up).
 * The focus comes from the user's own planning ([DashboardFocusPort]). With a connected Nextcloud, events and TODO lists come from the
 * [AgendaPort]; without a connection the sample agenda stays, and a failing fetch shows empty days (never sample entries) and sets [DashboardSnapshot.agendaUnavailable].
 * With a connected agenda, load counts and baselines come from the [LoadPort]; a missing baseline (history not filled yet) stays `null`.
 */
@ApplicationScoped
class DashboardService @Inject constructor(
  private val users: UserRepositoryPort,
  private val data: DashboardDataPort,
  private val widgets: DashboardWidgets,
  private val focus: DashboardFocusPort,
  private val agenda: AgendaPort,
  private val load: LoadPort,
) : DashboardPort {
  private var clock: Clock = Clock.systemDefaultZone()

  internal constructor(
    users: UserRepositoryPort,
    data: DashboardDataPort,
    widgets: DashboardWidgets,
    focus: DashboardFocusPort,
    agenda: AgendaPort,
    load: LoadPort,
    clock: Clock,
  ) : this(users, data, widgets, focus, agenda, load) {
    this.clock = clock
  }

  override fun today(): LocalDate = LocalDate.now(clock)

  override fun getDashboard(username: String, from: LocalDate, to: LocalDate): Either<DomainError, DashboardSnapshot> {
    if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= DASHBOARD_MAX_DAYS) {
      return DashboardError.INVALID_RANGE.left()
    }
    val timings = Timings()
    if (username.isBlank() || timings("user") { users.findByUsername(Username(username)) } == null) {
      return DashboardError.USER_NOT_FOUND.left()
    }
    val now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MINUTES)
    val source = timings("data") { data.load(username, from, to, now) }
    val agendaResult = timings("agenda") { runCatching { agenda.getAgenda(username, from, to) }.getOrNull() }
    val agendaUnavailable = agendaResult == null || agendaResult.leftOrNull()?.let { it != NextcloudError.NOT_CONNECTED } == true
    val baselines = source.days.mapNotNull { day -> day.baseline?.let { day.date to it } }.toMap()
    val connectedAgenda = agendaResult?.getOrNull()
    val days = when {
      connectedAgenda != null -> timings("load") { withLoad(username, from, to, mapAgenda(connectedAgenda, baselines)) }
      agendaUnavailable -> emptyDays(from, to, baselines)
      else -> source.days
    }
    val systems = timings("systems") { widgets.systems(username, source.systems) }
    val weather = timings("weather") { widgets.weather(username, source.sampleWeather) }
    val todaysFocus = timings("focus") { focus.getFocus(username, now.toLocalDate()).getOrNull() }
    val birthdays = timings("birthdays") { widgets.birthdays(username, source.birthdays) }
    logger.info { "Dashboard of ${ChronoUnit.DAYS.between(from, to) + 1} days assembled in $timings" }
    return DashboardSnapshot(
      now = now,
      from = from,
      to = to,
      days = days.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy(DashboardDay::date).map(DashboardDay::stripped),
      weather = weather,
      focus = todaysFocus,
      birthdays = birthdays.filter { ChronoUnit.DAYS.between(now.toLocalDate(), it.date) in 0 until DASHBOARD_MAX_DAYS }.sortedBy { it.date },
      systems = systems.systems,
      agendaUnavailable = agendaUnavailable,
      systemsUnavailable = systems.unavailable,
    ).right()
  }

  /** Durations of the parts of one dashboard assembly, rendered as "123ms (user 1ms, agenda 80ms, ...)" for the log. */
  private class Timings {
    private val started = System.nanoTime()
    private val parts = LinkedHashMap<String, Long>()

    operator fun <T> invoke(part: String, block: () -> T): T {
      val partStarted = System.nanoTime()
      try {
        return block()
      } finally {
        parts[part] = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - partStarted)
      }
    }

    override fun toString(): String =
      "${TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)}ms (${parts.entries.joinToString { (part, millis) -> "$part ${millis}ms" }})"
  }

  private fun mapAgenda(agenda: Agenda, baselines: Map<LocalDate, DashboardBaseline>): List<DashboardDay> {
    val zone = clock.zone
    return agenda.days.map { day ->
      val allDay = day.events.filter { it.allDay }.map { event ->
        // all-day dates are UTC midnight with an exclusive end
        val first = event.start.atZone(java.time.ZoneOffset.UTC).toLocalDate()
        val last = event.end.atZone(java.time.ZoneOffset.UTC).toLocalDate().minusDays(1).let { if (it.isBefore(first)) first else it }
        DashboardAllDayEvent(event.title, event.calendarName, event.privateItem, event.description, event.location, event.url, first, last, event.calendarColor)
      }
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
          recurring = if (event.recurring) RECURRING_LABEL else null,
          color = event.calendarColor,
        )
      }
      val lists = day.todoLists.map { list ->
        DashboardTodoList(list.name, list.optional, list.todos.map { todo ->
          DashboardTodo(
            title = todo.title,
            // date-only TODOs carry UTC midnight, which is no time of day (it showed as 01:00)
            due = todo.due?.takeUnless { todo.dueAllDay }?.atZone(zone)?.toLocalTime(),
            done = todo.doneOnThatDay,
            private = todo.privateItem,
            recurring = if (todo.recurring) RECURRING_LABEL else null,
            overdue = if (todo.overdue) todo.due?.atZone(zone)?.format(OVERDUE_DATE) ?: OVERDUE_LABEL else null,
            description = todo.description,
            url = todo.url,
          )
        }, color = list.color)
      }
      DashboardDay(day.date, allDay, events, lists, baselines[day.date] ?: DashboardBaseline(0, 0, 0))
    }
  }

  private fun withLoad(username: String, from: LocalDate, to: LocalDate, days: List<DashboardDay>): List<DashboardDay> {
    val loads = runCatching { load.getLoad(username, from, to) }.getOrNull()?.getOrNull()?.associateBy(DayLoad::date).orEmpty()
    return days.map { day ->
      loads[day.date]?.let { day.copy(baseline = it.baseline, load = DashboardDayLoad(it.events, it.todos)) } ?: day.copy(baseline = null)
    }
  }

  private fun emptyDays(from: LocalDate, to: LocalDate, baselines: Map<LocalDate, DashboardBaseline>): List<DashboardDay> =
    (0..ChronoUnit.DAYS.between(from, to)).map { offset ->
      val date = from.plusDays(offset)
      DashboardDay(date, emptyList(), emptyList(), emptyList(), baselines[date] ?: DashboardBaseline(0, 0, 0))
    }

  private companion object : KLogging() {
    const val RECURRING_LABEL = "wiederkehrend"
    const val OVERDUE_LABEL = "überfällig"
    val OVERDUE_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy")
  }
}
