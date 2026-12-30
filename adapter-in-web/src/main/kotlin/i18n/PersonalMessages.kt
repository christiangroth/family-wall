package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("personal")
interface PersonalMessages {

  // -- personal calendars page ---------------------------------------------------
























  @Message
  fun closeAriaLabel(): String

  @Message
  fun nameLabel(): String






  @Message
  fun authPasswordKeepHint(): String


  @Message
  fun cancelButtonTitle(): String

  @Message
  fun saveButtonTitle(): String




  @Message
  fun deleteButtonTitle(): String

  @Message
  fun refreshFailedMessage(): String

  @Message
  fun networkErrorMessage(): String



  // -- personal calendar resource messages ---------------------------------------------------





  @Message
  fun userNotFoundError(): String

  @Message
  fun blankInputError(): String




  @Message
  fun unexpectedError(): String

  // -- task list connection test result ---------------------------------------------------




  // -- personal area & projects ---------------------------------------------------

  @Message
  fun projectsCardTitle(): String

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

  @Message
  fun collapseSubProjectsTitle(): String

  @Message
  fun expandSubProjectsTitle(): String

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
  fun goalDoneAtLabel(date: String): String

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
  fun stageGoalSuggestionLabel(): String

  @Message
  fun stageGoalSuggestionOption(): String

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














  // -- stage calendar ---------------------------------------------------

  // -- connections ---------------------------------------------------

  @Message
  fun connectionsHeading(): String

  @Message
  fun connectionsNextcloudHeading(): String

  @Message
  fun connectionsStatusDisconnected(): String

  @Message
  fun connectionsStatusPending(): String

  @Message
  fun connectionsStatusConnected(): String

  @Message
  fun connectionsServerUrlLabel(): String

  @Message
  fun connectionsServerUrlPlaceholder(): String

  @Message
  fun connectionsConnectButton(): String

  @Message
  fun connectionsDiscoverButton(): String

  @Message
  fun connectionsDisconnectButton(): String

  @Message
  fun connectionsDefaultRoleLabel(): String

  @Message
  fun connectionsDefaultRoleShow(): String

  @Message
  fun connectionsDefaultRoleHide(): String

  @Message
  fun connectionsTableCalendarHeader(): String

  @Message
  fun connectionsTableRoleHeader(): String

  @Message
  fun connectionsRoleBirthdays(): String

  @Message
  fun connectionsRoleHidden(): String

  @Message
  fun connectionsRoleShow(): String

  @Message
  fun connectionsRolePrivate(): String

  @Message
  fun connectionsRoleOptional(): String

  @Message
  fun connectionsEventsHeading(): String

  @Message
  fun connectionsTodosHeading(): String

  @Message
  fun connectionsConnectFailedMessage(): String

  @Message
  fun connectionsInvalidServerUrlMessage(): String

  @Message
  fun connectionsLoginButton(): String

  @Message
  fun connectionsLoginPendingMessage(): String

  @Message
  fun grafanaHeading(): String

  @Message
  fun grafanaStackUrlLabel(): String

  @Message
  fun grafanaTokenLabel(): String

  @Message
  fun grafanaConnectButton(): String

  @Message
  fun grafanaDisconnectButton(): String

  @Message
  fun grafanaSystemHeader(): String

  @Message
  fun grafanaTemplateHeader(): String

  @Message
  fun grafanaShowHeader(): String

  @Message
  fun grafanaSaveMessage(): String

  @Message
  fun grafanaConnectFailedMessage(): String

  @Message fun connectionsWeatherHeading(): String
  @Message fun connectionsWeatherNoLocation(): String
  @Message fun connectionsWeatherSearchLabel(): String
  @Message fun connectionsWeatherSearchPlaceholder(): String
  @Message fun connectionsWeatherSearchButton(): String
  @Message fun connectionsWeatherSelectButton(): String
  @Message fun connectionsWeatherClearButton(): String
  @Message fun connectionsWeatherNoResultsMessage(): String
  @Message fun connectionsWeatherSearchFailedMessage(): String
  @Message fun connectionsWeatherSaveFailedMessage(): String
  @Message fun connectionsWeatherClearFailedMessage(): String

  // -- personal dashboard ------------------------------------------------------

  @Message
  fun dashboardTitle(): String

  @Message
  fun dashboardLoading(): String

  @Message
  fun dashboardLoadError(): String

  @Message
  fun dashboardAgendaUnavailable(): String

  @Message
  fun dashboardSystemsUnavailable(): String

  @Message
  fun dashboardBirthdaysNone(): String

  @Message
  fun dashboardClockAriaLabel(): String

  @Message
  fun dashboardEventsAriaLabel(): String

  @Message
  fun dashboardSystemsAriaLabel(): String

  @Message
  fun dashboardTodosAriaLabel(): String

  @Message
  fun dashboardRoutinesAriaLabel(): String

  @Message
  fun dashboardLoadAriaLabel(): String

  @Message
  fun dashboardFocusAriaLabel(): String

  @Message
  fun dashboardWeatherAriaLabel(): String

  @Message
  fun dashboardOutlookAriaLabel(): String

  @Message
  fun dashboardBirthdaysAriaLabel(): String

  @Message
  fun dashboardLabelToday(): String

  @Message
  fun dashboardLabelTomorrow(): String

  @Message
  fun dashboardLoadMethod(): String

  @Message
  fun dashboardWeekdaysShort(): String

  @Message
  fun dashboardWeekdaysLong(): String

  // -- planning page -----------------------------------------------------------

  @Message
  fun planPageTitle(): String

  @Message
  fun planPageDescription(): String

  // -- device views and device tokens ---------------------------------------------
  @Message
  fun deviceActivationTitle(): String

  @Message
  fun deviceActivationPending(): String

  @Message
  fun deviceActivationFailed(): String

  @Message
  fun deviceActivationRateLimited(): String

  @Message
  fun devicesHeading(): String

  @Message
  fun devicesViewsHeading(): String

  @Message
  fun devicesViewsDescription(): String

  @Message
  fun devicesFontScaleLabel(): String

  @Message
  fun devicesSaveButton(): String

  @Message
  fun devicesResetButton(): String

  @Message
  fun devicesSavedMessage(): String

  @Message
  fun devicesOpenLink(): String

  @Message
  fun devicesViewPcLandscape(): String

  @Message
  fun devicesViewPcPortrait(): String

  @Message
  fun devicesViewPhone(): String

  @Message
  fun devicesViewWall(): String

  @Message
  fun devicesWidgetEvents(): String

  @Message
  fun devicesWidgetTodos(): String

  @Message
  fun devicesWidgetRoutines(): String

  @Message
  fun devicesWidgetLoad(): String

  @Message
  fun devicesWidgetFocus(): String

  @Message
  fun devicesWidgetWeather(): String

  @Message
  fun devicesWidgetOutlook(): String

  @Message
  fun devicesWidgetBirthdays(): String

  @Message
  fun devicesWidgetSystems(): String

  @Message
  fun devicesTokensHeading(): String

  @Message
  fun devicesTokensDescription(): String

  @Message
  fun devicesNameLabel(): String

  @Message
  fun devicesNamePlaceholder(): String

  @Message
  fun devicesCreateButton(): String

  @Message
  fun devicesCreatedMessage(): String

  @Message
  fun devicesCopyButton(): String

  @Message
  fun devicesTableName(): String

  @Message
  fun devicesTableCreated(): String

  @Message
  fun devicesTableLastUsed(): String

  @Message
  fun devicesNeverUsed(): String

  @Message
  fun devicesRevokeButton(): String

  @Message
  fun devicesRevokeConfirm(): String

  @Message
  fun devicesNone(): String

  @Message
  fun devicesNameInvalidError(): String

  @Message
  fun devicesTooManyError(): String

  @Message
  fun devicesViewInvalidError(): String

  @Message
  fun devicesNotFoundError(): String

  @Message
  fun devicesRequestFailed(): String

  @Message
  fun pushHeading(): String

  @Message
  fun pushDescription(): String

  @Message
  fun pushNotConfigured(): String

  @Message
  fun pushThisDeviceHeading(): String

  @Message
  fun pushThisDeviceDescription(): String

  @Message
  fun pushEnableButton(): String

  @Message
  fun pushDisableButton(): String

  @Message
  fun pushTestButton(): String

  @Message
  fun pushStatusEnabled(): String

  @Message
  fun pushStatusDisabled(): String

  @Message
  fun pushStatusUnsupported(): String

  @Message
  fun pushStatusDenied(): String

  @Message
  fun pushEnabledSuccess(): String

  @Message
  fun pushDisabledSuccess(): String

  @Message
  fun pushDevicesHeading(): String

  @Message
  fun pushDevicesEmpty(): String

  @Message
  fun pushThisDeviceBadge(): String

  @Message
  fun pushRemoveDeviceButton(): String

  @Message
  fun pushDeviceRemoved(): String

  @Message
  fun pushTestNoDevices(): String

  @Message
  fun pushTestResult(delivered: Int, devices: Int): String

  @Message
  fun pushRequestFailed(): String

  @Message
  fun pushNotConfiguredError(): String

  @Message
  fun pushInvalidSubscriptionError(): String

  @Message
  fun pushSubscriptionNotFoundError(): String

  // -- display settings (profile page) ---------------------------------------------

  @Message
  fun displaySettingsHeading(): String

  @Message
  fun displaySettingsHint(): String

  @Message
  fun displaySettingsTabsLabel(): String

  @Message
  fun displaySettingsTabsHint(): String

  @Message
  fun displaySettingsFontSizeLabel(): String

  @Message
  fun displaySettingsSaveButton(): String

  @Message
  fun displayTabToday(): String

  @Message
  fun displayTabWeek(): String

  @Message
  fun displayTabFocus(): String

  @Message
  fun displayTabStatus(): String

  @Message
  fun displayFontSizeSmall(): String

  @Message
  fun displayFontSizeNormal(): String

  @Message
  fun displayFontSizeLarge(): String

  @Message
  fun displayFontSizeExtraLarge(): String

  @Message
  fun displaySettingsChangedMessage(): String

  @Message
  fun displayNoVisibleTabError(): String

  @Message
  fun displayInvalidSettingsError(): String
}
