package de.chrgroth.familywall.domain.personal

import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class CalendarCredentialEncryptionTests {

  @Test
  fun `should decrypt what it encrypted and pass plaintext legacy passwords through`() {
    val encryption = FakeTokenEncryption.credentialEncryption()
    val encrypted = encryption.encrypt(CalendarAuthCredentials("chris", "secret")).getOrNull()!!

    assertThat(encrypted.password).isEqualTo(StoredPassword.Encrypted("enc:secret"))
    assertThat(encryption.decrypt(encrypted).getOrNull()).isEqualTo(CalendarAuthCredentials("chris", "secret"))
    assertThat(encryption.decrypt(PersonalCalendarAuthCredentials("chris", StoredPassword.LegacyPlaintext("old"))).getOrNull())
      .isEqualTo(CalendarAuthCredentials("chris", "old"))
    assertThat(encryption.decryptOptional(null).getOrNull()).isNull()
  }

  @Test
  fun `should keep encrypted credentials unchanged when ensuring encryption`() {
    val encrypted = PersonalCalendarAuthCredentials("chris", StoredPassword.Encrypted("enc:secret"))

    assertThat(FakeTokenEncryption.credentialEncryption().ensureEncrypted(encrypted).getOrNull()).isSameAs(encrypted)
  }

  @Test
  fun `should not reveal legacy plaintext passwords in toString`() {
    assertThat(StoredPassword.LegacyPlaintext("secret").toString()).doesNotContain("secret")
  }
}
