package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.util.UUID

@QuarkusTest
class PersonalCalendarRepositoryTests {

  @Inject
  lateinit var calendarRepository: PersonalCalendarRepositoryPort

  private fun calendar(ownerId: UserId, credentials: CalendarAuthCredentials? = null) = PersonalCalendar(
    id = PersonalCalendarId(UUID.randomUUID().toString()),
    ownerId = ownerId,
    name = "Privat",
    icalUrl = "https://cloud.example/privat.ics",
    color = "#1db954",
    authCredentials = credentials,
  )

  @Test
  fun `findById returns null when calendar does not exist`() {
    assertThat(calendarRepository.findById(PersonalCalendarId(UUID.randomUUID().toString()))).isNull()
  }

  @Test
  fun `save creates calendar and findById retrieves it with credentials`() {
    val calendar = calendar(UserId(UUID.randomUUID().toString()), CalendarAuthCredentials("chris", "secret"))

    calendarRepository.save(calendar)

    assertThat(calendarRepository.findById(calendar.id)).isEqualTo(calendar)
  }

  @Test
  fun `save and findById keep the kind of a task list`() {
    val taskList = calendar(UserId(UUID.randomUUID().toString())).copy(kind = PersonalCalendarKind.TASKS)

    calendarRepository.save(taskList)

    assertThat(calendarRepository.findById(taskList.id)?.kind).isEqualTo(PersonalCalendarKind.TASKS)
  }

  @Test
  fun `save updates existing calendar`() {
    val calendar = calendar(UserId(UUID.randomUUID().toString()))
    calendarRepository.save(calendar)

    calendarRepository.save(calendar.copy(name = "Arbeit"))

    assertThat(calendarRepository.findById(calendar.id)?.name).isEqualTo("Arbeit")
  }

  @Test
  fun `findByOwnerId returns only calendars of the given owner`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val own = calendar(ownerId)
    val foreign = calendar(UserId(UUID.randomUUID().toString()))
    calendarRepository.save(own)
    calendarRepository.save(foreign)

    assertThat(calendarRepository.findByOwnerId(ownerId)).containsExactly(own)
  }

  @Test
  fun `delete removes calendar`() {
    val calendar = calendar(UserId(UUID.randomUUID().toString()))
    calendarRepository.save(calendar)

    calendarRepository.delete(calendar.id)

    assertThat(calendarRepository.findById(calendar.id)).isNull()
  }
}
