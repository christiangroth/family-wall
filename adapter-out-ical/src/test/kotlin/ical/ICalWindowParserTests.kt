package de.chrgroth.familywall.adapter.out.ical

import de.chrgroth.familywall.domain.port.out.calendar.FetchWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class ICalWindowParserTests {

  private val stageWindow = FetchWindow(Instant.parse("2026-11-02T00:00:00Z"), Instant.parse("2026-11-16T00:00:00Z"))

  @Test
  fun `parse expands a weekly series over an explicit window far in the future`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Bandprobe
      DTSTART:20260105T190000Z
      DTEND:20260105T210000Z
      RRULE:FREQ=WEEKLY
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical, window = stageWindow)

    assertThat(events.map { it.start }).containsExactly(
      Instant.parse("2026-10-26T19:00:00Z"),
      Instant.parse("2026-11-02T19:00:00Z"),
      Instant.parse("2026-11-09T19:00:00Z"),
    )
  }

  @Test
  fun `parse marks date-only events as all-day`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Urlaub
      DTSTART;VALUE=DATE:20261103
      DTEND;VALUE=DATE:20261105
      END:VEVENT
      BEGIN:VEVENT
      SUMMARY:Zahnarzt
      DTSTART:20261103T080000Z
      DTEND:20261103T090000Z
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical, window = stageWindow).associateBy { it.title }

    assertThat(events.getValue("Urlaub").isAllDay).isTrue()
    assertThat(events.getValue("Urlaub").end).isEqualTo(Instant.parse("2026-11-05T00:00:00Z"))
    assertThat(events.getValue("Zahnarzt").isAllDay).isFalse()
  }

  @Test
  fun `parseTasks expands recurring tasks over an explicit window and marks date-only due dates as all-day`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Müll
      DUE;VALUE=DATE:20260105
      RRULE:FREQ=WEEKLY
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, window = stageWindow)

    assertThat(tasks.map { it.due }).containsExactly(
      Instant.parse("2026-10-26T00:00:00Z"),
      Instant.parse("2026-11-02T00:00:00Z"),
      Instant.parse("2026-11-09T00:00:00Z"),
      Instant.parse("2026-11-16T00:00:00Z"),
    )
    assertThat(tasks).allMatch { it.isAllDay }
  }
}
