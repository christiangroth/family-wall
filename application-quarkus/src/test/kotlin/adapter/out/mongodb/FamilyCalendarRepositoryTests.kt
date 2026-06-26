package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

@QuarkusTest
class FamilyCalendarRepositoryTests {

  @Inject
  lateinit var calendarRepository: FamilyCalendarRepositoryPort

  @Test
  fun `findById returns null when calendar does not exist`() {
    assertThat(calendarRepository.findById(CalendarId(UUID.randomUUID().toString()))).isNull()
  }

  @Test
  fun `save creates calendar and findById retrieves it with auth and filter rules`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val memberId = UserId(UUID.randomUUID().toString())
    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = familyId,
      name = "Schule",
      icalUrl = "https://schule.example/lisa.ics",
      color = "#1db954",
      authCredentials = CalendarAuthCredentials("user", "secret"),
      filterRules = listOf(CalendarFilterRule("Schule.*", memberId)),
    )

    calendarRepository.save(calendar)

    val found = calendarRepository.findById(calendar.id)
    assertThat(found).isEqualTo(calendar)
  }

  @Test
  fun `save updates existing calendar`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = familyId,
      name = "Schule",
      icalUrl = "https://schule.example/lisa.ics",
      color = "#1db954",
    )
    calendarRepository.save(calendar)

    val updated = calendar.copy(name = "Schule Lisa", color = "#ff0000")
    calendarRepository.save(updated)

    val found = calendarRepository.findById(calendar.id)!!
    assertThat(found.name).isEqualTo("Schule Lisa")
    assertThat(found.color).isEqualTo("#ff0000")
  }

  @Test
  fun `findByFamilyId returns only calendars of that family`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val otherFamilyId = FamilyId(UUID.randomUUID().toString())
    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = familyId,
      name = "Schule",
      icalUrl = "https://schule.example/lisa.ics",
      color = "#1db954",
    )
    val otherCalendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = otherFamilyId,
      name = "Arbeit",
      icalUrl = "https://arbeit.example/calendar.ics",
      color = "#0000ff",
    )
    calendarRepository.save(calendar)
    calendarRepository.save(otherCalendar)

    val found = calendarRepository.findByFamilyId(familyId)

    assertThat(found.map { it.id }).containsExactly(calendar.id)
  }

  @Test
  fun `delete removes the calendar`() {
    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = FamilyId(UUID.randomUUID().toString()),
      name = "Schule",
      icalUrl = "https://schule.example/lisa.ics",
      color = "#1db954",
    )
    calendarRepository.save(calendar)

    calendarRepository.delete(calendar.id)

    assertThat(calendarRepository.findById(calendar.id)).isNull()
  }
}
