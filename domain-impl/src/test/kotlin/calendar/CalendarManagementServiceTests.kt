package de.chrgroth.familywall.domain.calendar

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarInput
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.CalendarRefreshPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class CalendarManagementServiceTests {

  private val calendarRepository: FamilyCalendarRepositoryPort = mockk()
  private val eventRepository: CalendarEventRepositoryPort = mockk()
  private val familyRepository: FamilyRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val icalFetch: ICalFetchPort = mockk()
  private val calendarRefresh: CalendarRefreshPort = mockk()
  private val service = CalendarManagementService(calendarRepository, eventRepository, familyRepository, userRepository, icalFetch, calendarRefresh)

  init {
    justRun { calendarRefresh.notifyEventsChanged(any()) }
  }

  private fun user(username: String) = User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  )

  private val owner = user("owner")
  private val stranger = user("stranger")

  private fun family(members: List<FamilyMember> = listOf(FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE))) =
    Family(id = FamilyId(UUID.randomUUID().toString()), name = "Schmidt", ownerId = owner.id, members = members)

  private fun calendar(
    familyId: FamilyId,
    filterRules: List<CalendarFilterRule> = emptyList(),
    icalUrl: String = "https://schule.example/lisa.ics",
  ) = FamilyCalendar(
    id = CalendarId(UUID.randomUUID().toString()),
    familyId = familyId,
    name = "Schule",
    icalUrl = icalUrl,
    color = "#1db954",
    filterRules = filterRules,
  )

  private fun input(filterRules: List<CalendarFilterRule> = emptyList()) = CalendarInput(
    name = "Schule",
    icalUrl = "https://schule.example/lisa.ics",
    color = "#1db954",
    authUsername = null,
    authPassword = null,
    filterRules = filterRules,
  )

  private fun mockUsers(vararg users: User) {
    users.forEach { every { userRepository.findByUsername(it.username) } returns it }
  }

  @Test
  fun `addCalendar fails when caller is not an active member`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.addCalendar(f.id.value, "stranger", input())

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.NOT_MEMBER)
  }

  @Test
  fun `addCalendar fails with blank name`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.addCalendar(f.id.value, "owner", input().copy(name = "  "))

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.BLANK_INPUT)
  }

  @Test
  fun `addCalendar fails with invalid url`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.addCalendar(f.id.value, "owner", input().copy(icalUrl = "not-a-url"))

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.INVALID_URL)
  }

  @Test
  fun `addCalendar succeeds for active member`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    var saved: FamilyCalendar? = null
    every { calendarRepository.save(any()) } answers { saved = firstArg() }
    every { calendarRepository.findById(any()) } answers { saved }
    every { icalFetch.fetch(any(), null, null) } returns CalendarError.FETCH_FAILED.left()

    val result = service.addCalendar(f.id.value, "owner", input())

    assertThat(result.isRight()).isTrue()
    val created = result.getOrNull()!!
    assertThat(created.familyId).isEqualTo(f.id)
    verify { calendarRepository.save(created) }
  }

  @Test
  fun `addCalendar normalizes a webcal scheme url to https before storing`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    var saved: FamilyCalendar? = null
    every { calendarRepository.save(any()) } answers { saved = firstArg() }
    every { calendarRepository.findById(any()) } answers { saved }
    every { icalFetch.fetch(any(), null, null) } returns CalendarError.FETCH_FAILED.left()

    val result = service.addCalendar(f.id.value, "owner", input().copy(icalUrl = "webcal://schule.example/lisa.ics"))

    assertThat(result.isRight()).isTrue()
    assertThat(result.getOrNull()!!.icalUrl).isEqualTo("https://schule.example/lisa.ics")
  }

  @Test
  fun `addCalendar triggers an immediate poll so events are up to date`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    var saved: FamilyCalendar? = null
    every { calendarRepository.save(any()) } answers { saved = firstArg() }
    every { calendarRepository.findById(any()) } answers { saved }
    every { icalFetch.fetch(any(), null, null) } returns emptyList<FetchedICalEvent>().right()
    justRun { eventRepository.replaceEventsForCalendar(any(), any()) }
    justRun { eventRepository.deleteEventsEndingBefore(any()) }

    val result = service.addCalendar(f.id.value, "owner", input())

    val created = result.getOrNull()!!
    verify { icalFetch.fetch(created.icalUrl, null, null) }
    verify { eventRepository.replaceEventsForCalendar(created.id, any()) }
  }

  @Test
  fun `addCalendar still succeeds when the immediate poll fails`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    var saved: FamilyCalendar? = null
    every { calendarRepository.save(any()) } answers { saved = firstArg() }
    every { calendarRepository.findById(any()) } answers { saved }
    every { icalFetch.fetch(any(), null, null) } returns CalendarError.FETCH_FAILED.left()

    val result = service.addCalendar(f.id.value, "owner", input())

    assertThat(result.isRight()).isTrue()
  }

  @Test
  fun `deleteCalendar fails when calendar belongs to another family`() {
    val f = family()
    val otherFamilyCalendar = calendar(FamilyId(UUID.randomUUID().toString()))
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { calendarRepository.findById(otherFamilyCalendar.id) } returns otherFamilyCalendar

    val result = service.deleteCalendar(f.id.value, "owner", otherFamilyCalendar.id.value)

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.CALENDAR_NOT_FOUND)
  }

  @Test
  fun `deleteCalendar succeeds and removes calendar events`() {
    val f = family()
    val c = calendar(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { calendarRepository.findById(c.id) } returns c
    justRun { calendarRepository.delete(c.id) }
    justRun { eventRepository.deleteByCalendarId(c.id) }

    val result = service.deleteCalendar(f.id.value, "owner", c.id.value)

    assertThat(result.isRight()).isTrue()
    verify { calendarRepository.delete(c.id) }
    verify { eventRepository.deleteByCalendarId(c.id) }
    verify { calendarRefresh.notifyEventsChanged(f.id) }
  }

  @Test
  fun `updateCalendar triggers an immediate poll so events reflect the new filter rules`() {
    val f = family()
    val rule = CalendarFilterRule(pattern = "Schule.*", memberId = owner.id)
    val c = calendar(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    var current = c
    every { calendarRepository.findById(c.id) } answers { current }
    every { calendarRepository.save(any()) } answers { current = firstArg() }
    val start = Instant.now()
    val end = start.plusSeconds(3600)
    every { icalFetch.fetch(c.icalUrl, null, null) } returns listOf(FetchedICalEvent("Schule Lisa", start, end)).right()
    justRun { eventRepository.replaceEventsForCalendar(c.id, any()) }
    justRun { eventRepository.deleteEventsEndingBefore(any()) }

    val result = service.updateCalendar(f.id.value, "owner", c.id.value, input(filterRules = listOf(rule)))

    assertThat(result.isRight()).isTrue()
    verify {
      eventRepository.replaceEventsForCalendar(
        c.id,
        match { events -> events.single().assignedMemberIds == listOf(owner.id) },
      )
    }
  }

  @Test
  fun `updateCalendar still succeeds when the immediate poll fails`() {
    val f = family()
    val c = calendar(f.id)
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { calendarRepository.findById(c.id) } returns c
    justRun { calendarRepository.save(any()) }
    every { icalFetch.fetch(c.icalUrl, null, null) } returns CalendarError.FETCH_FAILED.left()

    val result = service.updateCalendar(f.id.value, "owner", c.id.value, input())

    assertThat(result.isRight()).isTrue()
  }

  @Test
  fun `getEvents filters to events assigned to the caller when memberOnly is true`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    val assigned = CalendarEvent(CalendarEventId("1"), CalendarId("c"), f.id, "Termin A", Instant.now(), Instant.now(), listOf(owner.id))
    val unassigned = CalendarEvent(CalendarEventId("2"), CalendarId("c"), f.id, "Termin B", Instant.now(), Instant.now(), emptyList())
    every { eventRepository.findByFamilyId(f.id) } returns listOf(assigned, unassigned)

    val result = service.getEvents(f.id.value, "owner", memberOnly = true)

    assertThat(result.getOrNull()).containsExactly(assigned)
  }

  @Test
  fun `pollCalendar applies filter rules to assign members and stores events`() {
    val f = family()
    val rule = CalendarFilterRule(pattern = "Schule.*", memberId = owner.id)
    val c = calendar(f.id, filterRules = listOf(rule))
    every { calendarRepository.findById(c.id) } returns c
    val start = Instant.now()
    val end = start.plusSeconds(3600)
    every { icalFetch.fetch(c.icalUrl, null, null) } returns
      listOf(FetchedICalEvent("Schule Lisa", start, end), FetchedICalEvent("Sonstiges", start, end)).right()
    justRun { eventRepository.replaceEventsForCalendar(c.id, any()) }
    justRun { eventRepository.deleteEventsEndingBefore(any()) }

    val result = service.pollCalendar(c.id.value)

    assertThat(result.isRight()).isTrue()
    verify {
      eventRepository.replaceEventsForCalendar(
        c.id,
        match { events ->
          events.size == 2 &&
            events.first { it.title == "Schule Lisa" }.assignedMemberIds == listOf(owner.id) &&
            events.first { it.title == "Sonstiges" }.assignedMemberIds.isEmpty()
        },
      )
    }
    verify { calendarRefresh.notifyEventsChanged(f.id) }
  }

  @Test
  fun `pollCalendar propagates fetch failure`() {
    val f = family()
    val c = calendar(f.id)
    every { calendarRepository.findById(c.id) } returns c
    every { icalFetch.fetch(c.icalUrl, null, null) } returns CalendarError.FETCH_FAILED.left()

    val result = service.pollCalendar(c.id.value)

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.FETCH_FAILED)
  }

  @Test
  fun `pollAllCalendars continues when one calendar fails`() {
    val f = family()
    val ok = calendar(f.id, icalUrl = "https://schule.example/ok.ics")
    val failing = calendar(f.id, icalUrl = "https://schule.example/failing.ics")
    every { calendarRepository.findAll() } returns listOf(ok, failing)
    every { calendarRepository.findById(ok.id) } returns ok
    every { calendarRepository.findById(failing.id) } returns failing
    every { icalFetch.fetch(ok.icalUrl, null, null) } returns emptyList<FetchedICalEvent>().right()
    every { icalFetch.fetch(failing.icalUrl, null, null) } returns CalendarError.FETCH_FAILED.left()
    justRun { eventRepository.replaceEventsForCalendar(ok.id, any()) }
    justRun { eventRepository.deleteEventsEndingBefore(any()) }

    service.pollAllCalendars()

    verify { eventRepository.replaceEventsForCalendar(ok.id, any()) }
  }

  @Test
  fun `testConnection fails when caller is not an active member`() {
    val f = family()
    mockUsers(stranger)
    every { familyRepository.findById(f.id) } returns f

    val result = service.testConnection(f.id.value, "stranger", "https://schule.example/lisa.ics")

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.NOT_MEMBER)
  }

  @Test
  fun `testConnection fails with invalid url`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f

    val result = service.testConnection(f.id.value, "owner", "not-a-url")

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.INVALID_URL)
  }

  @Test
  fun `testConnection propagates fetch failure without persisting anything`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { icalFetch.fetch("https://schule.example/lisa.ics", null, null) } returns CalendarError.FETCH_FAILED.left()

    val result = service.testConnection(f.id.value, "owner", "https://schule.example/lisa.ics")

    assertThat(result.leftOrNull()).isEqualTo(CalendarError.FETCH_FAILED)
    verify(exactly = 0) { eventRepository.replaceEventsForCalendar(any(), any()) }
    verify(exactly = 0) { calendarRepository.save(any()) }
  }

  @Test
  fun `testConnection normalizes webcal urls before fetching`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    every { icalFetch.fetch("https://schule.example/lisa.ics", null, null) } returns emptyList<FetchedICalEvent>().right()

    val result = service.testConnection(f.id.value, "owner", "webcal://schule.example/lisa.ics")

    assertThat(result.isRight()).isTrue()
    verify { icalFetch.fetch("https://schule.example/lisa.ics", null, null) }
  }

  @Test
  fun `testConnection reports total, upcoming and recurring event counts`() {
    val f = family()
    mockUsers(owner)
    every { familyRepository.findById(f.id) } returns f
    val now = Instant.now()
    val upcoming = FetchedICalEvent("Bald", now.plusSeconds(3600), now.plusSeconds(7200))
    val farFuture = FetchedICalEvent("Weit weg", now.plus(30, java.time.temporal.ChronoUnit.DAYS), now.plus(30, java.time.temporal.ChronoUnit.DAYS).plusSeconds(3600))
    val recurringInPast = FetchedICalEvent("Wiederholt sich", now.minus(60, java.time.temporal.ChronoUnit.DAYS), now.minus(60, java.time.temporal.ChronoUnit.DAYS).plusSeconds(3600), hasRecurrenceRule = true)
    every { icalFetch.fetch("https://schule.example/lisa.ics", null, null) } returns listOf(upcoming, farFuture, recurringInPast).right()

    val result = service.testConnection(f.id.value, "owner", "https://schule.example/lisa.ics")

    val testResult = result.getOrNull()!!
    assertThat(testResult.totalEventCount).isEqualTo(3)
    assertThat(testResult.upcomingEventCount).isEqualTo(1)
    assertThat(testResult.recurringEventCount).isEqualTo(1)
    assertThat(testResult.sampleTitles).containsExactly("Wiederholt sich", "Bald", "Weit weg")
  }

  @Test
  fun `listCalendars fails when family does not exist`() {
    mockUsers(owner)
    every { familyRepository.findById(any()) } returns null

    val result = service.listCalendars("unknown-id", "owner")

    assertThat(result.leftOrNull()).isEqualTo(FamilyError.FAMILY_NOT_FOUND)
  }
}
