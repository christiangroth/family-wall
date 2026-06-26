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
  fun `parse marks events containing an RRULE as recurring`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Wöchentliches Treffen
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      RRULE:FREQ=WEEKLY;BYDAY=TH
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events.first().hasRecurrenceRule).isTrue()
  }

  @Test
  fun `parse marks events without an RRULE as not recurring`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Einmaliger Termin
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events.first().hasRecurrenceRule).isFalse()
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

  @Test
  fun `parse expands a weekly RRULE into the last past occurrence and all occurrences within the next 14 days`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Wöchentliches Treffen
      DTSTART:20260101T080000Z
      DTEND:20260101T090000Z
      RRULE:FREQ=WEEKLY
      END:VEVENT
    """.trimIndent()
    val now = Instant.parse("2026-01-22T08:00:00Z")

    val events = ICalParser.parse(ical, now)

    assertThat(events).extracting<Instant> { it.start }.containsExactly(
      Instant.parse("2026-01-15T08:00:00Z"),
      Instant.parse("2026-01-22T08:00:00Z"),
      Instant.parse("2026-01-29T08:00:00Z"),
      Instant.parse("2026-02-05T08:00:00Z"),
    )
    assertThat(events).allMatch { it.hasRecurrenceRule }
    assertThat(events).allMatch { it.end == it.start.plusSeconds(3600) }
  }

  @Test
  fun `parse honors BYDAY, COUNT and EXDATE on a recurring event`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Sport
      DTSTART:20260105T170000Z
      DTEND:20260105T180000Z
      RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=6
      EXDATE:20260112T170000Z
      END:VEVENT
    """.trimIndent()
    val now = Instant.parse("2026-01-13T00:00:00Z")

    val events = ICalParser.parse(ical, now)

    assertThat(events).extracting<Instant> { it.start }.containsExactly(
      Instant.parse("2026-01-07T17:00:00Z"),
      Instant.parse("2026-01-14T17:00:00Z"),
      Instant.parse("2026-01-19T17:00:00Z"),
      Instant.parse("2026-01-21T17:00:00Z"),
    )
  }

  @Test
  fun `parse keeps a recurring series alive via its baseline when nothing falls into the upcoming window`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Monatliches Update
      DTSTART:20200101T080000Z
      DTEND:20200101T090000Z
      RRULE:FREQ=MONTHLY;UNTIL=20200601T080000Z
      END:VEVENT
    """.trimIndent()
    val now = Instant.parse("2026-01-22T00:00:00Z")

    val events = ICalParser.parse(ical, now)

    assertThat(events).hasSize(1)
    assertThat(events.first().start).isEqualTo(Instant.parse("2020-06-01T08:00:00Z"))
  }

  @Test
  fun `parse falls back to the original occurrence for unsupported RRULE parts`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Komplexer Termin
      DTSTART:20260115T080000Z
      DTEND:20260115T090000Z
      RRULE:FREQ=MONTHLY;BYSETPOS=-1;BYDAY=FR
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical)

    assertThat(events).hasSize(1)
    assertThat(events.first().start).isEqualTo(Instant.parse("2026-01-15T08:00:00Z"))
    assertThat(events.first().hasRecurrenceRule).isTrue()
  }
}
