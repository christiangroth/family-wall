package de.chrgroth.familywall.adapter.out.ical

import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

/** Fixtures as served by the Nextcloud birthday calendar (`contact_birthdays`). */
class ICalBirthdayParserTests {
  private val window = FetchWindow(Instant.parse("2026-12-22T00:00:00Z"), Instant.parse("2027-01-20T00:00:00Z"))

  @Test
  fun `parse exposes the Nextcloud birthday properties of yearly all-day events`() {
    val ical = """
      BEGIN:VCALENDAR
      PRODID:-//Sabre//Sabre VObject 4.5.6//EN
      BEGIN:VEVENT
      UID:abc-BDAY
      SUMMARY:🎂 Max Mustermann (*1965)
      DTSTART;VALUE=DATE:19651230
      DTEND;VALUE=DATE:19651231
      RRULE:FREQ=YEARLY
      CLASS:PUBLIC
      X-NEXTCLOUD-BC-FIELD-TYPE:BDAY
      X-NEXTCLOUD-BC-UNKNOWN-YEAR:0
      X-NEXTCLOUD-BC-YEAR:1965
      X-NEXTCLOUD-BC-NAME:Max Mustermann
      END:VEVENT
      BEGIN:VEVENT
      UID:def-BDAY
      SUMMARY:🎂 Erika
      DTSTART;VALUE=DATE:19700103
      DTEND;VALUE=DATE:19700104
      RRULE:FREQ=YEARLY
      X-NEXTCLOUD-BC-FIELD-TYPE:BDAY
      X-NEXTCLOUD-BC-UNKNOWN-YEAR:1
      END:VEVENT
      BEGIN:VEVENT
      UID:ghi-ANNIVERSARY
      SUMMARY:💍 Oma & Opa (1970)
      DTSTART;VALUE=DATE:19701224
      DTEND;VALUE=DATE:19701225
      RRULE:FREQ=YEARLY
      X-NEXTCLOUD-BC-FIELD-TYPE:ANNIVERSARY
      X-NEXTCLOUD-BC-YEAR:1970
      END:VEVENT
      END:VCALENDAR
    """.trimIndent()

    val events = ICalParser.parse(ical, window = window).filter { it.start >= window.from }

    assertThat(events.map { it.title to it.start }).containsExactly(
      "🎂 Max Mustermann (*1965)" to Instant.parse("2026-12-30T00:00:00Z"),
      "🎂 Erika" to Instant.parse("2027-01-03T00:00:00Z"),
      "💍 Oma & Opa (1970)" to Instant.parse("2026-12-24T00:00:00Z"),
    )
    assertThat(events.map { it.customProperties["X-NEXTCLOUD-BC-FIELD-TYPE"] }).containsExactly("BDAY", "BDAY", "ANNIVERSARY")
    assertThat(events.map { it.customProperties["X-NEXTCLOUD-BC-YEAR"] }).containsExactly("1965", null, "1970")
    assertThat(events).allMatch { it.isAllDay }
  }

  @Test
  fun `custom properties do not leak between events`() {
    val ical = """
      BEGIN:VCALENDAR
      BEGIN:VEVENT
      SUMMARY:Mit
      DTSTART:20261230T080000Z
      X-NEXTCLOUD-BC-FIELD-TYPE:BDAY
      END:VEVENT
      BEGIN:VEVENT
      SUMMARY:Ohne
      DTSTART:20261231T080000Z
      END:VEVENT
      END:VCALENDAR
    """.trimIndent()

    val events = ICalParser.parse(ical, window = window)

    assertThat(events.first { it.title == "Ohne" }.customProperties).isEmpty()
  }
}
