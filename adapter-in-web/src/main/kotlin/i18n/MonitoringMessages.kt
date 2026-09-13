package de.chrgroth.familywall.adapter.`in`.web.i18n

import io.quarkus.qute.i18n.Message
import io.quarkus.qute.i18n.MessageBundle

@MessageBundle("monitoring")
interface MonitoringMessages {

  // health.html
  @Message
  fun monitoringSystemHealthTitle(): String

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
  fun monitoringMongoDbTitle(): String

  @Message
  fun monitoringCollectionsLabel(): String

  @Message
  fun monitoringCollectionHeader(): String

  @Message
  fun monitoringCountHeader(): String

  @Message
  fun monitoringSizeHeader(): String

  @Message
  fun monitoringTotalLabel(): String

  @Message
  fun monitoringQueriesLast24hLabel(): String

  @Message
  fun monitoringQueryHeader(): String

  @Message
  fun monitoringExecutionsHeader(): String

  @Message
  fun monitoringHttpTitle(): String

  @Message
  fun monitoringResponsesLast24hLabel(): String

  @Message
  fun monitoringOperationHeader(): String

  @Message
  fun monitoringScriptingTitle(): String

  @Message
  fun monitoringScriptExecutionsLabel(): String

  @Message
  fun monitoringNoScriptExecutionsMessage(): String

  @Message
  fun monitoringTypeHeader(): String

  @Message
  fun monitoringEntityHeader(): String

  @Message
  fun monitoringPropertyHeader(): String

  @Message
  fun monitoringErrorsHeader(): String

  @Message
  fun monitoringTotalMsHeader(): String

  @Message
  fun monitoringNowLabel(): String

  // config.html
  @Message
  fun monitoringConfigurationTitle(): String

  @Message
  fun monitoringEnvironmentLabel(): String

  @Message
  fun monitoringKeyHeader(): String

  @Message
  fun monitoringValueHeader(): String

  @Message
  fun monitoringConfigLabel(): String

  // logs.html
  @Message
  fun monitoringLogsTitle(): String

  @Message
  fun monitoringLogsSubtitle(): String

  @Message
  fun monitoringChronologicalLabel(): String

  @Message
  fun monitoringGroupedLabel(): String

  @Message
  fun monitoringNoLogsMessage(): String

  @Message
  fun monitoringLogGroupEntriesLabel(count: Int): String

  @Message
  fun monitoringTimestampHeader(): String

  @Message
  fun monitoringMessageHeader(): String

  @Message
  fun monitoringStacktraceHeader(): String

  @Message
  fun monitoringLevelHeader(): String

  @Message
  fun monitoringClassHeader(): String

  @Message
  fun monitoringShowLabel(): String

  // mongodb-viewer.html
  @Message
  fun monitoringMongoDbViewerTitle(): String

  @Message
  fun monitoringSelectCollectionPlaceholder(): String

  @Message
  fun monitoringNoDocumentsForSchemaMessage(): String

  @Message
  fun monitoringFiltersTitle(): String

  @Message
  fun monitoringContainsBadge(): String

  @Message
  fun monitoringContainsPlaceholder(): String

  @Message
  fun monitoringIdBadge(): String

  @Message
  fun monitoringEqualsPlaceholder(): String

  @Message
  fun monitoringInPlaceholder(): String

  @Message
  fun monitoringNotInPlaceholder(): String

  @Message
  fun monitoringSortTitle(): String

  @Message
  fun monitoringNoSortOption(): String

  @Message
  fun monitoringAscLabel(): String

  @Message
  fun monitoringDescLabel(): String

  @Message
  fun monitoringApplyFiltersButton(): String

  @Message
  fun monitoringResultsTitle(): String

  @Message
  fun monitoringDocumentsTotalLabel(count: Long): String

  @Message
  fun monitoringPerPageLabel(): String

  @Message
  fun monitoringNoDocumentsMatchMessage(): String

  @Message
  fun monitoringPageLabel(page: Int, totalPages: Int): String

  @Message
  fun monitoringPrevButton(): String

  @Message
  fun monitoringNextButton(): String

  // release-notes.html / ReleaseNotesResource
  @Message
  fun monitoringReleaseNotesTitle(): String

  @Message
  fun monitoringReleaseNotesVersionsLabelSingular(versions: String): String

  @Message
  fun monitoringReleaseNotesVersionsLabelPlural(count: Int, versions: String): String
}
