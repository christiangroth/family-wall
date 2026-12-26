package de.chrgroth.familywall.domain.calendar

import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.calendar.Agenda
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class CalendarWarmupServiceTests {
  private val users = mockk<UserRepositoryPort>()
  private val connections = mockk<NextcloudRepositoryPort>()
  private val agenda = mockk<AgendaPort>()
  private val birthdays = mockk<BirthdaysPort>()
  private val service = CalendarWarmupService(users, connections, agenda, birthdays)

  private fun user(name: String) = User(UserId(name), Username(name), "", emptySet(), Instant.EPOCH)
  private fun connection(user: User, status: NextcloudStatus) = NextcloudConnection(user.id, "https://cloud", name(user), "cipher", status)
  private fun name(user: User) = user.username.value

  @Test
  fun `warms agenda and birthdays of connected users for the default dashboard window and survives failures`() {
    val alice = user("alice")
    val bob = user("bob")
    val carol = user("carol")
    val dave = user("dave")
    every { users.findAll() } returns listOf(alice, bob, carol, dave)
    every { connections.find(alice.id) } returns connection(alice, NextcloudStatus.CONNECTED)
    every { connections.find(bob.id) } returns connection(bob, NextcloudStatus.CONNECTED)
    every { connections.find(carol.id) } returns connection(carol, NextcloudStatus.CONNECTED)
    every { connections.find(dave.id) } returns connection(dave, NextcloudStatus.PENDING)
    val today = LocalDate.now()
    every { agenda.getAgenda("alice", today, today.plusDays(28)) } returns Agenda(today, today.plusDays(28), emptyList()).right()
    every { agenda.getAgenda("bob", any(), any()) } returns NextcloudError.REMOTE_FAILURE.left()
    every { agenda.getAgenda("carol", any(), any()) } throws IllegalStateException("boom")
    every { birthdays.getBirthdays("alice") } returns emptyList<Birthday>().right()

    assertThat(service.warmUpAll()).isEqualTo(1)

    verify(exactly = 1) { birthdays.getBirthdays("alice") }
    verify(exactly = 0) { birthdays.getBirthdays("bob") }
    verify(exactly = 0) { agenda.getAgenda("dave", any(), any()) }
  }
}
