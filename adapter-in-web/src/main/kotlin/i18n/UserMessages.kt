package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("user")
interface UserMessages {

  @Message
  fun userProfileTitle(): String

  @Message
  fun userProfileHeading(): String

  @Message
  fun userAccountInfoHeading(): String

  @Message
  fun userUsernameLabel(): String

  @Message
  fun userCreatedLabel(): String

  @Message
  fun userLastLoginLabel(): String

  @Message
  fun userChangeUsernameHeading(): String

  @Message
  fun userNewUsernameLabel(): String

  @Message
  fun userChangeUsernameButton(): String

  @Message
  fun userChangePasswordHeading(): String

  @Message
  fun userCurrentPasswordLabel(): String

  @Message
  fun userNewPasswordLabel(): String

  @Message
  fun userConfirmPasswordLabel(): String

  @Message
  fun userChangePasswordButton(): String

  @Message
  fun userUsernameChangedMessage(): String

  @Message
  fun userPasswordChangedMessage(): String

  @Message
  fun userOperationCompletedMessage(): String

  @Message
  fun userNotFoundError(): String

  @Message
  fun userUsernameAlreadyExistsError(): String

  @Message
  fun userInvalidCurrentPasswordError(): String

  @Message
  fun userBlankInputError(): String

  @Message
  fun userPasswordsDoNotMatchError(): String

  @Message
  fun userSessionExpiredError(): String

  @Message
  fun userUnexpectedError(): String

  @Message
  fun userInvalidCredentialsError(): String

  @Message
  fun userRateLimitedError(): String
}
