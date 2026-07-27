package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("family")
interface FamilyMessages {

  // -- overview page --------------------------------------------------------

  @Message
  fun familyCreateFamilyActionLabel(): String

  @Message
  fun familyPendingInvitationsHeading(): String

  @Message
  fun familyInvitationIntro(invitedBy: String): String

  @Message
  fun familyInvitationOutro(): String

  @Message
  fun familyDeclineActionLabel(): String

  @Message
  fun familyAcceptActionLabel(): String

  @Message
  fun familyYourFamiliesHeading(): String

  @Message
  fun familyNoFamiliesEmptyStateText(): String

  @Message
  fun familyDeclineInvitationModalTitle(): String

  @Message
  fun familyInvitationConfirmPrefix(): String

  @Message
  fun familyDeclineInvitationConfirmSuffix(): String

  @Message
  fun familyAcceptInvitationModalTitle(): String

  @Message
  fun familyAcceptInvitationConfirmSuffix(): String

  @Message
  fun familyCancelActionLabel(): String

  @Message
  fun familyModalCloseActionLabel(): String

  @Message
  fun familyNameFieldLabel(): String

  @Message
  fun familyCreateSubmitActionLabel(): String

  @Message
  fun familyRefreshFailedMessage(): String

  @Message
  fun familyNetworkErrorMessage(): String

  // -- dashboard page --------------------------------------------------------

  @Message
  fun familyManageCalendarsActionLabel(): String

  @Message
  fun familyManagePlansActionLabel(): String

  @Message
  fun familyManageMembersActionLabel(): String

  @Message
  fun familyRangeTodayPlus2Label(): String

  @Message
  fun familyRangeTodayPlus6Label(): String

  @Message
  fun familyFilterAllEventsLabel(): String

  @Message
  fun familyFilterMyEventsLabel(): String

  @Message
  fun familyNoUpcomingEventsText(): String

  // -- users (members) page --------------------------------------------------------

  @Message
  fun familyMembersHeading(): String

  @Message
  fun familyDeleteFamilyActionLabel(): String

  @Message
  fun familyLeaveFamilyActionLabel(): String

  @Message
  fun familyInviteMemberActionLabel(): String

  @Message
  fun familyMemberNameColumnHeader(): String

  @Message
  fun familyEmojiLabel(): String

  @Message
  fun familyMemberStatusColumnHeader(): String

  @Message
  fun familyMemberActionsColumnHeader(): String

  @Message
  fun familyOwnerBadgeLabel(): String

  @Message
  fun familyMemberActiveStatusLabel(): String

  @Message
  fun familyMemberInvitedStatusLabel(): String

  @Message
  fun familyRemoveMemberActionLabel(): String

  @Message
  fun familyUsernameFieldLabel(): String

  @Message
  fun familyInviteSubmitActionLabel(): String

  @Message
  fun familySetEmojiModalTitle(): String

  @Message
  fun familySaveActionLabel(): String

  @Message
  fun familyRemoveMemberConfirmPrefix(): String

  @Message
  fun familyRemoveMemberConfirmSuffix(): String

  @Message
  fun familyRemoveActionLabel(): String

  @Message
  fun familyConfirmActionOnFamilyPrefix(): String

  @Message
  fun familyDeleteFamilyConfirmSuffix(): String

  @Message
  fun familyDeleteActionLabel(): String

  @Message
  fun familyLeaveFamilyConfirmSuffix(): String

  @Message
  fun familyLeaveActionLabel(): String

  // -- FamilyResource success messages --------------------------------------------------------

  @Message
  fun familyCreatedMessage(): String

  @Message
  fun familyDeletedMessage(): String

  @Message
  fun familyLeftMessage(): String

  @Message
  fun familyInvitationSentMessage(): String

  @Message
  fun familyMemberRemovedMessage(): String

  @Message
  fun familyEmojiSavedMessage(): String

  @Message
  fun familyInvitationAcceptedMessage(): String

  @Message
  fun familyInvitationDeclinedMessage(): String

  // -- FamilyResource error messages --------------------------------------------------------

  @Message
  fun familyNotFoundError(): String

  @Message
  fun familyNotOwnerError(): String

  @Message
  fun familyUserNotFoundError(): String

  @Message
  fun familyAlreadyMemberError(): String

  @Message
  fun familyMemberNotFoundError(): String

  @Message
  fun familyCannotRemoveOwnerError(): String

  @Message
  fun familyBlankInputError(): String

  @Message
  fun familyNotInvitedError(): String

  @Message
  fun familyOwnerCannotLeaveError(): String

  @Message
  fun familyNotMemberError(): String

  @Message
  fun familyUnexpectedError(): String
}
