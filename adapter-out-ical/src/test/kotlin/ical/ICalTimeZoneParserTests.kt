package de.chrgroth.familywall.adapter.out.ical

import de.chrgroth.familywall.domain.port.out.calendar.FetchWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class ICalTimeZoneParserTests {

  private val berlin = ZoneId.of("Europe/Berlin")
  private val newYork = ZoneId.of("America/New_York")
  private val dstWindow = FetchWindow(Instant.parse("2026-10-19T00:00:00Z"), Instant.parse("2026-11-05T00:00:00Z"))

  @Test
  fun `parse reads TZID date-times as local time in that zone regardless of the default zone`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Elternabend
      DTSTART;TZID=Europe/Berlin:20261020T080000
      DTEND;TZID=Europe/Berlin:20261020T093000
      END:VEVENT
    """.trimIndent()

    val event = ICalParser.parse(ical, defaultZone = ZoneOffset.UTC).single()

    assertThat(event.start).isEqualTo(Instant.parse("2026-10-20T06:00:00Z"))
    assertThat(event.end).isEqualTo(Instant.parse("2026-10-20T07:30:00Z"))
    assertThat(event.isAllDay).isFalse()
  }

  @Test
  fun `parse reads floating date-times as local time in the default zone and Z date-times as UTC`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Floating
      DTSTART:20261020T080000
      DTEND:20261020T090000
      END:VEVENT
      BEGIN:VEVENT
      SUMMARY:Utc
      DTSTART:20261020T080000Z
      DTEND:20261020T090000Z
      END:VEVENT
    """.trimIndent()

    val berlinEvents = ICalParser.parse(ical, defaultZone = berlin).associateBy { it.title }
    val newYorkEvents = ICalParser.parse(ical, defaultZone = newYork).associateBy { it.title }

    assertThat(berlinEvents.getValue("Floating").start).isEqualTo(Instant.parse("2026-10-20T06:00:00Z"))
    assertThat(newYorkEvents.getValue("Floating").start).isEqualTo(Instant.parse("2026-10-20T12:00:00Z"))
    assertThat(berlinEvents.getValue("Utc").start).isEqualTo(Instant.parse("2026-10-20T08:00:00Z"))
    assertThat(newYorkEvents.getValue("Utc").start).isEqualTo(Instant.parse("2026-10-20T08:00:00Z"))
  }

  @Test
  fun `parse keeps date-only values as all-day UTC midnight dates in any default zone`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Urlaub
      DTSTART;VALUE=DATE:20261103
      DTEND;VALUE=DATE:20261105
      END:VEVENT
    """.trimIndent()

    val event = ICalParser.parse(ical, defaultZone = berlin).single()

    assertThat(event.isAllDay).isTrue()
    assertThat(event.start).isEqualTo(Instant.parse("2026-11-03T00:00:00Z"))
    assertThat(event.end).isEqualTo(Instant.parse("2026-11-05T00:00:00Z"))
  }

  @Test
  fun `parse keeps the local wall-clock time of a zoned weekly series across the DST change`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Bandprobe
      DTSTART;TZID=Europe/Berlin:20261013T190000
      DTEND;TZID=Europe/Berlin:20261013T210000
      RRULE:FREQ=WEEKLY
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical, window = dstWindow, defaultZone = ZoneOffset.UTC)

    assertThat(events.map { it.start }).containsExactly(
      Instant.parse("2026-10-13T17:00:00Z"),
      Instant.parse("2026-10-20T17:00:00Z"),
      Instant.parse("2026-10-27T18:00:00Z"),
      Instant.parse("2026-11-03T18:00:00Z"),
    )
    assertThat(events.map { it.start.atZone(berlin).toLocalTime().toString() }).containsOnly("19:00")
    assertThat(events).allMatch { it.end == it.start.plusSeconds(7200) }
  }

  @Test
  fun `parse honors EXDATE with TZID and floating EXDATE in the zone of the series`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Bandprobe
      DTSTART;TZID=Europe/Berlin:20261013T190000
      DTEND;TZID=Europe/Berlin:20261013T210000
      RRULE:FREQ=WEEKLY
      EXDATE;TZID=Europe/Berlin:20261027T190000
      EXDATE:20261103T190000
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical, window = dstWindow, defaultZone = newYork)

    assertThat(events.map { it.start }).containsExactly(
      Instant.parse("2026-10-13T17:00:00Z"),
      Instant.parse("2026-10-20T17:00:00Z"),
    )
  }

  @Test
  fun `parse ends a zoned series on a date-only UNTIL including that day`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Bandprobe
      DTSTART;TZID=Europe/Berlin:20261013T190000
      DTEND;TZID=Europe/Berlin:20261013T210000
      RRULE:FREQ=WEEKLY;UNTIL=20261027
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical, window = dstWindow)

    assertThat(events.map { it.start }).containsExactly(
      Instant.parse("2026-10-13T17:00:00Z"),
      Instant.parse("2026-10-20T17:00:00Z"),
      Instant.parse("2026-10-27T18:00:00Z"),
    )
  }

  @Test
  fun `parse maps Windows zone names and falls back to the default zone for unknown TZIDs`() {
    val ical = """
      BEGIN:VEVENT
      SUMMARY:Outlook
      DTSTART;TZID="W. Europe Standard Time":20261020T080000
      DTEND;TZID="W. Europe Standard Time":20261020T090000
      END:VEVENT
      BEGIN:VEVENT
      SUMMARY:Prefixed
      DTSTART;TZID=/freeassociation.sourceforge.net/Tzfile/Europe/Berlin:20261020T080000
      END:VEVENT
      BEGIN:VEVENT
      SUMMARY:Unknown
      DTSTART;TZID=Mars Standard Time:20261020T080000
      DTEND;TZID=Mars Standard Time:20261020T090000
      END:VEVENT
    """.trimIndent()

    val events = ICalParser.parse(ical, defaultZone = newYork).associateBy { it.title }

    assertThat(events.getValue("Outlook").start).isEqualTo(Instant.parse("2026-10-20T06:00:00Z"))
    assertThat(events.getValue("Prefixed").start).isEqualTo(Instant.parse("2026-10-20T06:00:00Z"))
    assertThat(events.getValue("Unknown").start).isEqualTo(Instant.parse("2026-10-20T12:00:00Z"))
  }

  @Test
  fun `parseTasks reads DUE with TZID as local time in that zone`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Müll rausstellen
      DUE;TZID=Europe/Berlin:20261020T180000
      END:VTODO
    """.trimIndent()

    val task = ICalParser.parseTasks(ical, defaultZone = ZoneOffset.UTC).single()

    assertThat(task.due).isEqualTo(Instant.parse("2026-10-20T16:00:00Z"))
    assertThat(task.isAllDay).isFalse()
  }
}
