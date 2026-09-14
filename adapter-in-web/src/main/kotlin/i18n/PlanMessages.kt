package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("plan")
@Suppress("TooManyFunctions")
interface PlanMessages {

  // -- shared labels (used in both plan.html and plans.html) -------------

  @Message
  fun planListLabel(): String

  @Message
  fun planCloseLabel(): String

  @Message
  fun planCancelLabel(): String

  @Message
  fun planDeleteLabel(): String

  @Message
  fun planSaveLabel(): String

  @Message
  fun planNameFieldLabel(): String

  @Message
  fun planWeekdaysLabel(): String

  @Message
  fun planRefreshFailedError(): String

  @Message
  fun planNetworkError(): String

  // -- plan.html - breadcrumb, header & evaluation card -------------------

  @Message
  fun planEvaluationLabel(): String

  @Message
  fun planAddEvaluationButtonLabel(): String

  @Message
  fun planEditEvaluationButtonLabel(): String

  @Message
  fun planRemoveEvaluationButtonLabel(): String

  @Message
  fun planWeekCountUnitLabel(): String

  // -- plan.html - week grid actions --------------------------------------

  @Message
  fun planInsertWeekStartButtonLabel(): String

  @Message
  fun planInsertWeekStartButtonText(): String

  @Message
  fun planInsertWeekEndButtonLabel(): String

  @Message
  fun planInsertWeekEndButtonText(): String

  @Message
  fun planClearWeekButtonLabel(): String

  @Message
  fun planCopyDayPrevButtonLabel(): String

  @Message
  fun planCopyDayNextButtonLabel(): String

  @Message
  fun planClearDayButtonLabel(): String

  @Message
  fun planEditEventTitle(eventTitle: String): String

  @Message
  fun planWeekLabel(weekNumber: Int): String

  @Message
  fun planWeekLabelPrefix(): String

  @Message
  fun planMinutesUnitAbbr(): String

  @Message
  fun planHoursUnitAbbr(): String

  @Message
  fun planEvaluationLabelColumnHeader(): String

  @Message
  fun planEvaluationAverageColumnHeader(): String

  @Message
  fun planEvaluationSumColumnHeader(): String

  // -- plan.html - event modal ---------------------------------------------

  @Message
  fun planEventModalTitle(): String

  @Message
  fun planEditEventModalTitle(): String

  @Message
  fun planWeekFieldLabel(): String

  @Message
  fun planWeekdayFieldLabel(): String

  @Message
  fun planStartFieldLabel(): String

  @Message
  fun planEndFieldLabel(): String

  @Message
  fun planTitleFieldLabel(): String

  @Message
  fun planColorFieldLabel(): String

  @Message
  fun planMembersFieldLabel(): String

  // -- plan.html - evaluation modal -----------------------------------------

  @Message
  fun planEvaluationModalTitle(): String

  @Message
  fun planEditEvaluationModalTitle(): String

  @Message
  fun planEvaluationLabelFieldLabel(): String

  @Message
  fun planEvaluationMatchTypeFieldLabel(): String

  @Message
  fun planEvaluationMatchTypeTextOption(): String

  @Message
  fun planEvaluationMatchTypeRegexOption(): String

  @Message
  fun planEvaluationMatchTypeColorOption(): String

  @Message
  fun planEvaluationMatchValueFieldLabel(): String

  // -- plan.html - confirm action modal & JS confirmation texts ------------

  @Message
  fun planConfirmActionModalTitle(): String

  @Message
  fun planConfirmLabel(): String

  @Message
  fun planConfirmRemoveEvaluationText(): String

  @Message
  fun planConfirmClearWeekText(): String

  @Message
  fun planConfirmClearDayText(): String

  @Message
  fun planConfirmCopyDayNextText(): String

  @Message
  fun planConfirmCopyDayPrevText(): String

  // -- plans.html - list page -----------------------------------------------

  @Message
  fun planAddButtonLabel(): String

  @Message
  fun planWeeksColumnHeader(): String

  @Message
  fun planTimeRangeColumnHeader(): String

  @Message
  fun planActionsColumnHeader(): String

  @Message
  fun planEmptyStateText(): String

  // -- plans.html - add/edit plan modal -------------------------------------

  @Message
  fun planEditLabel(): String

  @Message
  fun planAddModalTitle(): String

  @Message
  fun planWeekCountFieldLabel(): String

  @Message
  fun planEarliestTimeFieldLabel(): String

  @Message
  fun planLatestTimeFieldLabel(): String

  @Message
  fun planWeekdayMondayAbbr(): String

  @Message
  fun planWeekdayTuesdayAbbr(): String

  @Message
  fun planWeekdayWednesdayAbbr(): String

  @Message
  fun planWeekdayThursdayAbbr(): String

  @Message
  fun planWeekdayFridayAbbr(): String

  @Message
  fun planWeekdaySaturdayAbbr(): String

  @Message
  fun planWeekdaySundayAbbr(): String

  // -- plans.html - delete plan modal --------------------------------------

  @Message
  fun planDeletePlanModalTitle(): String

  @Message
  fun planConfirmDeletePlanPrefix(): String

  @Message
  fun planConfirmDeletePlanSuffix(): String

  // -- FreestylePlanResource - success messages ----------------------------

  @Message
  fun planCreatedMessage(): String

  @Message
  fun planUpdatedMessage(): String

  @Message
  fun planDeletedMessage(): String

  @Message
  fun planEventAddedMessage(): String

  @Message
  fun planEventUpdatedMessage(): String

  @Message
  fun planEventDeletedMessage(): String

  @Message
  fun planWeekInsertedMessage(): String

  @Message
  fun planWeekClearedMessage(): String

  @Message
  fun planDayClearedMessage(): String

  @Message
  fun planDayCopiedMessage(): String

  @Message
  fun planEvaluationAddedMessage(): String

  @Message
  fun planEvaluationUpdatedMessage(): String

  @Message
  fun planEvaluationRemovedMessage(): String

  // -- FreestylePlanResource - error messages -------------------------------

  @Message
  fun planNotFoundError(): String

  @Message
  fun planNotMemberError(): String

  @Message
  fun planBlankInputError(): String

  @Message
  fun planInvalidWeekCountError(): String

  @Message
  fun planInvalidTimeRangeError(): String

  @Message
  fun planInvalidWeekdaysError(): String

  @Message
  fun planEventNotFoundError(): String

  @Message
  fun planInvalidMemberError(): String

  @Message
  fun planInvalidEventSlotError(): String

  @Message
  fun planInvalidTimeGranularityError(): String

  @Message
  fun planEvaluationNotFoundError(): String

  @Message
  fun planInvalidEvaluationRegexError(): String

  @Message
  fun planFamilyNotFoundError(): String

  @Message
  fun planUnexpectedError(): String
}
