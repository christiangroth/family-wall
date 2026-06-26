package de.chrgroth.familywall.adapter.out.ical

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class ICalParserTests {

  @Test
  fun `parse extracts title and date-time range from a VEVENT`() {
    val ical = """
      BEGIN:VCALENDAR
      BEGIN:VEVENT
      SUMMARY:Schule Lisa
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      END:VEVENT
      END:VCALENDAR
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events).hasSize(1)
    assertThat(events.first().title).isEqualTo("Schule Lisa")
    assertThat(events.first().start).isEqualTo(Instant.parse("2026-01-15T08:00:00Z"))
    assertThat(events.first().end).isEqualTo(Instant.parse("2026-01-15T09:00:00Z"))
  }

  @Test
  fun `parse falls back to start as end when DTEND is missing`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Ganztägig
      DTSTART:20260115
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events).hasSize(1)
    assertThat(events.first().end).isEqualTo(events.first().start)
  }

  @Test
  fun `parse unfolds continuation lines`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Sehr langer Termin
        titel der über zwei Zeilen geht
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events.first().title).isEqualTo("Sehr langer Termin titel der über zwei Zeilen geht")
  }

  @Test
  fun `parse handles multiple events`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Termin A
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      END:VEVENT
      BEGIN:VEVENT
      SUMMARY:Termin B
      DTSTART:20260116T080000Z
      DTEND:20260116T090000Z
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events).extracting<String> { it.title }.containsExactly("Termin A", "Termin B")
  }

  @Test
  fun `parse ignores events missing a summary`() {
    val ical = """
      BEGIN:VEVENT
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events).isEmpty()
  }
}
