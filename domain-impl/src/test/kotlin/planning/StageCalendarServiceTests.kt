package de.chrgroth.familywall.domain.planning

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.StagePlanningError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.planning.PlannedStage
import de.chrgroth.familywall.domain.model.planning.PlanningRhythm
import de.chrgroth.familywall.domain.model.planning.PlanningRhythmUnit
import de.chrgroth.familywall.domain.model.planning.PlanningRules
import de.chrgroth.familywall.domain.model.planning.Stage
import de.chrgroth.familywall.domain.model.planning.StageCalendarEntryKind
import de.chrgroth.familywall.domain.model.planning.StagePlanningOverview
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.planning.StagePlanningPort
import de.chrgroth.familywall.domain.port.out.calendar.FetchWindow
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.PlanningRhythmRepositoryPort
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.personal.FakeTokenEncryption
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class StageCalendarServiceTests {

  private val stagePlanning: StagePlanningPort = mockk()
  private val rhythmRepository: PlanningRhythmRepositoryPort = mockk()
  private val personalCalendarRepository: PersonalCalendarRepositoryPort = mockk()
  private val workingHoursRepository: WorkingHoursRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val icalFetch: ICalFetchPort = mockk()
  private val service = StageCalendarService(
    stagePlanning,
    rhythmRepository,
    personalCalendarRepository,
    workingHoursRepository,
    userRepository,
    icalFetch,
    FakeTokenEncryption.credentialEncryption(),
  )

  private val owner = User(UserId("owner"), Username("owner"), "hash", setOf(UserRole.USER), Instant.now())
  private val berlin = ZoneId.of("Europe/Berlin")
  private val today = LocalDate.parse("2026-10-07")

  // current: Mon 2026-10-05 .. Sun 2026-10-18, next: Mon 2026-10-19 .. Sun 2026-11-01 (DST ends 2026-10-25)
  private val current = Stage(LocalDate.parse("2026-10-05"), LocalDate.parse("2026-10-19"))
  private val next = Stage(LocalDate.parse("2026-10-19"), LocalDate.parse("2026-11-02"))

  private val calendar =
    PersonalCalendar(PersonalCalendarId("cal"), owner.id, "Privat", "https://cloud.example/privat", "#ff0000", FakeTokenEncryption.encryptedCredentials("chris", "pw"))
  private val tasks = PersonalCalendar(PersonalCalendarId("tasks"), owner.id, "Haushalt", "https://cloud.example/tasks", "#00ff00", kind = PersonalCalendarKind.TASKS)

  private val window = slot<FetchWindow>()

  init {
    every { userRepository.findByUsername(owner.username) } returns owner
    every { stagePlanning.getOverview("owner", today) } returns
      StagePlanningOverview(PlanningRules(), PlannedStage(current, null, true), PlannedStage(next, null, true), emptyList()).right()
    every { rhythmRepository.findByOwnerId(owner.id) } returns PlanningRhythm(owner.id, PlanningRhythmUnit.WEEKS, 2, current.start)
    every { personalCalendarRepository.findByOwnerId(owner.id) } returns listOf(calendar, tasks)
    every { workingHoursRepository.findByOwnerId(owner.id) } returns
      WorkingHours(owner.id, listOf(WorkingTimeRange(DayOfWeek.MONDAY, LocalTime.of(8, 0), LocalTime.of(16, 30))))
    every { icalFetch.fetch(calendar.icalUrl, "chris", "pw", capture(window)) } returns emptyList<FetchedICalEvent>().right()
    every { icalFetch.fetchTasks(tasks.icalUrl, null, null, any()) } returns emptyList<FetchedICalTask>().right()
  }

  private fun events(vararg events: FetchedICalEvent) {
    every { icalFetch.fetch(calendar.icalUrl, "chris", "pw", capture(window)) } returns events.toList().right()
  }

  private fun day(date: String) = service.getStageCalendar("owner", next.start, today, berlin).getOrNull()!!.days.single { it.date == LocalDate.parse(date) }

  @Test
  fun `only the current and the next stage can be shown`() {
    assertThat(service.getStageCalendar("owner", LocalDate.parse("2026-09-21"), today, berlin)).isEqualTo(StagePlanningError.STAGE_NOT_EDITABLE.left())
  }

  @Test
  fun `calendar covers every day of the stage and fetches with a window around it`() {
    val stageCalendar = service.getStageCalendar("owner", next.start, today, berlin).getOrNull()!!

    assertThat(stageCalendar.stage).isEqualTo(next)
    assertThat(stageCalendar.days.map { it.date }).hasSize(14).startsWith(next.start).endsWith(next.lastDay)
    assertThat(window.captured.from).isBefore(next.start.atStartOfDay(berlin).toInstant())
    assertThat(window.captured.to).isAfter(next.endExclusive.atStartOfDay(berlin).toInstant())
  }

  @Test
  fun `calendar is week aligned for week rhythms and seven day rhythms only`() {
    fun isWeekAligned(unit: PlanningRhythmUnit, length: Int): Boolean {
      every { rhythmRepository.findByOwnerId(owner.id) } returns PlanningRhythm(owner.id, unit, length, current.start)
      return service.getStageCalendar("owner", next.start, today, berlin).getOrNull()!!.isWeekAligned
    }

    assertThat(isWeekAligned(PlanningRhythmUnit.WEEKS, 2)).isTrue()
    assertThat(isWeekAligned(PlanningRhythmUnit.WEEKS, 1)).isTrue()
    assertThat(isWeekAligned(PlanningRhythmUnit.DAYS, 7)).isTrue()
    assertThat(isWeekAligned(PlanningRhythmUnit.DAYS, 14)).isFalse()
    assertThat(isWeekAligned(PlanningRhythmUnit.DAYS, 10)).isFalse()
  }

  @Test
  fun `timed events are shown in the user's zone, also across the daylight saving change`() {
    events(
      FetchedICalEvent("Zahnarzt", Instant.parse("2026-10-20T06:00:00Z"), Instant.parse("2026-10-20T07:00:00Z")),
      FetchedICalEvent("Bandprobe", Instant.parse("2026-10-27T18:00:00Z"), Instant.parse("2026-10-27T20:00:00Z")),
    )

    val dentist = day("2026-10-20").entries.single { it.title == "Zahnarzt" }
    assertThat(dentist.start).isEqualTo(LocalTime.of(8, 0))
    assertThat(dentist.end).isEqualTo(LocalTime.of(9, 0))
    assertThat(dentist.sourceName).isEqualTo("Privat")
    assertThat(dentist.color).isEqualTo("#ff0000")

    val rehearsal = day("2026-10-27").entries.single { it.title == "Bandprobe" }
    assertThat(rehearsal.start).isEqualTo(LocalTime.of(19, 0))
  }

  @Test
  fun `all-day and multi-day entries are shown on every covered day`() {
    events(
      FetchedICalEvent("Urlaub", Instant.parse("2026-10-21T00:00:00Z"), Instant.parse("2026-10-23T00:00:00Z"), isAllDay = true),
      FetchedICalEvent("Festival", Instant.parse("2026-10-23T16:00:00Z"), Instant.parse("2026-10-24T21:00:00Z")),
    )

    assertThat(day("2026-10-20").entries.map { it.title }).doesNotContain("Urlaub")
    assertThat(day("2026-10-21").entries.single { it.title == "Urlaub" }.isAllDay).isTrue()
    assertThat(day("2026-10-22").entries.map { it.title }).contains("Urlaub")
    assertThat(day("2026-10-23").entries.map { it.title }).doesNotContain("Urlaub")

    val firstDay = day("2026-10-23").entries.single { it.title == "Festival" }
    assertThat(firstDay.start).isEqualTo(LocalTime.of(18, 0))
    assertThat(firstDay.end).isNull()
    val secondDay = day("2026-10-24").entries.single { it.title == "Festival" }
    assertThat(secondDay.start).isNull()
    assertThat(secondDay.end).isEqualTo(LocalTime.of(23, 0))
  }

  @Test
  fun `tasks appear on their due day and undated tasks separately`() {
    every { icalFetch.fetchTasks(tasks.icalUrl, null, null, any()) } returns listOf(
      FetchedICalTask("Steuern", start = null, due = Instant.parse("2026-10-22T00:00:00Z"), isAllDay = true),
      FetchedICalTask("Anruf", start = null, due = Instant.parse("2026-10-22T15:00:00Z")),
      FetchedICalTask("Keller", start = null, due = null),
    ).right()

    val stageCalendar = service.getStageCalendar("owner", next.start, today, berlin).getOrNull()!!
    val entries = stageCalendar.days.single { it.date == LocalDate.parse("2026-10-22") }.entries.filter { it.kind == StageCalendarEntryKind.TASK }

    assertThat(entries.map { it.title }).containsExactly("Steuern", "Anruf")
    assertThat(entries[1].start).isEqualTo(LocalTime.of(17, 0))
    assertThat(stageCalendar.undatedTasks.map { it.title }).containsExactly("Keller")
  }

  @Test
  fun `working hours are added on their weekdays and entries are sorted all-day first, then by time`() {
    events(
      FetchedICalEvent("Abendessen", Instant.parse("2026-10-19T17:00:00Z"), Instant.parse("2026-10-19T18:00:00Z")),
      FetchedICalEvent("Feiertag", Instant.parse("2026-10-19T00:00:00Z"), Instant.parse("2026-10-20T00:00:00Z"), isAllDay = true),
    )

    val monday = day("2026-10-19").entries
    assertThat(monday.map { it.kind }).containsExactly(StageCalendarEntryKind.EVENT, StageCalendarEntryKind.WORKING_TIME, StageCalendarEntryKind.EVENT)
    assertThat(monday[1].start).isEqualTo(LocalTime.of(8, 0))
    assertThat(day("2026-10-20").entries.none { it.kind == StageCalendarEntryKind.WORKING_TIME }).isTrue()
  }

  @Test
  fun `unreachable sources are reported instead of failing the whole calendar`() {
    every { icalFetch.fetch(any(), any(), any(), any()) } returns CalendarError.FETCH_FAILED.left()
    every { icalFetch.fetchTasks(tasks.icalUrl, null, null, any()) } returns listOf(FetchedICalTask("Keller", null, null)).right()

    val stageCalendar = service.getStageCalendar("owner", next.start, today, berlin).getOrNull()!!

    assertThat(stageCalendar.failedSources).containsExactly("Privat")
    assertThat(stageCalendar.undatedTasks.map { it.title }).containsExactly("Keller")
  }
}
