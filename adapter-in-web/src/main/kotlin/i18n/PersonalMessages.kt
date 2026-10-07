package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("personal")
interface PersonalMessages {

  // -- profile entry point ---------------------------------------------------

  @Message
  fun personalSettingsHeading(): String

  @Message
  fun personalSettingsDescription(): String

  @Message
  fun personalCalendarsLinkLabel(): String

  // -- personal calendars page ---------------------------------------------------

  @Message
  fun personalCalendarsBreadcrumbLabel(): String

  @Message
  fun personalCalendarsHeading(): String

  @Message
  fun personalCalendarsDescription(): String

  @Message
  fun personalCalendarsEmptyMessage(): String

  @Message
  fun calendarsSectionHeading(): String

  @Message
  fun taskListsSectionHeading(): String

  @Message
  fun taskListsEmptyMessage(): String

  @Message
  fun addTaskListButtonTitle(): String

  @Message
  fun editTaskListButtonTitle(): String

  @Message
  fun deleteTaskListButtonTitle(): String

  @Message
  fun taskListModalTitle(): String

  @Message
  fun editTaskListModalTitle(): String

  @Message
  fun taskListUrlHint(): String

  @Message
  fun addPersonalCalendarButtonTitle(): String

  @Message
  fun colorColumnHeader(): String

  @Message
  fun nameColumnHeader(): String

  @Message
  fun urlColumnHeader(): String

  @Message
  fun authColumnHeader(): String

  @Message
  fun actionsColumnHeader(): String

  @Message
  fun noAuthLabel(): String

  @Message
  fun editPersonalCalendarButtonTitle(): String

  @Message
  fun deletePersonalCalendarButtonTitle(): String

  @Message
  fun personalCalendarModalTitle(): String

  @Message
  fun editPersonalCalendarModalTitle(): String

  @Message
  fun closeAriaLabel(): String

  @Message
  fun nameLabel(): String

  @Message
  fun urlLabel(): String

  @Message
  fun urlHint(): String

  @Message
  fun colorLabel(): String

  @Message
  fun authUsernameLabel(): String

  @Message
  fun authPasswordLabel(): String

  @Message
  fun authPasswordKeepHint(): String

  @Message
  fun testConnectionButtonTitle(): String

  @Message
  fun cancelButtonTitle(): String

  @Message
  fun saveButtonTitle(): String

  @Message
  fun deletePersonalCalendarModalTitle(): String

  @Message
  fun deletePersonalCalendarConfirmationPrefix(): String

  @Message
  fun deletePersonalCalendarConfirmationSuffix(): String

  @Message
  fun deleteButtonTitle(): String

  @Message
  fun refreshFailedMessage(): String

  @Message
  fun networkErrorMessage(): String

  @Message
  fun enterUrlFirstMessage(): String

  @Message
  fun testingConnectionMessage(): String

  // -- personal calendar resource messages ---------------------------------------------------

  @Message
  fun personalCalendarAddedMessage(): String

  @Message
  fun personalCalendarUpdatedMessage(): String

  @Message
  fun personalCalendarDeletedMessage(): String

  @Message
  fun personalCalendarNotFoundError(): String

  @Message
  fun userNotFoundError(): String

  @Message
  fun blankInputError(): String

  @Message
  fun invalidUrlError(): String

  @Message
  fun invalidColorError(): String

  @Message
  fun fetchFailedError(): String

  @Message
  fun unexpectedError(): String

  // -- task list connection test result ---------------------------------------------------

  @Message
  fun taskListTestResultNoTasksMessage(): String

  @Message
  fun taskListTestResultSuccessMessage(openTaskCount: Int, undatedTaskCount: Int): String

  @Message
  fun taskListTestResultRecurringTasksNote(recurringTaskCount: Int): String

  // -- personal area & projects ---------------------------------------------------

  @Message
  fun personalAreaLinkTitle(): String

  @Message
  fun personalAreaBreadcrumbLabel(): String

  @Message
  fun personalAreaHeading(): String

  @Message
  fun personalAreaDescription(): String

  @Message
  fun projectsCardTitle(): String

  @Message
  fun projectsCardDescription(): String

  @Message
  fun sourcesCardDescription(): String

  @Message
  fun projectsBreadcrumbLabel(): String

  @Message
  fun projectsHeading(): String

  @Message
  fun projectsDescription(): String

  @Message
  fun projectsEmptyMessage(): String

  @Message
  fun showArchivedLabel(): String

  @Message
  fun archivedBadge(): String

  @Message
  fun addRootProjectButtonTitle(): String

  @Message
  fun addSubProjectButtonTitle(): String

  @Message
  fun renameProjectButtonTitle(): String

  @Message
  fun moveProjectButtonTitle(): String

  @Message
  fun archiveProjectButtonTitle(): String

  @Message
  fun restoreProjectButtonTitle(): String

  @Message
  fun deleteProjectButtonTitle(): String

  @Message
  fun projectNameLabel(): String

  @Message
  fun newProjectModalTitle(): String

  @Message
  fun newSubProjectModalTitle(): String

  @Message
  fun renameProjectModalTitle(): String

  @Message
  fun moveProjectModalTitle(): String

  @Message
  fun moveProjectParentLabel(): String

  @Message
  fun rootLevelOption(): String

  @Message
  fun deleteProjectModalTitle(): String

  @Message
  fun deleteProjectConfirmationPrefix(): String

  @Message
  fun deleteProjectConfirmationSuffix(): String

  @Message
  fun deleteProjectSubtreeWarning(): String

  @Message
  fun projectCreatedMessage(): String

  @Message
  fun projectUpdatedMessage(): String

  @Message
  fun projectMovedMessage(): String

  @Message
  fun projectArchivedMessage(): String

  @Message
  fun projectRestoredMessage(): String

  @Message
  fun projectDeletedMessage(): String

  @Message
  fun projectNotFoundError(): String

  @Message
  fun projectBlankNameError(): String

  @Message
  fun projectInvalidNameError(): String

  @Message
  fun projectDuplicateNameError(): String

  @Message
  fun projectInvalidParentError(): String

  // -- project goals ---------------------------------------------------

  @Message
  fun goalsButtonTitle(): String

  @Message
  fun openGoalsBadge(): String

  @Message
  fun nextDueLabel(): String

  @Message
  fun goalsEmptyMessage(): String

  @Message
  fun goalTextPlaceholder(): String

  @Message
  fun goalDueDateLabel(): String

  @Message
  fun addGoalButtonTitle(): String

  @Message
  fun editGoalButtonTitle(): String

  @Message
  fun deleteGoalButtonTitle(): String

  @Message
  fun toggleGoalDoneTitle(): String

  @Message
  fun editGoalModalTitle(): String

  @Message
  fun goalTextLabel(): String

  @Message
  fun overdueLabel(): String

  @Message
  fun goalAddedMessage(): String

  @Message
  fun goalUpdatedMessage(): String

  @Message
  fun goalDeletedMessage(): String

  @Message
  fun goalNotFoundError(): String

  @Message
  fun goalBlankError(): String

  @Message
  fun goalInvalidError(): String

  @Message
  fun goalInvalidDateError(): String

  // -- planning rhythm ---------------------------------------------------

  @Message
  fun planningCardTitle(): String

  @Message
  fun planningCardDescription(): String

  @Message
  fun planningCardNotConfigured(): String

  @Message
  fun planningBreadcrumbLabel(): String

  @Message
  fun planningHeading(): String

  @Message
  fun planningDescription(): String

  @Message
  fun planningUnitLabel(): String

  @Message
  fun planningUnitWeeks(): String

  @Message
  fun planningUnitDays(): String

  @Message
  fun planningLengthLabel(): String

  @Message
  fun planningStartDayLabel(): String

  @Message
  fun planningStartDateLabel(): String

  @Message
  fun planningStartDateHint(): String

  @Message
  fun planningRulesHeading(): String

  @Message
  fun planningMaxProjectsLabel(): String

  @Message
  fun planningMaxGoalsLabel(): String

  @Message
  fun planningNoLimitHint(): String

  @Message
  fun planningStagesHeading(): String

  @Message
  fun planningCurrentStageLabel(): String

  @Message
  fun planningNextStageLabel(): String

  @Message
  fun planningDaysSuffix(): String

  @Message
  fun planningNotConfiguredMessage(): String

  @Message
  fun planningSavedMessage(): String

  @Message
  fun planningInvalidInputError(): String

  @Message
  fun planningInvalidLengthError(): String

  @Message
  fun planningInvalidRuleError(): String

  // -- stage planning ---------------------------------------------------

  @Message
  fun stagesCardTitle(): String

  @Message
  fun stagesCardDescription(): String

  @Message
  fun stagesBreadcrumbLabel(): String

  @Message
  fun stagesHeading(): String

  @Message
  fun stagesDescription(): String

  @Message
  fun stagesNotConfiguredMessage(): String

  @Message
  fun stageProjectCountTitle(): String

  @Message
  fun stageEmptyMessage(): String

  @Message
  fun stageChooseProjectOption(): String

  @Message
  fun stageAddProjectButtonTitle(): String

  @Message
  fun stageRemoveProjectButtonTitle(): String

  @Message
  fun stageGoalPlaceholder(): String

  @Message
  fun stageProjectLimitReached(): String

  @Message
  fun stageHistoryHeading(): String

  @Message
  fun stageProjectAddedMessage(): String

  @Message
  fun stageProjectRemovedMessage(): String

  @Message
  fun stageNoRhythmError(): String

  @Message
  fun stageNotEditableError(): String

  @Message
  fun stageProjectAlreadyPlannedError(): String

  @Message
  fun stageProjectNotPlannedError(): String

  @Message
  fun stageTooManyProjectsError(): String

  @Message
  fun stageTooManyGoalsError(): String

  @Message
  fun projectArchivedInsteadOfDeletedMessage(): String

  // -- working hours ---------------------------------------------------

  @Message
  fun workingHoursCardTitle(): String

  @Message
  fun workingHoursCardDescription(): String

  @Message
  fun workingHoursBreadcrumbLabel(): String

  @Message
  fun workingHoursHeading(): String

  @Message
  fun workingHoursDescription(): String

  @Message
  fun workingHoursPlaceholder(): String

  @Message
  fun workingHoursFormatHint(): String

  @Message
  fun workingHoursCopyToWeekdaysTitle(): String

  @Message
  fun workingHoursSavedMessage(): String

  @Message
  fun workingHoursInvalidRangeError(): String

  @Message
  fun workingHoursOverlappingError(): String

  @Message
  fun workingHoursTooManyError(): String

  @Message
  fun workingHoursInvalidFormatError(day: String): String

  // -- stage calendar ---------------------------------------------------

  @Message
  fun stageCalendarHeading(): String

  @Message
  fun stageCalendarDescription(): String

  @Message
  fun stageCalendarShowCurrent(): String

  @Message
  fun stageCalendarShowNext(): String

  @Message
  fun stageCalendarReloadButtonTitle(): String

  @Message
  fun stageCalendarLoadingMessage(): String

  @Message
  fun stageCalendarAllDayLabel(): String

  @Message
  fun stageCalendarDueLabel(): String

  @Message
  fun stageCalendarWorkingTimeLabel(): String

  @Message
  fun stageCalendarUndatedTasksHeading(): String

  @Message
  fun stageCalendarFailedSourcesPrefix(): String
}
