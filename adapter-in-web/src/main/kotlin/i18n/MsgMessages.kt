package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle
interface MsgMessages {

  @Message
  fun languageToggleTitle(): String

  @Message
  fun languageToggleAriaLabel(): String

  @Message
  fun themeToggleTitle(): String

  @Message
  fun themeToggleAriaLabel(): String

  @Message
  fun profileLinkTitle(): String

  @Message
  fun profileLinkAriaLabel(): String

  @Message
  fun technicalMenuTitle(): String

  @Message
  fun navHealth(): String

  @Message
  fun navLogs(): String

  @Message
  fun navOverview(): String

  @Message
  fun navTechnical(): String

  @Message
  fun navAtlas(): String

  @Message
  fun navDocs(): String

  @Message
  fun navReleaseNotes(): String

  @Message
  fun navCode(): String

  @Message
  fun logout(): String

  @Message
  fun gearMenuTitle(): String

  @Message
  fun navPlanning(): String

  @Message
  fun navDevices(): String

  @Message
  fun navConnections(): String

  @Message
  fun navAdmin(): String

  @Message
  fun loginHeading(): String

  @Message
  fun loginUsername(): String

  @Message
  fun loginPassword(): String

  @Message
  fun loginSubmit(): String

  @Message
  fun loginTagline(): String

  @Message
  fun errorHeading(statusCode: Int): String

  @Message
  fun errorStackTrace(): String

  @Message
  fun btnAddTitle(): String

  @Message
  fun btnPublishVersionTitle(): String

  @Message
  fun diffStatusAdded(): String

  @Message
  fun diffStatusRemoved(): String

  @Message
  fun diffStatusModified(): String

  @Message
  fun closeAriaLabel(): String

  @Message
  fun backToDashboard(): String

  @Message
  fun backToAdmin(): String

  @Message
  fun backToStart(): String

  @Message
  fun pageActionsAriaLabel(): String
}
