package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("calendar")
interface CalendarMessages {

  // -- calendars page ------------------------------------------------------

  @Message
  fun calendarsBreadcrumbLabel(): String

  @Message
  fun calendarsHeading(): String

  @Message
  fun addCalendarButtonTitle(): String

  @Message
  fun addCalendarButtonAriaLabel(): String

  @Message
  fun calendarColorColumnHeader(): String

  @Message
  fun calendarNameColumnHeader(): String

  @Message
  fun calendarFilterColumnHeader(): String

  @Message
  fun calendarActionsColumnHeader(): String

  @Message
  fun editCalendarButtonTitle(): String

  @Message
  fun editCalendarButtonAriaLabel(): String

  @Message
  fun deleteCalendarButtonTitle(): String

  @Message
  fun deleteCalendarButtonAriaLabel(): String

  @Message
  fun calendarModalTitle(): String

  @Message
  fun calendarModalCloseAriaLabel(): String

  @Message
  fun calendarFilterRuleLabel(): String

  @Message
  fun calendarFilterMemberLabel(): String

  @Message
  fun calendarFilterMemberNoneOption(): String

  @Message
  fun cancelButtonTitle(): String

  @Message
  fun cancelButtonAriaLabel(): String

  @Message
  fun saveButtonTitle(): String

  @Message
  fun saveButtonAriaLabel(): String

  @Message
  fun editCalendarModalTitle(): String

  @Message
  fun deleteCalendarModalTitle(): String

  @Message
  fun deleteCalendarModalCloseAriaLabel(): String

  @Message
  fun deleteCalendarConfirmationPrefix(): String

  @Message
  fun deleteCalendarConfirmationSuffix(): String

  @Message
  fun deleteButtonTitle(): String

  @Message
  fun deleteButtonAriaLabel(): String

  @Message
  fun refreshFailedMessage(): String

  @Message
  fun networkErrorMessage(): String

  // -- calendar resource messages -------------------------------------------

  @Message
  fun calendarAddedMessage(): String

  @Message
  fun calendarUpdatedMessage(): String

  @Message
  fun calendarDeletedMessage(): String

  @Message
  fun calendarNotFoundError(): String

  @Message
  fun notMemberError(): String

  @Message
  fun blankInputError(): String

  @Message
  fun fetchFailedError(): String

  @Message
  fun invalidMemberError(): String

  @Message
  fun familyNotFoundError(): String

  @Message
  fun unexpectedError(): String

  // -- connection test result -----------------------------------------------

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

  // -- calendar references ------------------------------------------------

  @Message
  fun calendarsDescription(): String

  @Message
  fun managePersonalCalendarsLinkLabel(): String

  @Message
  fun calendarOwnerColumnHeader(): String

  @Message
  fun calendarVisibilityColumnHeader(): String

  @Message
  fun calendarsEmptyMessage(): String

  @Message
  fun personalCalendarLabel(): String

  @Message
  fun noLinkableCalendarsHint(): String

  @Message
  fun calendarColorOverrideLabel(): String

  @Message
  fun calendarIncludePatternsLabel(): String

  @Message
  fun calendarExcludePatternsLabel(): String

  @Message
  fun calendarVisibilityHint(): String

  @Message
  fun personalCalendarNotFoundError(): String

  @Message
  fun alreadyLinkedError(): String

  @Message
  fun notSourceOwnerError(): String

  @Message
  fun invalidColorError(): String

  @Message
  fun invalidPatternError(): String
}
