package de.chrgroth.familywall.adapter.out.nextcloud

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import javax.xml.parsers.DocumentBuilderFactory

class NextcloudHttpAdapterTests {
  @Test
  fun `parses calendar props including components change tokens and shared status`() {
    val xml = javaClass.getResourceAsStream("/nextcloud-calendar-propfind.xml")!!.use { it.readBytes() }
    val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(xml.inputStream())

    val calendars = NextcloudHttpAdapter().parseCalendars(document)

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
}
