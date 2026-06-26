package de.chrgroth.familywall.adapter.out.ical

import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Minimal iCal (RFC 5545) parser covering exactly what this app needs: VEVENT SUMMARY/DTSTART/DTEND.
 * Floating and TZID date-times are interpreted as UTC – good enough for a first version, see ADR backlog.
 */
object ICalParser {

  private val dateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
  private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

  fun parse(icalContent: String): List<FetchedICalEvent> {
    val events = mutableListOf<FetchedICalEvent>()
    var title: String? = null
    var start: Instant? = null
    var end: Instant? = null
    var inEvent = false

    unfoldLines(icalContent).forEach { line ->
      when {
        line == "BEGIN:VEVENT" -> {
          inEvent = true
          title = null
          start = null
          end = null
        }

        line == "END:VEVENT" -> {
          inEvent = false
          val resolvedTitle = title
          val resolvedStart = start
          val resolvedEnd = end ?: resolvedStart
          if (resolvedTitle != null && resolvedStart != null && resolvedEnd != null) {
            events += FetchedICalEvent(resolvedTitle, resolvedStart, resolvedEnd)
          }
        }

        inEvent && line.startsWith("SUMMARY") -> title = valueOf(line)
        inEvent && line.startsWith("DTSTART") -> start = parseDateTime(line)
        inEvent && line.startsWith("DTEND") -> end = parseDateTime(line)
      }
    }

    return events
  }

  private fun unfoldLines(icalContent: String): List<String> {
    val rawLines = icalContent.split("\r\n", "\n")
    val unfolded = mutableListOf<String>()
    rawLines.forEach { line ->
      if ((line.startsWith(" ") || line.startsWith("\t")) && unfolded.isNotEmpty()) {
        unfolded[unfolded.lastIndex] = unfolded.last() + line.substring(1)
      } else {
        unfolded += line
      }
    }
    return unfolded
  }

  private fun valueOf(line: String): String = line.substringAfter(':').unescape()

  private fun String.unescape(): String = replace("\\,", ",").replace("\\;", ";").replace("\\n", "\n").replace("\\\\", "\\")

  private fun parseDateTime(line: String): Instant? {
    val value = line.substringAfter(':')
    return try {
      when {
        value.endsWith("Z") -> LocalDateTime.parse(value.dropLast(1), dateTimeFormatter).toInstant(ZoneOffset.UTC)
        value.contains("T") -> LocalDateTime.parse(value, dateTimeFormatter).toInstant(ZoneOffset.UTC)
        else -> LocalDate.parse(value, dateFormatter).atStartOfDay().toInstant(ZoneOffset.UTC)
      }
    } catch (e: java.time.format.DateTimeParseException) {
      null
    }
  }
}
