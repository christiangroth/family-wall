package de.chrgroth.familywall.domain.dashboard

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DashboardError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.error.WeatherError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.Agenda
import de.chrgroth.familywall.domain.model.calendar.AgendaDay
import de.chrgroth.familywall.domain.model.calendar.AgendaEvent
import de.chrgroth.familywall.domain.model.calendar.AgendaTodo
import de.chrgroth.familywall.domain.model.calendar.AgendaTodoList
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
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.`in`.load.LoadPort
import de.chrgroth.familywall.domain.model.load.DayLoad
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.port.weather.WeatherQueryPort
import de.chrgroth.familywall.domain.port.grafana.GetSystemStatusForUserPort
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.error.GrafanaError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystem
import de.chrgroth.familywall.domain.model.dashboard.DashboardSystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatus
import de.chrgroth.familywall.domain.model.grafana.SystemStatusView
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
  private val agenda: AgendaPort = mockk()
  private val load: LoadPort = mockk()
  private val zone = ZoneId.of("Europe/Berlin")
  private val clock = Clock.fixed(Instant.parse("2026-12-22T09:40:12Z"), zone)
  private val systemStatus: GetSystemStatusForUserPort = mockk()
  private val birthdaysPort: BirthdaysPort = mockk()
  private val service = DashboardService(users, data, DashboardWidgets(weather, systemStatus, birthdaysPort), focusPort, agenda, load, clock)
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
    every { systemStatus.getSystemStatus("alice") } returns GrafanaError.NOT_CONNECTED.left()
    every { birthdaysPort.getBirthdays("alice") } returns NextcloudError.NOT_CONNECTED.left()
    every { focusPort.getFocus("alice", today) } returns focus.right()
    every { agenda.getAgenda("alice", any(), any()) } returns NextcloudError.NOT_CONNECTED.left()
    every { load.getLoad("alice", any(), any()) } returns NextcloudError.NOT_CONNECTED.left()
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

  private fun agendaEvent(day: Long, hour: Int, title: String, calendar: String = "Arbeit", private: Boolean = false, allDay: Boolean = false) = AgendaEvent(
    today.plusDays(day).atTime(hour, 0).atZone(zone).toInstant(), today.plusDays(day).atTime(hour + 1, 0).atZone(zone).toInstant(), allDay, title,
    "Beschreibung", "Ort", "https://example.org", calendar, null, private,
  )

  private fun agendaTodo(title: String, list: String, optional: Boolean = false, private: Boolean = false, overdue: Boolean = false) = AgendaTodo(
    title, today.atTime(14, 0).atZone(zone).toInstant(), recurring = true, doneOnThatDay = false, overdue = overdue,
    description = "Notiz", url = "https://example.org/todo", listName = list, optional = optional, privateItem = private,
  )

  private fun connectedAgenda(to: LocalDate, perDay: (Long) -> AgendaDay) {
    val days = (0..java.time.temporal.ChronoUnit.DAYS.between(today, to)).map(perDay)
    every { agenda.getAgenda("alice", today, to) } returns Agenda(today, to, days).right()
  }

  @Test
  fun `takes load counts and baselines from the load port when the agenda is connected`() {
    connectedAgenda(today.plusDays(1)) { offset -> AgendaDay(today.plusDays(offset), listOf(agendaEvent(offset, 9, "Termin $offset")), emptyList()) }
    every { load.getLoad("alice", today, today.plusDays(1)) } returns listOf(
      DayLoad(today, 3, 4, DashboardBaseline(5, 4, 8)),
      DayLoad(today.plusDays(1), 1, 0, null),
    ).right()

    val days = service.getDashboard("alice", today, today.plusDays(1)).getOrNull()!!.days

    assertThat(days.map { it.eventCount to it.todoCount }).containsExactly(3 to 4, 1 to 0)
    assertThat(days.map { it.baseline }).containsExactly(DashboardBaseline(5, 4, 8), null)
  }

  @Test
  fun `shows connected days without baseline when the load cannot be computed`() {
    connectedAgenda(today) { offset -> AgendaDay(today.plusDays(offset), listOf(agendaEvent(offset, 9, "Termin")), emptyList()) }
    every { load.getLoad("alice", today, today) } returns NextcloudError.REMOTE_FAILURE.left()

    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.baseline).isNull()
    assertThat(day.eventCount).isEqualTo(1)
  }

  @Test
  fun `keeps the sample load without connection`() {
    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.baseline).isEqualTo(DashboardBaseline(20, 15, 25))
    verify(exactly = 0) { load.getLoad(any(), any(), any()) }
  }

  @Test
  fun `takes events per day from the connected agenda for today, the outlook and the navigation`() {
    connectedAgenda(today.plusDays(28)) { offset ->
      AgendaDay(today.plusDays(offset), listOf(agendaEvent(offset, 9, "Termin $offset")), emptyList())
    }

    val result = service.getDashboard("alice", today, today.plusDays(28)).getOrNull()!!

    assertThat(result.days).hasSize(29)
    assertThat(result.days.map { it.events.single().title }).isEqualTo((0..28).map { "Termin $it" })
    assertThat(result.days[1].events.single()).isEqualTo(
      DashboardEvent(LocalTime.of(9, 0), LocalTime.of(10, 0), "Termin 1", "Arbeit", description = "Beschreibung", location = "Ort", url = "https://example.org"),
    )
    assertThat(result.days.flatMap { it.events }).doesNotContain(publicEvent)
    assertThat(result.agendaUnavailable).isFalse()
  }

  @Test
  fun `separates all day events and takes the baseline from the load, never from sample data`() {
    connectedAgenda(today) { AgendaDay(today, listOf(agendaEvent(0, 0, "Urlaub", allDay = true).copy(start = today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), end = today.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant()), agendaEvent(0, 8, "Daily")), emptyList()) }

    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.allDay.map { it.copy(description = null, location = null, url = null, firstDay = null, lastDay = null) }).containsExactly(DashboardAllDayEvent("Urlaub", "Arbeit"))
    assertThat(day.allDay.single().let { Triple(it.description, it.firstDay, it.lastDay) }).isEqualTo(Triple("Beschreibung", today, today))
    assertThat(day.events.map { it.title }).containsExactly("Daily")
    assertThat(day.baseline).isNull()
  }

  @Test
  fun `a todo due on a date without time of day shows no time`() {
    connectedAgenda(today) {
      AgendaDay(today, emptyList(), listOf(
        AgendaTodoList("Familie", false, listOf(agendaTodo("Elternabend", "Familie").copy(due = today.atStartOfDay(java.time.ZoneOffset.UTC).toInstant(), dueAllDay = true))),
      ))
    }

    val todo = service.getDashboard("alice", today, today).getOrNull()!!.days.single().todoLists.single().todos.single()

    assertThat(todo.title).isEqualTo("Elternabend")
    assertThat(todo.due).isNull()
  }

  @Test
  fun `passes the Nextcloud calendar colors on to events, all-day events and todo lists`() {
    connectedAgenda(today) {
      AgendaDay(
        today,
        listOf(agendaEvent(0, 9, "Daily").copy(calendarColor = "#0082c9"), agendaEvent(0, 0, "Urlaub", allDay = true).copy(calendarColor = "#e9322d")),
        listOf(AgendaTodoList("Haushalt", false, listOf(agendaTodo("Müll", "Haushalt")), color = "#49a64e")),
      )
    }

    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.events.single().color).isEqualTo("#0082c9")
    assertThat(day.allDay.single().color).isEqualTo("#e9322d")
    assertThat(day.todoLists.single().color).isEqualTo("#49a64e")
  }

  @Test
  fun `marks events of a series as recurring`() {
    connectedAgenda(today) { AgendaDay(today, listOf(agendaEvent(0, 9, "Sport").copy(recurring = true), agendaEvent(0, 11, "Einmalig")), emptyList()) }

    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.events.map { it.title to it.recurring }).containsExactly("Sport" to "wiederkehrend", "Einmalig" to null)
  }

  @Test
  fun `maps todo lists per day and collapses optional lists`() {
    connectedAgenda(today) {
      AgendaDay(today, emptyList(), listOf(
        AgendaTodoList("Haushalt", false, listOf(agendaTodo("Müll rausbringen", "Haushalt", overdue = true))),
        AgendaTodoList("Spaß", true, listOf(agendaTodo("Brettspiel", "Spaß", optional = true))),
      ))
    }

    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.todoLists.map { it.name to it.collapsed }).containsExactly("Haushalt" to false, "Spaß" to true)
    assertThat(day.todoLists.first().todos.single()).isEqualTo(
      DashboardTodo("Müll rausbringen", LocalTime.of(14, 0), recurring = "wiederkehrend", overdue = "überfällig", description = "Notiz", url = "https://example.org/todo"),
    )
    assertThat(day.todoCount).isEqualTo(1)
  }

  @Test
  fun `strips private agenda items down to time, calendar or list and the private flag`() {
    connectedAgenda(today) {
      AgendaDay(
        today,
        listOf(agendaEvent(0, 10, "Arzt", calendar = "Privat", private = true), agendaEvent(0, 0, "Geheim", calendar = "Privat", private = true, allDay = true)),
        listOf(AgendaTodoList("Privat", false, listOf(agendaTodo("Geschenk", "Privat", private = true, overdue = true)))),
      )
    }

    val day = service.getDashboard("alice", today, today).getOrNull()!!.days.single()

    assertThat(day.events.single()).isEqualTo(DashboardEvent(LocalTime.of(10, 0), LocalTime.of(11, 0), null, "Privat", private = true))
    assertThat(day.allDay.single().copy(firstDay = null, lastDay = null)).isEqualTo(DashboardAllDayEvent(null, "Privat", private = true))
    assertThat(day.todoLists.single()).isEqualTo(DashboardTodoList("Privat", false, listOf(DashboardTodo(null, LocalTime.of(14, 0), private = true, recurring = "wiederkehrend"))))
  }

  @Test
  fun `keeps the sample agenda without a nextcloud connection`() {
    val result = service.getDashboard("alice", today, today).getOrNull()!!

    assertThat(result.days.single().events).contains(publicEvent)
    assertThat(result.agendaUnavailable).isFalse()
  }

  @Test
  fun `shows empty days with a hint flag when the agenda fails, keeping the rest of the dashboard`() {
    every { agenda.getAgenda("alice", today, today.plusDays(2)) } returns NextcloudError.REMOTE_FAILURE.left()

    val result = service.getDashboard("alice", today, today.plusDays(2)).getOrNull()!!

    assertThat(result.agendaUnavailable).isTrue()
    assertThat(result.days.map { it.date }).containsExactly(today, today.plusDays(1), today.plusDays(2))
    assertThat(result.days).allSatisfy { assertThat(it.events + it.allDay + it.todoLists).isEmpty() }
    assertThat(result.focus).isEqualTo(focus)
    assertThat(result.birthdays).isNotEmpty()
  }

  @Test
  fun `treats an exception of the agenda like a failed fetch`() {
    every { agenda.getAgenda("alice", today, today) } throws IllegalStateException("boom")

    val result = service.getDashboard("alice", today, today).getOrNull()!!

    assertThat(result.agendaUnavailable).isTrue()
    assertThat(result.days.single().events).isEmpty()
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
    assertThat(lists.first().todos.last()).isEqualTo(DashboardTodo(null, LocalTime.of(17, 0), done = true, private = true, recurring = "monatlich"))
  }

  @Test
  fun `strips the title of private all-day events`() {
    val allDay = service.getDashboard("alice", today, today).getOrNull()!!.days.single().allDay

    assertThat(allDay.map { it.copy(description = null, location = null, url = null, firstDay = null, lastDay = null) }).containsExactly(DashboardAllDayEvent(null, "Privat", private = true), DashboardAllDayEvent("Feiertag", "Familie"))
    assertThat(allDay.first().let { listOf(it.description, it.location, it.url) }).containsOnlyNulls()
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
  fun `uses real systems and birthdays when Grafana and Nextcloud are connected`() {
    every { systemStatus.getSystemStatus("alice") } returns listOf(SystemStatusView("NAS", SystemStatus.DOWN, "0%", "Verfügbarkeit", "nicht erreichbar")).right()
    every { birthdaysPort.getBirthdays("alice") } returns listOf(Birthday("Oma", today.plusDays(2), 2, 80)).right()

    val result = service.getDashboard("alice", today, today).getOrNull()!!

    assertThat(result.systems).containsExactly(DashboardSystem("NAS", DashboardSystemStatus.DOWN, "0%", "Verfügbarkeit", "nicht erreichbar"))
    assertThat(result.systemsUnavailable).isFalse()
    assertThat(result.birthdays).containsExactly(DashboardBirthday(today.plusDays(2), "Oma", 80))
  }

  @Test
  fun `flags the systems as unavailable but still renders the rest when Grafana fails`() {
    every { systemStatus.getSystemStatus("alice") } returns GrafanaError.REMOTE_FAILURE.left()

    val result = service.getDashboard("alice", today, today).getOrNull()!!

    assertThat(result.systems).isEmpty()
    assertThat(result.systemsUnavailable).isTrue()
    assertThat(result.days).hasSize(1)
    assertThat(result.birthdays).isNotEmpty()
  }

  @Test
  fun `today follows the clock`() {
    assertThat(service.today()).isEqualTo(today)
  }
}
