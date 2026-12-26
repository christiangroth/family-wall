package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

@QuarkusTest
class NextcloudAdapterWiringTests {
  @Inject
  lateinit var calendars: CalendarObjectsPort

  @Inject
  lateinit var tokens: TokenEncryptionPort

  @Test
  fun `the CDI adapter decrypts the stored app password before calling Nextcloud`() {
    val cipher = tokens.encrypt("app-secret").getOrNull()!!
    // nothing listens on port 1: getting that far proves the password was decrypted (an unset decryption reported NOT_CONNECTED)
    val connection = NextcloudConnection(UserId("wiring-test"), "http://127.0.0.1:1", "alice", cipher, NextcloudStatus.CONNECTED)

    val result = calendars.fetch(connection, "/remote.php/dav/calendars/alice/personal/", CalendarObjectKind.VEVENT, FetchWindow(Instant.EPOCH, Instant.EPOCH.plusSeconds(86_400)))

    assertThat(result.leftOrNull()).isEqualTo(NextcloudError.REMOTE_FAILURE)
  }
}
