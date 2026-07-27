package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("admin")
interface AdminMessages {

  // dashboard.html
  @Message
  fun adminDashboardPageTitle(): String

  @Message
  fun adminUserManagementTileAriaLabel(): String

  @Message
  fun adminUsersTileLabel(): String

  @Message
  fun adminFamilyWallTileAriaLabel(): String

  @Message
  fun adminFamilyWallTileSubtitle(): String

  // users.html - page header and table
  @Message
  fun adminUserManagementTitle(): String

  @Message
  fun adminNewUserButtonLabel(): String

  @Message
  fun adminUsersTableNameHeader(): String

  @Message
  fun adminRolesLabel(): String

  @Message
  fun adminUsersTableStatusHeader(): String

  @Message
  fun adminUsersTableSinceHeader(): String

  @Message
  fun adminUsersTableLastLoginHeader(): String

  @Message
  fun adminUsersTableActionsHeader(): String

  @Message
  fun adminAddRolesButtonLabel(): String

  @Message
  fun adminManageRolesTooltip(): String

  @Message
  fun adminUserStatusActiveLabel(): String

  @Message
  fun adminUserStatusInactiveLabel(): String

  @Message
  fun adminUserStatusClickToDeactivateTooltip(): String

  @Message
  fun adminUserStatusClickToActivateTooltip(): String

  @Message
  fun adminSetPasswordLabel(): String

  @Message
  fun adminDeleteUserTooltip(): String

  // users.html - modals
  @Message
  fun adminModalCloseAriaLabel(): String

  @Message
  fun adminUsernameLabel(): String

  @Message
  fun adminPasswordLabel(): String

  @Message
  fun adminCancelButtonLabel(): String

  @Message
  fun adminCreateButtonLabel(): String

  @Message
  fun adminNewPasswordLabel(): String

  @Message
  fun adminManageRolesModalTitle(): String

  @Message
  fun adminSaveRolesButtonLabel(): String

  // users.html - JS toast and confirmation messages
  @Message
  fun adminRefreshFailedError(): String

  @Message
  fun adminNetworkError(): String

  @Message
  fun adminUsernameRequiredError(): String

  @Message
  fun adminDeleteUserConfirmMessage(username: String): String

  // AdminUserManagementResource.kt - success messages
  @Message
  fun adminUserCreatedSuccess(): String

  @Message
  fun adminUserActivatedSuccess(): String

  @Message
  fun adminUserDeactivatedSuccess(): String

  @Message
  fun adminPasswordSetSuccess(): String

  @Message
  fun adminRolesUpdatedSuccess(): String

  @Message
  fun adminUserDeletedSuccess(): String

  // AdminUserManagementResource.kt - error messages
  @Message
  fun adminUserNotFoundError(): String

  @Message
  fun adminUsernameAlreadyExistsError(): String

  @Message
  fun adminBlankInputError(): String

  @Message
  fun adminCannotDeactivateSelfError(): String

  @Message
  fun adminCannotDeleteSelfError(): String

  @Message
  fun adminPasswordBlankError(): String

  @Message
  fun adminUnexpectedError(): String
}
