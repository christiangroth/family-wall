package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("calendar")
interface CalendarMessages {

  @Message
  fun calendarTestResultNoEventsMessage(): String

  @Message
  fun calendarTestResultSuccessMessage(totalEventCount: Int, upcomingEventCount: Int): String

  @Message
  fun calendarTestResultNoUpcomingEventsNote(): String

  @Message
  fun calendarTestResultRecurringEventsNote(recurringEventCount: Int): String

  @Message
  fun calendarTestResultSampleTitlesNote(samples: String): String
}
