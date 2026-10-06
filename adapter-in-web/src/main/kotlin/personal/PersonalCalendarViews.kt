package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.adapter.`in`.web.calendar.CalendarTestResult
import de.chrgroth.familywall.adapter.`in`.web.calendar.toApiResult
import de.chrgroth.familywall.adapter.`in`.web.i18n.CalendarMessages
import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalConnectionTestResult
import de.chrgroth.familywall.domain.model.personal.TaskListConnectionTestResult

// Deliberately carries no password: it is never sent back to the browser, a blank password field on edit keeps the stored one.
data class PersonalCalendarView(
  val id: String,
  val name: String,
  val color: String,
  val url: String,
  val authUsername: String,
  val kind: String,
)

fun PersonalCalendar.toView() = PersonalCalendarView(
  id = id.value,
  name = name,
  color = color,
  url = icalUrl,
  authUsername = authCredentials?.username.orEmpty(),
  kind = kind.name,
)

fun PersonalConnectionTestResult.toApiResult(personalMessages: PersonalMessages, calendarMessages: CalendarMessages): CalendarTestResult = when (this) {
  is PersonalConnectionTestResult.Events -> result.toApiResult(calendarMessages)
  is PersonalConnectionTestResult.Tasks -> result.toApiResult(personalMessages, calendarMessages)
}

private fun TaskListConnectionTestResult.toApiResult(personalMessages: PersonalMessages, calendarMessages: CalendarMessages): CalendarTestResult {
  if (openTaskCount == 0) {
    return CalendarTestResult(true, personalMessages.taskListTestResultNoTasksMessage())
  }

  val message = buildString {
    append(personalMessages.taskListTestResultSuccessMessage(openTaskCount, undatedTaskCount))
    if (recurringTaskCount > 0) {
      append(" ").append(personalMessages.taskListTestResultRecurringTasksNote(recurringTaskCount))
    }
    if (sampleTitles.isNotEmpty()) {
      append(" ").append(calendarMessages.calendarTestResultSampleTitlesNote(sampleTitles.joinToString(", ")))
    }
  }
  return CalendarTestResult(true, message)
}
