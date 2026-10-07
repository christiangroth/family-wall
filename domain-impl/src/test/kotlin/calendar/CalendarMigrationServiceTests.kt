package de.chrgroth.familywall.domain.calendar

import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.LegacyFamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.personal.FakeTokenEncryption
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CalendarMigrationServiceTests {

  private val calendarRepository: FamilyCalendarRepositoryPort = mockk()
  private val personalCalendarRepository: PersonalCalendarRepositoryPort = mockk()
  private val eventRepository: CalendarEventRepositoryPort = mockk(relaxed = true)
  private val familyRepository: FamilyRepositoryPort = mockk()
  private val service = CalendarMigrationService(
    calendarRepository,
    personalCalendarRepository,
    eventRepository,
    familyRepository,
    FakeTokenEncryption.credentialEncryption(),
  )

  private val ownerId = UserId("owner")
  private val memberId = UserId("member")
  private val family = Family(
    id = FamilyId("family"),
    name = "Schmidt",
    ownerId = ownerId,
    members = listOf(FamilyMember(ownerId, status = FamilyMemberStatus.ACTIVE), FamilyMember(memberId, status = FamilyMemberStatus.ACTIVE)),
  )

  private val legacy = LegacyFamilyCalendar(
    id = CalendarId("legacy"),
    familyId = family.id,
    name = "Schule",
    icalUrl = "https://schule.example/lisa.ics",
    color = "#1db954",
    authCredentials = CalendarAuthCredentials("chris", "secret"),
    filterRules = listOf(CalendarFilterRule("Lisa", memberId)),
  )

  init {
    every { familyRepository.findById(family.id) } returns family
    justRun { calendarRepository.save(any()) }
    justRun { personalCalendarRepository.save(any()) }
  }

  @Test
  fun `should create a personal calendar of the family owner and a reference with the same id`() {
    every { calendarRepository.findLegacyCalendars() } returns listOf(legacy)
    every { personalCalendarRepository.findByOwnerId(ownerId) } returns emptyList()
    val source = slot<PersonalCalendar>()
    justRun { personalCalendarRepository.save(capture(source)) }
    val reference = slot<FamilyCalendar>()
    justRun { calendarRepository.save(capture(reference)) }

    val migrated = service.migrateLegacyFamilyCalendars()

    assertThat(migrated).isEqualTo(1)
    assertThat(source.captured.ownerId).isEqualTo(ownerId)
    assertThat(source.captured.name).isEqualTo("Schule")
    assertThat(source.captured.icalUrl).isEqualTo(legacy.icalUrl)
    assertThat(source.captured.color).isEqualTo(legacy.color)
    assertThat(source.captured.authCredentials).isEqualTo(FakeTokenEncryption.encryptedCredentials("chris", "secret"))
    assertThat(source.captured.kind).isEqualTo(PersonalCalendarKind.EVENTS)
    assertThat(reference.captured).isEqualTo(
      FamilyCalendar(id = legacy.id, familyId = family.id, personalCalendarId = source.captured.id, color = null, filterRules = legacy.filterRules),
    )
  }

  @Test
  fun `should reuse an existing personal calendar with the same url and credentials`() {
    val existing = PersonalCalendar(PersonalCalendarId("existing"), ownerId, "Lisa Schule", legacy.icalUrl, "#ff0000", FakeTokenEncryption.encryptedCredentials("chris", "secret"))
    every { calendarRepository.findLegacyCalendars() } returns listOf(legacy)
    every { personalCalendarRepository.findByOwnerId(ownerId) } returns listOf(existing)
    val reference = slot<FamilyCalendar>()
    justRun { calendarRepository.save(capture(reference)) }

    service.migrateLegacyFamilyCalendars()

    verify(exactly = 0) { personalCalendarRepository.save(any()) }
    assertThat(reference.captured.personalCalendarId).isEqualTo(existing.id)
    assertThat(reference.captured.color).isEqualTo(legacy.color)
  }

  @Test
  fun `should not reuse an existing personal calendar with a different password`() {
    val existing = PersonalCalendar(PersonalCalendarId("existing"), ownerId, "Lisa Schule", legacy.icalUrl, "#ff0000", FakeTokenEncryption.encryptedCredentials("chris", "other"))
    every { calendarRepository.findLegacyCalendars() } returns listOf(legacy)
    every { personalCalendarRepository.findByOwnerId(ownerId) } returns listOf(existing)
    val source = slot<PersonalCalendar>()
    justRun { personalCalendarRepository.save(capture(source)) }

    service.migrateLegacyFamilyCalendars()

    assertThat(source.captured.id).isNotEqualTo(existing.id)
  }

  @Test
  fun `should drop legacy calendars of deleted families`() {
    val orphan = legacy.copy(id = CalendarId("orphan"), familyId = FamilyId("gone"))
    every { familyRepository.findById(FamilyId("gone")) } returns null
    every { calendarRepository.findLegacyCalendars() } returns listOf(orphan)
    justRun { calendarRepository.delete(orphan.id) }

    val migrated = service.migrateLegacyFamilyCalendars()

    assertThat(migrated).isEqualTo(0)
    verify { calendarRepository.delete(orphan.id) }
    verify { eventRepository.deleteByCalendarId(orphan.id) }
  }

  @Test
  fun `should do nothing when there are no legacy calendars`() {
    every { calendarRepository.findLegacyCalendars() } returns emptyList()

    assertThat(service.migrateLegacyFamilyCalendars()).isEqualTo(0)
  }
}
