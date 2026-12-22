package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("monitoring")
interface MonitoringMessages {

  // health.html
  @Message
  fun monitoringSystemHealthTitle(): String

  @Message
  fun monitoringStatusSectionTitle(): String

  @Message
  fun monitoringOverallStatusLabel(): String

  @Message
  fun monitoringVersionLabel(): String

  @Message
  fun monitoringDatabaseStatusLabel(): String

  @Message
  fun monitoringStartersStatusLabel(): String

  @Message
  fun monitoringStatusUp(): String

  @Message
  fun monitoringStatusDown(): String

  @Message
  fun monitoringStartersCompleted(): String

  @Message
  fun monitoringStartersPending(): String

  @Message
  fun monitoringCronjobsStateTitle(): String

  @Message
  fun monitoringCronjobsLabel(): String

  @Message
  fun monitoringJobHeader(): String

  @Message
  fun monitoringCronHeader(): String

  @Message
  fun monitoringNextHeader(): String

  @Message
  fun monitoringNoCronjobsMessage(): String

  // release-notes.html / ReleaseNotesResource
  @Message
  fun monitoringReleaseNotesTitle(): String

  @Message
  fun monitoringReleaseNotesVersionsLabelSingular(versions: String): String

  @Message
  fun monitoringReleaseNotesVersionsLabelPlural(count: Int, versions: String): String
}
