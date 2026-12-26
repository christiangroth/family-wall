package de.chrgroth.familywall.domain.birthday

import de.chrgroth.familywall.domain.nextcloud.calendarObjectsPortMock
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.*
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.*
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.*

/**
 * The events mirror what the iCal parser produces for the Nextcloud birthday calendar (`contact_birthdays`): all-day yearly entries with
 * `X-NEXTCLOUD-BC-FIELD-TYPE` and, if the contact has a full birth date, `X-NEXTCLOUD-BC-YEAR` (see `ICalParserTests` for the ICS side).
 */
class BirthdayServiceTests {
  private val users = mockk<UserRepositoryPort>()
  private val connections = mockk<NextcloudRepositoryPort>()
  private val calendars = calendarObjectsPortMock()
  private val zone = ZoneId.of("Europe/Berlin")
  private val owner = User(UserId("u1"), Username("alice"), "", emptySet(), Instant.EPOCH)
  private val birthdayCalendar = assignment("contact_birthdays", CalendarRole.BIRTHDAYS)
  private val eventCalendar = assignment("personal", CalendarRole.EVENTS)
  private val connection = NextcloudConnection(owner.id, "https://cloud", "alice", "cipher", NextcloudStatus.CONNECTED, calendars = listOf(eventCalendar, birthdayCalendar))

  private fun assignment(uri: String, role: CalendarRole) = CalendarAssignment(DiscoveredCalendar(uri, uri, null, setOf("VEVENT"), false, null, null), role, true)

  private fun service(today: LocalDate) = BirthdayService(users, connections, calendars, Clock.fixed(today.atTime(9, 0).atZone(zone).toInstant(), zone))

  private fun birthday(summary: String, date: LocalDate, year: Int? = null, type: String = "BDAY") = CalendarObject.Event(
    FetchedICalEvent(
      summary, date.atStartOfDay(ZoneOffset.UTC).toInstant(), date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant(), hasRecurrenceRule = true, isAllDay = true,
      customProperties = buildMap {
        put("X-NEXTCLOUD-BC-FIELD-TYPE", type)
        put("X-NEXTCLOUD-BC-UID", "uid-$summary")
        year?.let { put("X-NEXTCLOUD-BC-YEAR", it.toString()) }
      },
    ),
  )

  private fun prepare(vararg objects: CalendarObject) {
    every { users.findByUsername(Username("alice")) } returns owner
    every { connections.find(owner.id) } returns connection
    every { calendars.fetch(connection, "contact_birthdays", CalendarObjectKind.VEVENT, any()) } returns objects.toList().right()
  }

  @Test
  fun `reads only BDAY entries of birthday calendars computing days until and age`() {
    val today = LocalDate.of(2026, 12, 22)
    prepare(
      birthday("🎂 Max Mustermann (*1965)", LocalDate.of(2026, 12, 30), 1965),
      birthday("Erika", LocalDate.of(2026, 12, 22)),
      birthday("Hochzeitstag Oma & Opa", LocalDate.of(2026, 12, 24), 1970, type = "ANNIVERSARY"),
      birthday("Todestag", LocalDate.of(2026, 12, 25), type = "DEATHDATE"),
    )

    val result = service(today).getBirthdays("alice")

    assertThat(result).isEqualTo(
      listOf(
        Birthday("Erika", LocalDate.of(2026, 12, 22), 0, null),
        Birthday("Max Mustermann", LocalDate.of(2026, 12, 30), 8, 61),
      ).right(),
    )
    verify(exactly = 0) { calendars.fetch(connection, "personal", any(), any()) }
  }

  @Test
  fun `wraps from December into January and keeps the 28 day window`() {
    val today = LocalDate.of(2026, 12, 22)
    prepare(
      birthday("Neujahrskind (1990)", LocalDate.of(1990, 1, 2), 1990),
      birthday("Letzter Tag", LocalDate.of(2027, 1, 19)),
      birthday("Zu spät", LocalDate.of(2027, 1, 20)),
      birthday("Schon vorbei", LocalDate.of(2026, 12, 21)),
    )

    val result = service(today).getBirthdays("alice").getOrNull()

    assertThat(result).containsExactly(
      Birthday("Neujahrskind", LocalDate.of(2027, 1, 2), 11, 37),
      Birthday("Letzter Tag", LocalDate.of(2027, 1, 19), 28, null),
    )
  }

  @Test
  fun `celebrates 29 February on 28 February in non-leap years`() {
    prepare(birthday("Schaltjahr", LocalDate.of(2000, 2, 29), 2000))

    assertThat(service(LocalDate.of(2027, 2, 10)).getBirthdays("alice").getOrNull()).containsExactly(Birthday("Schaltjahr", LocalDate.of(2027, 2, 28), 18, 27))
    assertThat(service(LocalDate.of(2028, 2, 10)).getBirthdays("alice").getOrNull()).containsExactly(Birthday("Schaltjahr", LocalDate.of(2028, 2, 29), 19, 28))
  }

  @Test
  fun `deduplicates expanded occurrences and returns empty list without birthday calendar`() {
    val today = LocalDate.of(2026, 12, 22)
    prepare(birthday("Max", LocalDate.of(1980, 12, 24), 1980), birthday("Max", LocalDate.of(2026, 12, 24), 1980))
    assertThat(service(today).getBirthdays("alice").getOrNull()).containsExactly(Birthday("Max", LocalDate.of(2026, 12, 24), 2, 46))

    every { connections.find(owner.id) } returns connection.copy(calendars = listOf(eventCalendar))
    assertThat(service(today).getBirthdays("alice")).isEqualTo(emptyList<Birthday>().right())
  }

  @Test
  fun `propagates missing connection and remote failures`() {
    every { users.findByUsername(Username("alice")) } returns owner
    every { connections.find(owner.id) } returns null
    assertThat(service(LocalDate.of(2026, 12, 22)).getBirthdays("alice")).isEqualTo(NextcloudError.NOT_CONNECTED.left())

    every { connections.find(owner.id) } returns connection
    every { calendars.fetch(connection, "contact_birthdays", CalendarObjectKind.VEVENT, any()) } returns NextcloudError.REMOTE_FAILURE.left()
    assertThat(service(LocalDate.of(2026, 12, 22)).getBirthdays("alice")).isEqualTo(NextcloudError.REMOTE_FAILURE.left())
  }

  @Test
  fun `cleans Nextcloud decorations from the summary`() {
    assertThat(BirthdayService.cleanName("🎂 Max Mustermann (*1980)")).isEqualTo("Max Mustermann")
    assertThat(BirthdayService.cleanName("Erika Muster (1975)")).isEqualTo("Erika Muster")
    assertThat(BirthdayService.cleanName("Anna (Kita)")).isEqualTo("Anna (Kita)")
  }
}
