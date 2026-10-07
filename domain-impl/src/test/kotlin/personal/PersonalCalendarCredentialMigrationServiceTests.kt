package de.chrgroth.familywall.domain.personal

import arrow.core.left
import de.chrgroth.familywall.domain.error.TokenError
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.personal.FakeTokenEncryption.Companion.encryptedCredentials
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class PersonalCalendarCredentialMigrationServiceTests {

  private val calendarRepository: PersonalCalendarRepositoryPort = mockk()
  private val service = PersonalCalendarCredentialMigrationService(calendarRepository, FakeTokenEncryption.credentialEncryption())

  private fun calendar(id: String, credentials: PersonalCalendarAuthCredentials?) =
    PersonalCalendar(PersonalCalendarId(id), UserId("owner"), "Privat", "https://cloud.example/$id.ics", "#1db954", credentials)

  @Test
  fun `should encrypt plaintext passwords and leave encrypted and credential-free calendars untouched`() {
    val plaintext = calendar("plain", PersonalCalendarAuthCredentials("chris", StoredPassword.LegacyPlaintext("secret")))
    every { calendarRepository.findAll() } returns listOf(plaintext, calendar("encrypted", encryptedCredentials("chris", "pw")), calendar("public", null))
    val saved = slot<PersonalCalendar>()
    justRun { calendarRepository.save(capture(saved)) }

    val migrated = service.encryptPlaintextPasswords()

    assertThat(migrated).isEqualTo(1)
    assertThat(saved.captured).isEqualTo(plaintext.copy(authCredentials = encryptedCredentials("chris", "secret")))
    verify(exactly = 1) { calendarRepository.save(any()) }
  }

  @Test
  fun `should be idempotent`() {
    every { calendarRepository.findAll() } returns listOf(calendar("encrypted", encryptedCredentials("chris", "pw")))

    assertThat(service.encryptPlaintextPasswords()).isEqualTo(0)
    verify(exactly = 0) { calendarRepository.save(any()) }
  }

  @Test
  fun `should keep the plaintext password when encryption fails`() {
    val tokenEncryption: TokenEncryptionPort = mockk()
    every { tokenEncryption.encrypt(any()) } returns TokenError.ENCRYPTION_FAILED.left()
    val failingService = PersonalCalendarCredentialMigrationService(calendarRepository, CalendarCredentialEncryption(tokenEncryption))
    every { calendarRepository.findAll() } returns listOf(calendar("plain", PersonalCalendarAuthCredentials("chris", StoredPassword.LegacyPlaintext("secret"))))

    assertThat(failingService.encryptPlaintextPasswords()).isEqualTo(0)
    verify(exactly = 0) { calendarRepository.save(any()) }
  }
}
