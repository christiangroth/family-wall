package de.chrgroth.familywall.adapter.`in`.web.personal

import com.fasterxml.jackson.annotation.JsonInclude
import de.chrgroth.familywall.domain.model.dashboard.DashboardAllDayEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocus
import de.chrgroth.familywall.domain.model.dashboard.DashboardSnapshot
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodo
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodoList
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import io.quarkus.runtime.annotations.RegisterForReflection
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

// JSON shape of GET /api/dashboard. It mirrors `window.WALL` of the approved mockup (docs/concepts/personal-dashboard/mockup/data.js), so the
// mockup's frontend can be used nearly unchanged. Dates are ISO strings, times "HH:mm".

@RegisterForReflection
@JsonInclude(JsonInclude.Include.NON_NULL)
data class DashboardDto(
  val now: String,
  val weather: DashboardWeatherDto?,
  val eventsToday: List<DashboardEventDto>,
  val allDayToday: List<DashboardAllDayDto>,
  val outlook: List<DashboardOutlookDayDto>,
  val days: List<DashboardDayDto>,
  val todoLists: List<DashboardTodoListDto>,
  val focus: DashboardFocusDto?,
  val birthdays: List<DashboardBirthdayDto>,
  val load: DashboardLoadDto,
  val systems: List<DashboardSystemDto>,
  val agendaUnavailable: Boolean = false,
  val systemsUnavailable: Boolean = false,
)

@RegisterForReflection
@JsonInclude(JsonInclude.Include.NON_NULL)
data class DashboardEventDto(
  val start: String,
  val end: String,
  val title: String?,
  val calendar: String,
  val private: Boolean?,
  val id: String?,
  val description: String?,
  val location: String?,
  val url: String?,
  val recurring: String?,
  val color: String? = null,
)

@RegisterForReflection
@JsonInclude(JsonInclude.Include.NON_NULL)
data class DashboardAllDayDto(
  val title: String?,
  val calendar: String,
  val private: Boolean?,
  val description: String? = null,
  val location: String? = null,
  val url: String? = null,
  val from: String? = null,
  val to: String? = null,
  val color: String? = null,
)

@RegisterForReflection
@JsonInclude(JsonInclude.Include.NON_NULL)
data class DashboardTodoDto(
  val title: String?,
  val due: String?,
  val done: Boolean,
  val private: Boolean?,
  val recurring: String?,
  val overdue: String?,
  val id: String?,
  val description: String?,
  val url: String?,
)

@RegisterForReflection
data class DashboardTodoListDto(val name: String, val collapsed: Boolean, val todos: List<DashboardTodoDto>, val color: String? = null)

@RegisterForReflection
data class DashboardDayDto(val date: String, val allDay: List<DashboardAllDayDto>, val events: List<DashboardEventDto>, val todoLists: List<DashboardTodoListDto>)

@RegisterForReflection
data class DashboardOutlookDayDto(val date: String, val label: String, val weekday: String, val allDay: List<String>, val events: List<DashboardEventDto>)

@RegisterForReflection
data class DashboardBaselineDto(val median: Int, val p25: Int, val p75: Int)

@RegisterForReflection
@JsonInclude(JsonInclude.Include.NON_NULL)
data class DashboardLoadDayDto(val date: String, val weekday: String, val label: String, val events: Int, val todos: Int, val baseline: DashboardBaselineDto?)

@RegisterForReflection
data class DashboardLoadDto(val method: String, val days: List<DashboardLoadDayDto>)

@RegisterForReflection
data class DashboardFocusStageDto(val name: String, val start: String, val end: String)

@RegisterForReflection
data class DashboardFocusGoalDto(val id: String, val title: String, val due: String?, val done: Boolean)

@RegisterForReflection
data class DashboardFocusProjectDto(val id: String, val name: String, val goals: List<DashboardFocusGoalDto>)

@RegisterForReflection
data class DashboardFocusDto(val stage: DashboardFocusStageDto, val projects: List<DashboardFocusProjectDto>)

@RegisterForReflection
data class DashboardBirthdayDto(val date: String, val name: String, val age: Int?, val inDays: Long)

@RegisterForReflection
data class DashboardSystemDto(val name: String, val status: String, val metric: String, val label: String, val detail: String)

@RegisterForReflection
data class DashboardWeatherCurrentDto(val temp: Int, val feelsLike: Int, val condition: String, val text: String, val wind: Int, val precipProb: Int)

@RegisterForReflection
data class DashboardWeatherTodayDto(val min: Int, val max: Int, val sunrise: String, val sunset: String)

@RegisterForReflection
data class DashboardWeatherHourDto(val time: String, val temp: Int, val condition: String)

@RegisterForReflection
data class DashboardWeatherDayDto(val day: String, val min: Int, val max: Int, val condition: String)

@RegisterForReflection
data class DashboardWeatherDto(
  val location: String,
  val current: DashboardWeatherCurrentDto,
  val today: DashboardWeatherTodayDto,
  val hourly: List<DashboardWeatherHourDto>,
  val days: List<DashboardWeatherDayDto>,
)

/** Localized labels the mapping needs (from the `personal` message bundle). */
data class DashboardLabels(val today: String, val tomorrow: String, val loadMethod: String, val weekdaysShort: List<String>, val weekdaysLong: List<String>)

/** Maps the domain [DashboardSnapshot] to the mockup's data shape; the first day of the snapshot is "today" for the frontend. */
object DashboardDtoMapper {
  private const val OUTLOOK_DAYS = 3
  private val COLOR = Regex("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")

  // Longer all-day titles (e.g. "1. Weihnachtstag") do not fit below the load columns, those days get their date as label instead.
  private const val LOAD_LABEL_MAX_LENGTH = 12
  private const val HOURLY_ENTRIES = 6
  private const val HOURLY_STEP = 2
  private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
  private val STAGE_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.")
  private val NOW: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

  fun map(snapshot: DashboardSnapshot, labels: DashboardLabels): DashboardDto {
    val first = snapshot.days.first()
    val today = snapshot.now.toLocalDate()
    val shortDay = { date: LocalDate -> labels.weekdaysShort[date.dayOfWeek.value - 1] }
    return DashboardDto(
      now = NOW.format(snapshot.now),
      weather = snapshot.weather?.let { weather(it, snapshot.now, shortDay) },
      eventsToday = first.events.map(::event),
      allDayToday = first.allDay.map(::allDay),
      outlook = snapshot.days.drop(1).take(OUTLOOK_DAYS).mapIndexed { i, day ->
        val titles = day.allDay.mapNotNull(DashboardAllDayEvent::title)
        val label = if (i == 0) labels.tomorrow else titles.firstOrNull() ?: labels.weekdaysLong[day.date.dayOfWeek.value - 1]
        DashboardOutlookDayDto(day.date.toString(), label, shortDay(day.date), titles, day.events.map(::event))
      },
      days = snapshot.days.drop(1).map(::day),
      todoLists = first.todoLists.map(::todoList),
      focus = snapshot.focus?.let(::focus),
      birthdays = snapshot.birthdays.map { DashboardBirthdayDto(it.date.toString(), it.name, it.age, ChronoUnit.DAYS.between(today, it.date)) },
      load = DashboardLoadDto(
        labels.loadMethod,
        snapshot.days.mapIndexed { i, day ->
          val label = when (i) {
            0 -> labels.today
            1 -> labels.tomorrow
            else -> day.allDay.firstNotNullOfOrNull { it.title?.takeIf { title -> title.length <= LOAD_LABEL_MAX_LENGTH } } ?: "${shortDay(day.date)} ${"%02d.%02d.".format(day.date.dayOfMonth, day.date.monthValue)}"
          }
          DashboardLoadDayDto(day.date.toString(), shortDay(day.date), label, day.eventCount, day.todoCount, day.baseline?.let(::baseline))
        },
      ),
      systems = snapshot.systems.map { DashboardSystemDto(it.name, it.status.name.lowercase(), it.metric, it.label, it.detail) },
      agendaUnavailable = snapshot.agendaUnavailable,
      systemsUnavailable = snapshot.systemsUnavailable,
    )
  }

  /** The stage is named by its period, e.g. "14.12.–27.12.". */
  fun focus(f: DashboardFocus) = DashboardFocusDto(
    DashboardFocusStageDto("${STAGE_DAY.format(f.stage.start)}–${STAGE_DAY.format(f.stage.end)}", f.stage.start.toString(), f.stage.end.toString()),
    f.projects.map { p -> DashboardFocusProjectDto(p.id, p.name, p.goals.map { DashboardFocusGoalDto(it.id, it.title, it.due?.toString(), it.done) }) },
  )

  private fun baseline(b: DashboardBaseline) = DashboardBaselineDto(b.median, b.p25, b.p75)

  private fun time(t: LocalTime): String = TIME.format(t)

  private fun flag(value: Boolean): Boolean? = if (value) true else null

  // Nextcloud sends #RRGGBB or #RRGGBBAA; only such values reach the page (they end up in a style attribute)
  private fun safeColor(color: String?): String? = color?.trim()?.takeIf { COLOR.matches(it) }?.take(7)

  private fun event(e: DashboardEvent) = DashboardEventDto(time(e.start), time(e.end), e.title, e.calendar, flag(e.private), e.id, e.description, e.location, e.url, e.recurring, safeColor(e.color))

  private fun allDay(a: DashboardAllDayEvent) =
    DashboardAllDayDto(a.title, a.calendar, flag(a.private), a.description, a.location, a.url, a.firstDay?.toString(), a.lastDay?.toString(), safeColor(a.color))

  private fun todo(t: DashboardTodo) = DashboardTodoDto(t.title, t.due?.let(::time), t.done, flag(t.private), t.recurring, t.overdue, t.id, t.description, t.url)

  private fun todoList(l: DashboardTodoList) = DashboardTodoListDto(l.name, l.collapsed, l.todos.map(::todo), safeColor(l.color))

  private fun day(d: DashboardDay) = DashboardDayDto(d.date.toString(), d.allDay.map(::allDay), d.events.map(::event), d.todoLists.map(::todoList))

  private fun weather(w: WeatherForecast, now: LocalDateTime, shortDay: (LocalDate) -> String): DashboardWeatherDto {
    val c = w.current
    val hourly = w.hourly.filter { it.time.isAfter(now) }.filterIndexed { i, _ -> i % HOURLY_STEP == 0 }.take(HOURLY_ENTRIES)
    return DashboardWeatherDto(
      location = w.location.name,
      current = DashboardWeatherCurrentDto(
        c.temperatureCelsius.roundToInt(), c.apparentTemperatureCelsius.roundToInt(), c.condition.name.lowercase(), c.conditionText, c.windSpeedKmh.roundToInt(),
        c.precipitationProbabilityPercent ?: 0,
      ),
      today = w.today?.let { t ->
        DashboardWeatherTodayDto(
          t.minTemperatureCelsius.roundToInt(), t.maxTemperatureCelsius.roundToInt(), t.sunrise?.let { time(it.toLocalTime()) } ?: "", t.sunset?.let { time(it.toLocalTime()) } ?: "",
        )
      } ?: DashboardWeatherTodayDto(c.temperatureCelsius.roundToInt(), c.temperatureCelsius.roundToInt(), "", ""),
      hourly = hourly.map { DashboardWeatherHourDto(it.time.hour.toString(), it.temperatureCelsius.roundToInt(), it.condition.name.lowercase()) },
      days = w.days.map { DashboardWeatherDayDto(shortDay(it.date), it.minTemperatureCelsius.roundToInt(), it.maxTemperatureCelsius.roundToInt(), it.condition.name.lowercase()) },
    )
  }
}
