package de.chrgroth.familywall.adapter.out.nextcloud

import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import java.time.Duration
import javax.xml.parsers.DocumentBuilderFactory

class NextcloudHttpAdapterTests {
  @Test
  fun `parses multistatus calendar data through existing parser`() {
    val xml = javaClass.getResourceAsStream("/nextcloud-calendar-data.xml")!!.use { it.readBytes() }
    val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(xml.inputStream())
    val adapter = NextcloudHttpAdapter(NoTokens, Duration.ZERO)

    val events = adapter.parseCalendarObjects(document, CalendarObjectKind.VEVENT)
    val tasks = adapter.parseCalendarObjects(document, CalendarObjectKind.VTODO)

    assertThat(events).hasSize(2)
    assertThat(tasks).hasSize(3)
  }

  @Test
  fun `parses calendar props including components change tokens and shared status`() {
    val xml = javaClass.getResourceAsStream("/nextcloud-calendar-propfind.xml")!!.use { it.readBytes() }
    val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(xml.inputStream())

    val calendars = NextcloudHttpAdapter(NoTokens, Duration.ZERO).parseCalendars(document)

    assertThat(calendars).hasSize(2)
    assertThat(calendars[0].name).isEqualTo("Work")
    assertThat(calendars[0].components).containsExactly("VEVENT")
    assertThat(calendars[0].color).isEqualTo("#336699FF")
    assertThat(calendars[0].ctag).isEqualTo("ctag-work")
    assertThat(calendars[0].syncToken).isEqualTo("token-work")
    assertThat(calendars[0].shared).isTrue()
    assertThat(calendars[1].components).containsExactly("VTODO")
    assertThat(calendars[1].shared).isFalse()
  }

  @Test
  fun `reads login flow values with escaped slashes as Nextcloud sends them`() {
    val body = """{"poll":{"token":"t\/1","endpoint":"https:\/\/cloud.example.org\/login\/v2\/poll"},"login":"https:\/\/cloud.example.org\/login\/v2\/flow\/abc"}"""
    val adapter = NextcloudHttpAdapter(NoTokens, Duration.ZERO)

    assertThat(adapter.jsonValue(body, "endpoint")).isEqualTo("https://cloud.example.org/login/v2/poll")
    assertThat(adapter.jsonValue(body, "login")).isEqualTo("https://cloud.example.org/login/v2/flow/abc")
    assertThat(adapter.jsonValue(body, "token")).isEqualTo("t/1")
  }

  private object NoTokens : TokenEncryptionPort {
    override fun encrypt(plaintext: String) = error("not used")
    override fun decrypt(ciphertext: String) = error("not used")
  }
}
