package de.chrgroth.familywall.adapter.out.ical

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import java.time.Instant
import java.time.ZoneOffset

class ICalTaskParserTests {

  private val now = Instant.parse("2026-01-22T08:00:00Z")

  @Test
  fun `parseTasks extracts title, start and due of an open VTODO`() {
    val ical = """
      BEGIN:VCALENDAR
      BEGIN:VTODO
      SUMMARY:Steuererklärung
      DTSTART:20260120T080000Z
      DUE:20260131T170000Z
      STATUS:NEEDS-ACTION
      END:VTODO
      END:VCALENDAR
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks).hasSize(1)
    assertThat(tasks.first().title).isEqualTo("Steuererklärung")
    assertThat(tasks.first().start).isEqualTo(Instant.parse("2026-01-20T08:00:00Z"))
    assertThat(tasks.first().due).isEqualTo(Instant.parse("2026-01-31T17:00:00Z"))
    assertThat(tasks.first().hasRecurrenceRule).isFalse()
  }

  @Test
  fun `parseTasks marks date-only due and start dates as all-day`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Schwimmkurs
      DUE;VALUE=DATE:20261228
      END:VTODO
      BEGIN:VTODO
      SUMMARY:Elternabend
      DTSTART;VALUE=DATE:20261229
      END:VTODO
      BEGIN:VTODO
      SUMMARY:Zahnarzt
      DUE:20261228T093000Z
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks.map { it.title to it.isAllDay }).containsExactly("Schwimmkurs" to true, "Elternabend" to true, "Zahnarzt" to false)
  }

  @Test
  fun `parseTasks returns undated tasks without start and due`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Irgendwann Keller aufräumen
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks).hasSize(1)
    assertThat(tasks.first().start).isNull()
    assertThat(tasks.first().due).isNull()
  }

  @Test
  fun `parseTasks returns dated completions for done-day semantics and skips undated completed and cancelled tasks`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Erledigt per Status
      STATUS:COMPLETED
      END:VTODO
      BEGIN:VTODO
      SUMMARY:Erledigt per Zeitstempel
      COMPLETED:20260121T100000Z
      END:VTODO
      BEGIN:VTODO
      SUMMARY:Abgesagt
      STATUS:CANCELLED
      END:VTODO
      BEGIN:VTODO
      SUMMARY:Offen
      STATUS:IN-PROCESS
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks.map { it.title }).containsExactly("Erledigt per Zeitstempel", "Offen")
    assertThat(tasks.first().completed).isEqualTo(Instant.parse("2026-01-21T10:00:00Z"))
  }

  @Test
  fun `parseTasks ignores VEVENTs and parse ignores VTODOs`() {
    val ical = """
      BEGIN:VCALENDAR
      BEGIN:VEVENT
      SUMMARY:Termin
      DTSTART:20260123T080000Z
      DTEND:20260123T090000Z
      END:VEVENT
      BEGIN:VTODO
      SUMMARY:Aufgabe
      DUE:20260123T170000Z
      END:VTODO
      END:VCALENDAR
    """.trimIndent()

    assertThat(ICalParser.parseTasks(ical, now).map { it.title }).containsExactly("Aufgabe")
    assertThat(ICalParser.parse(ical, now).map { it.title }).containsExactly("Termin")
  }

  @Test
  fun `parseTasks expands a weekly recurring task anchored on due and keeps the start offset`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Müll rausbringen
      DTSTART:20260114T180000Z
      DUE:20260115T070000Z
      RRULE:FREQ=WEEKLY
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks.map { it.due }).containsExactly(
      Instant.parse("2026-01-22T07:00:00Z"),
      Instant.parse("2026-01-29T07:00:00Z"),
      Instant.parse("2026-02-05T07:00:00Z"),
    )
    assertThat(tasks.map { it.start }).containsExactly(
      Instant.parse("2026-01-21T18:00:00Z"),
      Instant.parse("2026-01-28T18:00:00Z"),
      Instant.parse("2026-02-04T18:00:00Z"),
    )
    assertThat(tasks).allMatch { it.hasRecurrenceRule }
  }

  @Test
  fun `parseTasks honors EXDATE on a recurring task`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Gießen
      DUE:20260123T080000Z
      RRULE:FREQ=DAILY;COUNT=3
      EXDATE:20260124T080000Z
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks.map { it.due }).containsExactly(Instant.parse("2026-01-23T08:00:00Z"), Instant.parse("2026-01-25T08:00:00Z"))
  }

  @Test
  fun `parseTasks expands BYDAY with COUNT and UNTIL and preserves private details for domain stripping`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Vertraulich
      DESCRIPTION:Nur privat
      URL:https://example.invalid/task
      CLASS:CONFIDENTIAL
      DUE:20260119T090000Z
      RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=4;UNTIL=20260201T000000Z
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks.map { it.due }).containsExactly(
      Instant.parse("2026-01-21T09:00:00Z"),
      Instant.parse("2026-01-26T09:00:00Z"),
      Instant.parse("2026-01-28T09:00:00Z"),
    )
    assertThat(tasks).allMatch { it.isPrivate && it.description == "Nur privat" && it.url == "https://example.invalid/task" }
  }

  @Test
  fun `parseTasks keeps a recurring task without any date as single undated task`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Wöchentlich irgendwas
      RRULE:FREQ=WEEKLY
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now)

    assertThat(tasks).hasSize(1)
    assertThat(tasks.first().due).isNull()
    assertThat(tasks.first().hasRecurrenceRule).isTrue()
  }

  private val threeDays = FetchWindow(Instant.parse("2026-01-22T00:00:00Z"), Instant.parse("2026-01-25T00:00:00Z"))

  @Test
  fun `parseTasks completes only the occurrence on the completion date of a completed recurring series and keeps later ones open`() {
    val ical = """
      BEGIN:VTODO
      UID:routine-1
      SUMMARY:Pflanzen gießen
      DUE:20260115T070000Z
      RRULE:FREQ=DAILY
      STATUS:COMPLETED
      COMPLETED:20260122T090000Z
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now, threeDays, ZoneOffset.UTC)

    assertThat(tasks.map { it.due to it.completed }).containsExactly(
      Instant.parse("2026-01-22T07:00:00Z") to Instant.parse("2026-01-22T09:00:00Z"),
      Instant.parse("2026-01-23T07:00:00Z") to null,
      Instant.parse("2026-01-24T07:00:00Z") to null,
    )
    assertThat(tasks).allMatch { it.hasRecurrenceRule && it.title == "Pflanzen gießen" }
  }

  @Test
  fun `parseTasks keeps a completed series done on a completion day without occurrence as undated entry`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Müll rausbringen
      DUE:20260119T070000Z
      RRULE:FREQ=WEEKLY
      STATUS:COMPLETED
      COMPLETED:20260122T090000Z
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now, FetchWindow(Instant.parse("2026-01-22T00:00:00Z"), Instant.parse("2026-01-29T00:00:00Z")), ZoneOffset.UTC)

    assertThat(tasks.map { Triple(it.due, it.completed, it.hasRecurrenceRule) }).containsExactly(
      Triple(null, Instant.parse("2026-01-22T09:00:00Z"), true),
      Triple(Instant.parse("2026-01-26T07:00:00Z"), null, true),
    )
  }

  @Test
  fun `parseTasks expands a recurring task whose due date a client advanced on completion from the new due date`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Pflanzen gießen
      DUE:20260123T070000Z
      RRULE:FREQ=DAILY
      STATUS:NEEDS-ACTION
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now, threeDays, ZoneOffset.UTC)

    assertThat(tasks.map { it.due }).containsExactly(Instant.parse("2026-01-23T07:00:00Z"), Instant.parse("2026-01-24T07:00:00Z"))
    assertThat(tasks).allMatch { it.completed == null }
  }

  @Test
  fun `parseTasks applies RECURRENCE-ID overrides to their occurrence instead of listing them separately`() {
    val ical = """
      BEGIN:VCALENDAR
      BEGIN:VTODO
      UID:routine-2
      SUMMARY:Pflanzen gießen
      DUE:20260121T070000Z
      RRULE:FREQ=DAILY
      BEGIN:VALARM
      ACTION:DISPLAY
      DESCRIPTION:Erinnerung
      TRIGGER:-PT15M
      END:VALARM
      END:VTODO
      BEGIN:VTODO
      UID:routine-2
      RECURRENCE-ID:20260122T070000Z
      SUMMARY:Pflanzen gießen
      DUE:20260122T150000Z
      STATUS:COMPLETED
      COMPLETED:20260122T160000Z
      END:VTODO
      BEGIN:VTODO
      UID:routine-2
      RECURRENCE-ID:20260123T070000Z
      DUE:20260123T180000Z
      END:VTODO
      BEGIN:VTODO
      UID:routine-2
      RECURRENCE-ID:20260124T070000Z
      STATUS:CANCELLED
      END:VTODO
      END:VCALENDAR
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now, threeDays, ZoneOffset.UTC)

    assertThat(tasks.map { it.due to it.completed }).containsExactly(
      Instant.parse("2026-01-21T07:00:00Z") to null,
      Instant.parse("2026-01-22T15:00:00Z") to Instant.parse("2026-01-22T16:00:00Z"),
      Instant.parse("2026-01-23T18:00:00Z") to null,
    )
    assertThat(tasks).allMatch { it.hasRecurrenceRule && it.title == "Pflanzen gießen" && it.description == null }
  }

  @Test
  fun `parseTasks honors EXDATE on a completed recurring series`() {
    val ical = """
      BEGIN:VTODO
      SUMMARY:Pflanzen gießen
      DUE:20260120T070000Z
      RRULE:FREQ=DAILY
      EXDATE:20260123T070000Z
      STATUS:COMPLETED
      COMPLETED:20260122T090000Z
      END:VTODO
    """.trimIndent()

    val tasks = ICalParser.parseTasks(ical, now, threeDays, ZoneOffset.UTC)

    assertThat(tasks.map { it.due to it.completed }).containsExactly(
      Instant.parse("2026-01-22T07:00:00Z") to Instant.parse("2026-01-22T09:00:00Z"),
      Instant.parse("2026-01-24T07:00:00Z") to null,
    )
  }
}
