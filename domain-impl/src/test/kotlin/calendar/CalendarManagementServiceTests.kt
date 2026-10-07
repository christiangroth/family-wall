package de.chrgroth.familywall.domain.calendar

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityFilter
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityMode
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.event.FamilyDeleted
import de.chrgroth.familywall.domain.model.event.FamilyMemberRemoved
import de.chrgroth.familywall.domain.model.event.PersonalCalendarChanged
import de.chrgroth.familywall.domain.model.event.PersonalCalendarDeleted
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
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
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import de.chrgroth.familywall.domain.error.TokenError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.personal.FakeTokenEncryption
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class CalendarManagementServiceTests {

  private val calendarRepository: FamilyCalendarRepositoryPort = mockk()
  private val personalCalendarRepository: PersonalCalendarRepositoryPort = mockk()
  private val eventRepository: CalendarEventRepositoryPort = mockk(relaxed = true)
  private val familyRepository: FamilyRepositoryPort = mockk()
  private val userRepository: UserRepositoryPort = mockk()
  private val icalFetch: ICalFetchPort = mockk()
  private val calendarRefresh: CalendarRefreshPort = mockk(relaxed = true)
  private val service = CalendarManagementService(
    calendarRepository,
    personalCalendarRepository,
    eventRepository,
    familyRepository,
    userRepository,
    icalFetch,
    calendarRefresh,
    FakeTokenEncryption.credentialEncryption(),
  )

  private fun user(username: String) = User(
    id = UserId(UUID.randomUUID().toString()),
    username = Username(username),
    passwordHash = "hash",
    roles = setOf(UserRole.USER),
    createdAt = Instant.now(),
  )

  private val owner = user("owner")
  private val member = user("member")
  private val stranger = user("stranger")

  private val family = Family(
    id = FamilyId(UUID.randomUUID().toString()),
    name = "Schmidt",
    ownerId = owner.id,
    members = listOf(
      FamilyMember(userId = owner.id, status = FamilyMemberStatus.ACTIVE),
      FamilyMember(userId = member.id, status = FamilyMemberStatus.ACTIVE),
    ),
  )

  init {
    listOf(owner, member, stranger).forEach { every { userRepository.findByUsername(it.username) } returns it }
    every { familyRepository.findById(family.id) } returns family
    justRun { calendarRepository.save(any()) }
    justRun { calendarRepository.delete(any()) }
  }

  private fun personalCalendar(
    ownerId: UserId = owner.id,
    kind: PersonalCalendarKind = PersonalCalendarKind.EVENTS,
    credentials: PersonalCalendarAuthCredentials = FakeTokenEncryption.encryptedCredentials("chris", "secret"),
  ) = PersonalCalendar(
    id = PersonalCalendarId(UUID.randomUUID().toString()),
    ownerId = ownerId,
    name = "Privat",
    icalUrl = "https://cloud.example/privat.ics",
    color = "#1db954",
    authCredentials = credentials,
    kind = kind,
  ).also { every { personalCalendarRepository.findById(it.id) } returns it }

  private fun familyCalendar(
    source: PersonalCalendar,
    familyId: FamilyId = family.id,
    visibilityFilters: List<CalendarVisibilityFilter> = emptyList(),
    filterRules: List<CalendarFilterRule> = emptyList(),
  ) = FamilyCalendar(
    id = CalendarId(UUID.randomUUID().toString()),
    familyId = familyId,
    personalCalendarId = source.id,
    visibilityFilters = visibilityFilters,
    filterRules = filterRules,
  ).also { every { calendarRepository.findById(it.id) } returns it }

  private fun input(
    personalCalendarId: String? = null,
    color: String? = null,
    visibilityFilters: List<CalendarVisibilityFilter> = emptyList(),
    filterRules: List<CalendarFilterRule> = emptyList(),
  ) = CalendarInput(personalCalendarId, color, visibilityFilters, filterRules)

  private fun fetched(vararg titles: String) = titles.map { FetchedICalEvent(it, Instant.parse("2026-01-15T08:00:00Z"), Instant.parse("2026-01-15T09:00:00Z")) }

  // -- listing --------------------------------------------------------------------

  @Test
  fun `listCalendars joins references with their personal calendar and applies the color override`() {
    val source = personalCalendar()
    val calendar = familyCalendar(source).copy(color = "#ff0000")
    every { calendarRepository.findByFamilyId(family.id) } returns listOf(calendar)

    val overviews = service.listCalendars(family.id.value, "member").getOrNull()

    assertThat(overviews).hasSize(1)
    assertThat(overviews!!.first().name).isEqualTo("Privat")
    assertThat(overviews.first().ownerId).isEqualTo(owner.id)
    assertThat(overviews.first().color).isEqualTo("#ff0000")
  }

  @Test
  fun `listCalendars fails for non members`() {
    assertThat(service.listCalendars(family.id.value, "stranger")).isEqualTo(CalendarError.NOT_MEMBER.left())
  }

  @Test
  fun `listLinkableCalendars returns own event calendars that are not linked yet`() {
    val linked = personalCalendar()
    val unlinked = personalCalendar()
    val taskList = personalCalendar(kind = PersonalCalendarKind.TASKS)
    every { calendarRepository.findByFamilyId(family.id) } returns listOf(familyCalendar(linked))
    every { personalCalendarRepository.findByOwnerId(owner.id) } returns listOf(linked, unlinked, taskList)

    val linkable = service.listLinkableCalendars(family.id.value, "owner").getOrNull()

    assertThat(linkable).containsExactly(unlinked)
  }

  // -- add / update / delete --------------------------------------------------------

  @Test
  fun `addCalendar links own personal calendar and polls it`() {
    val source = personalCalendar()
    every { calendarRepository.findByFamilyId(family.id) } returns emptyList()
    val saved = slot<FamilyCalendar>()
    justRun { calendarRepository.save(capture(saved)) }
    every { calendarRepository.findByPersonalCalendarId(source.id) } answers { listOf(saved.captured) }
    every { icalFetch.fetch(source.icalUrl, "chris", "secret") } returns fetched("Zahnarzt").right()

    val result = service.addCalendar(family.id.value, "owner", input(personalCalendarId = source.id.value))

    assertThat(result.isRight()).isTrue()
    assertThat(saved.captured.personalCalendarId).isEqualTo(source.id)
    assertThat(saved.captured.color).isNull()
    verify { eventRepository.replaceEventsForCalendar(saved.captured.id, match { it.single().title == "Zahnarzt" }) }
  }

  @Test
  fun `addCalendar rejects personal calendars of other users and task lists`() {
    val foreign = personalCalendar(ownerId = member.id)
    val taskList = personalCalendar(kind = PersonalCalendarKind.TASKS)
    every { calendarRepository.findByFamilyId(family.id) } returns emptyList()

    assertThat(service.addCalendar(family.id.value, "owner", input(personalCalendarId = foreign.id.value)))
      .isEqualTo(CalendarError.PERSONAL_CALENDAR_NOT_FOUND.left())
    assertThat(service.addCalendar(family.id.value, "owner", input(personalCalendarId = taskList.id.value)))
      .isEqualTo(CalendarError.PERSONAL_CALENDAR_NOT_FOUND.left())
    verify(exactly = 0) { calendarRepository.save(any()) }
  }

  @Test
  fun `addCalendar rejects linking the same personal calendar twice`() {
    val source = personalCalendar()
    every { calendarRepository.findByFamilyId(family.id) } returns listOf(familyCalendar(source))

    val result = service.addCalendar(family.id.value, "owner", input(personalCalendarId = source.id.value))

    assertThat(result).isEqualTo(CalendarError.ALREADY_LINKED.left())
  }

  @Test
  fun `addCalendar rejects invalid color and invalid patterns`() {
    val source = personalCalendar()
    every { calendarRepository.findByFamilyId(family.id) } returns emptyList()

    assertThat(service.addCalendar(family.id.value, "owner", input(personalCalendarId = source.id.value, color = "red")))
      .isEqualTo(CalendarError.INVALID_COLOR.left())
    assertThat(
      service.addCalendar(
        family.id.value,
        "owner",
        input(personalCalendarId = source.id.value, visibilityFilters = listOf(CalendarVisibilityFilter("([", CalendarVisibilityMode.INCLUDE))),
      ),
    ).isEqualTo(CalendarError.INVALID_PATTERN.left())
  }

  @Test
  fun `updateCalendar is allowed for any active member and keeps the personal calendar`() {
    val source = personalCalendar()
    val existing = familyCalendar(source)
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns emptyList()
    val saved = slot<FamilyCalendar>()
    justRun { calendarRepository.save(capture(saved)) }
    val rules = listOf(CalendarFilterRule("Lisa", member.id))

    val result = service.updateCalendar(family.id.value, "member", existing.id.value, input(personalCalendarId = "ignored", color = "#123456", filterRules = rules))

    assertThat(result.isRight()).isTrue()
    assertThat(saved.captured.personalCalendarId).isEqualTo(source.id)
    assertThat(saved.captured.color).isEqualTo("#123456")
    assertThat(saved.captured.filterRules).isEqualTo(rules)
  }

  @Test
  fun `updateCalendar fails for calendars of another family`() {
    val existing = familyCalendar(personalCalendar(), familyId = FamilyId("other"))

    val result = service.updateCalendar(family.id.value, "owner", existing.id.value, input())

    assertThat(result).isEqualTo(CalendarError.CALENDAR_NOT_FOUND.left())
  }

  @Test
  fun `deleteCalendar is only allowed for the owner of the personal calendar`() {
    val existing = familyCalendar(personalCalendar(ownerId = owner.id))

    assertThat(service.deleteCalendar(family.id.value, "member", existing.id.value)).isEqualTo(CalendarError.NOT_SOURCE_OWNER.left())
    verify(exactly = 0) { calendarRepository.delete(any()) }

    assertThat(service.deleteCalendar(family.id.value, "owner", existing.id.value)).isEqualTo(Unit.right())
    verify { calendarRepository.delete(existing.id) }
    verify { eventRepository.deleteByCalendarId(existing.id) }
    verify { calendarRefresh.notifyEventsChanged(family.id) }
  }

  @Test
  fun `deleteCalendar is allowed for any member when the personal calendar no longer exists`() {
    val existing = FamilyCalendar(CalendarId("dangling"), family.id, PersonalCalendarId("gone"))
    every { calendarRepository.findById(existing.id) } returns existing
    every { personalCalendarRepository.findById(PersonalCalendarId("gone")) } returns null

    assertThat(service.deleteCalendar(family.id.value, "member", existing.id.value)).isEqualTo(Unit.right())
  }

  // -- events ---------------------------------------------------------------------

  @Test
  fun `getEvents filters to events assigned to the caller when memberOnly is true`() {
    val mine = CalendarEvent(CalendarEventId("1"), CalendarId("c"), family.id, "Mine", Instant.now(), Instant.now(), listOf(member.id))
    val other = mine.copy(id = CalendarEventId("2"), title = "Other", assignedMemberIds = emptyList())
    every { eventRepository.findByFamilyId(family.id) } returns listOf(mine, other)

    assertThat(service.getEvents(family.id.value, "member", memberOnly = true).getOrNull()).containsExactly(mine)
    assertThat(service.getEvents(family.id.value, "member", memberOnly = false).getOrNull()).containsExactly(mine, other)
  }

  // -- polling --------------------------------------------------------------------

  @Test
  fun `pollPersonalCalendar fetches once and applies visibility filters and assignment rules per family`() {
    val source = personalCalendar()
    val includeSchool = familyCalendar(
      source,
      visibilityFilters = listOf(
        CalendarVisibilityFilter("Schule", CalendarVisibilityMode.INCLUDE),
        CalendarVisibilityFilter("Elternabend", CalendarVisibilityMode.EXCLUDE),
      ),
      filterRules = listOf(CalendarFilterRule("Lisa", member.id)),
    )
    val otherFamily = familyCalendar(source, familyId = FamilyId("other"))
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns listOf(includeSchool, otherFamily)
    every { icalFetch.fetch(source.icalUrl, "chris", "secret") } returns fetched("Schule Lisa", "Schule Elternabend", "Zahnarzt").right()

    val result = service.pollPersonalCalendar(source.id.value)

    assertThat(result).isEqualTo(Unit.right())
    verify(exactly = 1) { icalFetch.fetch(any(), any(), any()) }
    verify {
      eventRepository.replaceEventsForCalendar(
        includeSchool.id,
        match { events -> events.map { it.title } == listOf("Schule Lisa") && events.single().assignedMemberIds == listOf(member.id) },
      )
    }
    verify { eventRepository.replaceEventsForCalendar(otherFamily.id, match { events -> events.size == 3 }) }
    verify { calendarRefresh.notifyEventsChanged(family.id) }
    verify { calendarRefresh.notifyEventsChanged(FamilyId("other")) }
  }

  @Test
  fun `pollPersonalCalendar does not fetch unreferenced personal calendars`() {
    val source = personalCalendar()
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns emptyList()

    assertThat(service.pollPersonalCalendar(source.id.value)).isEqualTo(Unit.right())
    verify(exactly = 0) { icalFetch.fetch(any(), any(), any()) }
  }

  @Test
  fun `pollPersonalCalendar fetches with not yet migrated plaintext password`() {
    val source = personalCalendar(credentials = PersonalCalendarAuthCredentials("chris", StoredPassword.LegacyPlaintext("secret")))
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns listOf(familyCalendar(source))
    every { icalFetch.fetch(source.icalUrl, "chris", "secret") } returns fetched("Zahnarzt").right()

    assertThat(service.pollPersonalCalendar(source.id.value)).isEqualTo(Unit.right())
  }

  @Test
  fun `pollPersonalCalendar does not fetch when the stored password cannot be decrypted`() {
    val source = personalCalendar(credentials = PersonalCalendarAuthCredentials("chris", StoredPassword.Encrypted("garbage")))
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns listOf(familyCalendar(source))

    assertThat(service.pollPersonalCalendar(source.id.value)).isEqualTo(TokenError.DECRYPTION_FAILED.left())
    verify(exactly = 0) { icalFetch.fetch(any(), any(), any(), any()) }
  }

  @Test
  fun `pollPersonalCalendar propagates fetch failure`() {
    val source = personalCalendar()
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns listOf(familyCalendar(source))
    every { icalFetch.fetch(any(), any(), any()) } returns CalendarError.FETCH_FAILED.left()

    assertThat(service.pollPersonalCalendar(source.id.value)).isEqualTo(CalendarError.FETCH_FAILED.left())
    verify(exactly = 0) { eventRepository.replaceEventsForCalendar(any(), any()) }
  }

  @Test
  fun `pollAllCalendars polls every referenced personal calendar once and continues on failures`() {
    val failing = personalCalendar()
    val working = personalCalendar()
    val failingRefs = listOf(familyCalendar(failing), familyCalendar(failing, familyId = FamilyId("other")))
    val workingRef = familyCalendar(working)
    every { calendarRepository.findAll() } returns failingRefs + workingRef
    every { calendarRepository.findByPersonalCalendarId(failing.id) } returns failingRefs
    every { calendarRepository.findByPersonalCalendarId(working.id) } returns listOf(workingRef)
    every { icalFetch.fetch(any(), any(), any()) } returns CalendarError.FETCH_FAILED.left() andThen fetched("Zahnarzt").right()

    service.pollAllCalendars()

    verify(exactly = 2) { icalFetch.fetch(any(), any(), any()) }
    verify { eventRepository.replaceEventsForCalendar(workingRef.id, any()) }
  }

  // -- domain events ----------------------------------------------------------------

  @Test
  fun `personal calendar change triggers a poll`() {
    val source = personalCalendar()
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns listOf(familyCalendar(source))
    every { icalFetch.fetch(any(), any(), any()) } returns fetched().right()

    service.onPersonalCalendarChanged(PersonalCalendarChanged(source.id))

    verify { icalFetch.fetch(source.icalUrl, "chris", "secret") }
  }

  @Test
  fun `personal calendar deletion removes all its family references`() {
    val source = personalCalendar()
    val reference = familyCalendar(source)
    every { calendarRepository.findByPersonalCalendarId(source.id) } returns listOf(reference)

    service.onPersonalCalendarDeleted(PersonalCalendarDeleted(source.id))

    verify { calendarRepository.delete(reference.id) }
    verify { eventRepository.deleteByCalendarId(reference.id) }
  }

  @Test
  fun `removed family member takes only own personal calendars out of the family`() {
    val membersCalendar = familyCalendar(personalCalendar(ownerId = member.id))
    val ownersCalendar = familyCalendar(personalCalendar(ownerId = owner.id))
    every { calendarRepository.findByFamilyId(family.id) } returns listOf(membersCalendar, ownersCalendar)

    service.onFamilyMemberRemoved(FamilyMemberRemoved(family.id, member.id))

    verify { calendarRepository.delete(membersCalendar.id) }
    verify(exactly = 0) { calendarRepository.delete(ownersCalendar.id) }
  }

  @Test
  fun `family deletion removes all its calendar references`() {
    val reference = familyCalendar(personalCalendar())
    every { calendarRepository.findByFamilyId(family.id) } returns listOf(reference)

    service.onFamilyDeleted(FamilyDeleted(family.id))

    verify { calendarRepository.delete(reference.id) }
  }
}
