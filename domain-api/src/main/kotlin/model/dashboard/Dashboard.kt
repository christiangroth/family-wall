package de.chrgroth.familywall.domain.model.dashboard

import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Maximum number of days (today included) one dashboard request may cover: today plus four full weeks. */
const val DASHBOARD_MAX_DAYS = 29

/** A timed appointment. Private entries keep only their times and calendar, see [DashboardEvent.stripped]. */
data class DashboardEvent(
  val start: LocalTime,
  val end: LocalTime,
  val title: String?,
  val calendar: String,
  val private: Boolean = false,
  val id: String? = null,
  val description: String? = null,
  val location: String? = null,
  val url: String? = null,
  val recurring: String? = null,
  /** Calendar color from Nextcloud (e.g. "#0082c9"), null when the calendar has none. */
  val color: String? = null,
) {
  fun stripped(): DashboardEvent = if (private) DashboardEvent(start = start, end = end, title = null, calendar = calendar, private = true, color = color) else this
}

data class DashboardAllDayEvent(
  val title: String?,
  val calendar: String,
  val private: Boolean = false,
  val description: String? = null,
  val location: String? = null,
  val url: String? = null,
  /** First and last day (inclusive) of the event, for multi-day events in the detail view. */
  val firstDay: LocalDate? = null,
  val lastDay: LocalDate? = null,
  val color: String? = null,
) {
  fun stripped(): DashboardAllDayEvent = if (private) copy(title = null, description = null, location = null, url = null) else this
}

/** A TODO due on a day. Private entries keep only their planned time and the private flag, see [DashboardTodo.stripped]. */
data class DashboardTodo(
  val title: String?,
  val due: LocalTime? = null,
  val done: Boolean = false,
  val private: Boolean = false,
  val recurring: String? = null,
  val overdue: String? = null,
  val id: String? = null,
  val description: String? = null,
  val url: String? = null,
) {
  /** Private TODOs keep whether they are done and recurring: the dashboard sorts them into the routines and checks them off without showing content. */
  fun stripped(): DashboardTodo = if (private) DashboardTodo(title = null, due = due, done = done, private = true, recurring = recurring) else this
}

/** A TODO list; collapsed lists are optional ("fun") lists shown with their count only and excluded from the load. */
data class DashboardTodoList(val name: String, val collapsed: Boolean, val todos: List<DashboardTodo>, val color: String? = null) {
  fun stripped(): DashboardTodoList = copy(todos = todos.map(DashboardTodo::stripped))
}

/** What is "normal" for a day: median and typical range (p25..p75) of the item count on the same weekday in the past. */
data class DashboardBaseline(val median: Int, val p25: Int, val p75: Int)

/** Weighted load counts of a day, computed from the user's calendars independently of the entries shown. */
data class DashboardDayLoad(val events: Int, val todos: Int)

data class DashboardDay(
  val date: LocalDate,
  val allDay: List<DashboardAllDayEvent>,
  val events: List<DashboardEvent>,
  val todoLists: List<DashboardTodoList>,
  /** `null` while no history exists yet (e.g. right after connecting Nextcloud). */
  val baseline: DashboardBaseline?,
  /** Counted load of the day; without it the load is derived from the entries shown. */
  val load: DashboardDayLoad? = null,
) {
  /** Load counts: timed events, and TODOs of non-collapsed lists (or the counted [load], if present). */
  val eventCount: Int get() = load?.events ?: events.size
  val todoCount: Int get() = load?.todos ?: todoLists.filterNot(DashboardTodoList::collapsed).sumOf { it.todos.size }

  fun stripped(): DashboardDay = copy(
    allDay = allDay.map(DashboardAllDayEvent::stripped),
    events = events.map(DashboardEvent::stripped),
    todoLists = todoLists.map(DashboardTodoList::stripped),
  )
}

/** The stage of the user's planning rhythm the dashboard day falls into; [end] is its last day (inclusive). */
data class DashboardFocusStage(val start: LocalDate, val end: LocalDate)

/** A goal of a focus project; ids are those of the project goal, so the dashboard can change it directly. */
data class DashboardFocusGoal(val id: String, val title: String, val due: LocalDate?, val done: Boolean)
data class DashboardFocusProject(val id: String, val name: String, val goals: List<DashboardFocusGoal>)

/** The user's own focus: the current stage with the projects planned for it. */
data class DashboardFocus(val stage: DashboardFocusStage, val projects: List<DashboardFocusProject>)

/** A birthday; [age] is the age the person turns, unknown (null) without a birth year. */
data class DashboardBirthday(val date: LocalDate, val name: String, val age: Int?)

enum class DashboardSystemStatus { OK, WARN, DOWN }

data class DashboardSystem(val name: String, val status: DashboardSystemStatus, val metric: String, val label: String, val detail: String)

/** Raw dashboard content delivered by a [de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort], before privacy rules are applied. */
data class DashboardSourceData(
  val days: List<DashboardDay>,
  val birthdays: List<DashboardBirthday>,
  val systems: List<DashboardSystem>,
  val sampleWeather: WeatherForecast?,
)

/** The dashboard for one user and date range, private entries already stripped of their content. */
data class DashboardSnapshot(
  val now: LocalDateTime,
  val from: LocalDate,
  val to: LocalDate,
  val days: List<DashboardDay>,
  val weather: WeatherForecast?,
  val focus: DashboardFocus?,
  val birthdays: List<DashboardBirthday>,
  val systems: List<DashboardSystem>,
  val agendaUnavailable: Boolean = false,
  val systemsUnavailable: Boolean = false,
)
