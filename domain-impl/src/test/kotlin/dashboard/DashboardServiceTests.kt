package de.chrgroth.familywall.domain.dashboard

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.model.dashboard.DashboardAllDayEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.dashboard.DashboardBirthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardDay
import de.chrgroth.familywall.domain.model.dashboard.DashboardEvent
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocus
import de.chrgroth.familywall.domain.model.dashboard.DashboardFocusStage
import de.chrgroth.familywall.domain.model.dashboard.DashboardSourceData
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodo
import de.chrgroth.familywall.domain.model.dashboard.DashboardTodoList
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.model.weather.CurrentWeather
import de.chrgroth.familywall.domain.model.weather.WeatherCondition
import de.chrgroth.familywall.domain.model.weather.WeatherForecast
import de.chrgroth.familywall.domain.model.weather.WeatherLocation
import de.chrgroth.familywall.domain.port.`in`.dashboard.DashboardFocusPort
import de.chrgroth.familywall.domain.port.out.dashboard.DashboardDataPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class DashboardServiceTests {
  private val users: UserRepositoryPort = mockk()
  private val data: DashboardDataPort = mockk()
  private val weather: WeatherQueryPort = mockk()
  private val focusPort: DashboardFocusPort = mockk()
  private val zone = ZoneId.of("Europe/Berlin")
  private val clock = Clock.fixed(Instant.parse("2026-12-22T09:40:12Z"), zone)
  private val service = DashboardService(users, data, weather, focusPort, clock)
  private val owner = User(UserId("owner-id"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val today = LocalDate.of(2026, 12, 22)
  private val now = LocalDateTime.of(2026, 12, 22, 10, 40)

  private val privateEvent = DashboardEvent(
    LocalTime.of(16, 30), LocalTime.of(17, 0), "Geheimer Termin", "Privat", private = true, id = "x", description = "geheim", location = "Ort", url = "https://x",
    recurring = "täglich",
  )
  private val publicEvent = DashboardEvent(LocalTime.of(11, 0), LocalTime.of(12, 0), "Review", "Arbeit", description = "Agenda")
  private val privateTodo = DashboardTodo(
    "Geschenk kaufen", LocalTime.of(17, 0), done = true, private = true, recurring = "monatlich", overdue = "seit gestern", id = "y", description = "geheim",
    url = "https://y",
  )
  private val publicTodo = DashboardTodo("Einkaufen", LocalTime.of(13, 0), description = "Liste")

  private fun day(date: LocalDate) = DashboardDay(
    date = date,
    allDay = listOf(DashboardAllDayEvent("Geheim ganztägig", "Privat", private = true), DashboardAllDayEvent("Feiertag", "Familie")),
    events = listOf(publicEvent, privateEvent),
    todoLists = listOf(
      DashboardTodoList("Haushalt", false, listOf(publicTodo, privateTodo)),
      DashboardTodoList("Fun", true, listOf(DashboardTodo("Spielen"))),
    ),
    baseline = DashboardBaseline(20, 15, 25),
  )

  private val sampleWeather = WeatherForecast(
    WeatherLocation("Beispiel", 0.0, 0.0), "Europe/Berlin", CurrentWeather(3.0, -1.0, 3, WeatherCondition.CLOUDY, "Bedeckt", 18.0, 20),
    null, emptyList(), emptyList(), null, Instant.EPOCH,
  )

  private fun source(from: LocalDate, to: LocalDate) = DashboardSourceData(
    days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.map(::day).toList().reversed(),
    birthdays = listOf(
      DashboardBirthday(today.minusDays(1), "Gestern", 30),
      DashboardBirthday(today.plusDays(27), "Später", 40),
      DashboardBirthday(today.plusDays(5), "Bald", 50),
      DashboardBirthday(today.plusDays(29), "Zu spät", 60),
    ),
    systems = emptyList(),
    sampleWeather = sampleWeather,
  )

  private val focus = DashboardFocus(DashboardFocusStage(today.minusDays(3), today.plusDays(10)), emptyList())

  init {
    every { users.findByUsername(owner.username) } returns owner
    every { users.findByUsername(Username("bob")) } returns null
    every { data.load(any(), any(), any(), any()) } answers { source(secondArg(), thirdArg()) }
    every { weather.getWeather("alice") } returns WeatherError.LOCATION_NOT_CONFIGURED.left()
    every { focusPort.getFocus("alice", today) } returns focus.right()
  }

  @Test
  fun `takes the focus of the dashboard day from the own planning`() {
    assertThat(service.getDashboard("alice", today, today).getOrNull()!!.focus).isEqualTo(focus)
  }

  @Test
  fun `has no focus when the planning cannot deliver one`() {
    every { focusPort.getFocus("alice", today) } returns StagePlanningError.USER_NOT_FOUND.left()

    assertThat(service.getDashboard("alice", today, today).getOrNull()!!.focus).isNull()
  }

  @Test
  fun `accepts a range of 29 days and returns one day per date in order`() {
    val result = service.getDashboard("alice", today, today.plusDays(28)).getOrNull()!!

    assertThat(result.days).hasSize(29)
    assertThat(result.days.map { it.date }).isSorted
    assertThat(result.days.first().date).isEqualTo(today)
    assertThat(result.now).isEqualTo(now)
    verify { data.load("alice", today, today.plusDays(28), now) }
  }

  @Test
  fun `accepts a single day`() {
    assertThat(service.getDashboard("alice", today, today).getOrNull()!!.days).hasSize(1)
  }

  @Test
  fun `rejects more than 29 days and reversed ranges`() {
    assertThat(service.getDashboard("alice", today, today.plusDays(29))).isEqualTo(DashboardError.INVALID_RANGE.left())
    assertThat(service.getDashboard("alice", today, today.minusDays(1))).isEqualTo(DashboardError.INVALID_RANGE.left())
  }

  @Test
  fun `rejects unknown users`() {
    assertThat(service.getDashboard("bob", today, today)).isEqualTo(DashboardError.USER_NOT_FOUND.left())
    assertThat(service.getDashboard(" ", today, today)).isEqualTo(DashboardError.USER_NOT_FOUND.left())
  }

  @Test
  fun `strips private events down to time, calendar and private flag`() {
    val events = service.getDashboard("alice", today, today).getOrNull()!!.days.single().events

    assertThat(events.first()).isEqualTo(publicEvent)
    assertThat(events.last()).isEqualTo(DashboardEvent(LocalTime.of(16, 30), LocalTime.of(17, 0), null, "Privat", private = true))
  }

  @Test
  fun `strips private todos down to due time, done flag and private flag but keeps the list`() {
    val lists = service.getDashboard("alice", today, today).getOrNull()!!.days.single().todoLists

    assertThat(lists.first().name).isEqualTo("Haushalt")
    assertThat(lists.first().todos.first()).isEqualTo(publicTodo)
    assertThat(lists.first().todos.last()).isEqualTo(DashboardTodo(null, LocalTime.of(17, 0), done = true, private = true))
  }

  @Test
  fun `strips the title of private all-day events`() {
    val allDay = service.getDashboard("alice", today, today).getOrNull()!!.days.single().allDay

    assertThat(allDay).containsExactly(DashboardAllDayEvent(null, "Privat", private = true), DashboardAllDayEvent("Feiertag", "Familie"))
  }

  @Test
  fun `load counts events and todos of non-collapsed lists only`() {
    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.eventCount).isEqualTo(2)
    assertThat(day.todoCount).isEqualTo(2)
  }

  @Test
  fun `keeps birthdays of the next four weeks in date order`() {
    val birthdays = service.getDashboard("alice", today, today).getOrNull()!!.birthdays

    assertThat(birthdays.map { it.name }).containsExactly("Bald", "Später")
  }

  @Test
  fun `uses sample weather without configured location`() {
    assertThat(service.getDashboard("alice", today, today).getOrNull()!!.weather).isEqualTo(sampleWeather)
  }

  @Test
  fun `uses real weather when a location is configured`() {
    val real = sampleWeather.copy(location = WeatherLocation("München", 48.1, 11.6))
    every { weather.getWeather("alice") } returns real.right()

    assertThat(service.getDashboard("alice", today, today).getOrNull()!!.weather).isEqualTo(real)
  }

  @Test
  fun `shows no weather instead of sample weather when the real weather fails`() {
    every { weather.getWeather("alice") } returns WeatherError.REMOTE_FAILURE.left()

    assertThat(service.getDashboard("alice", today, today).getOrNull()!!.weather).isNull()
  }

  @Test
  fun `today follows the clock`() {
    assertThat(service.today()).isEqualTo(today)
  }
}
