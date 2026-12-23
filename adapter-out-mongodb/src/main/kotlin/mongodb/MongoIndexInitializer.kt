package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.IndexOptions
import com.mongodb.client.model.Indexes
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import mu.KLogging

@ApplicationScoped
@Suppress("UnusedParameter")
class MongoIndexInitializer(
  private val userDocumentRepository: UserDocumentRepository,
  private val projectDocumentRepository: ProjectDocumentRepository,
  private val stagePlanDocumentRepository: StagePlanDocumentRepository,
  private val loadSnapshotDocumentRepository: LoadSnapshotDocumentRepository,
  private val deviceTokenDocumentRepository: DeviceTokenDocumentRepository,
  private val pushSubscriptionDocumentRepository: PushSubscriptionDocumentRepository,
) {

  fun onStartup(@Observes event: StartupEvent) {
    // app_user: speed up findByUsername
    userDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(UserRepositoryAdapter.USERNAME_FIELD),
    )
    // project: speed up findByOwnerId
    projectDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(ProjectRepositoryAdapter.OWNER_ID_FIELD),
    )
    // stage_plan: speed up findByOwnerId
    stagePlanDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(StagePlanRepositoryAdapter.OWNER_ID_FIELD),
    )
    // load_snapshot: speed up the history range per user
    loadSnapshotDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(LoadSnapshotRepositoryAdapter.OWNER_ID_FIELD, LoadSnapshotRepositoryAdapter.DATE_FIELD),
    )
    // device_token: lookup by token hash on every wall request, list by owner
    deviceTokenDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(DeviceTokenRepositoryAdapter.TOKEN_HASH_FIELD),
      IndexOptions().unique(true),
    )
    deviceTokenDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(DeviceTokenRepositoryAdapter.OWNER_ID_FIELD),
    )
    // push_subscription: speed up findByUser
    pushSubscriptionDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(PushSubscriptionRepositoryAdapter.USER_ID_FIELD),
    )
    logger.info { "MongoDB indexes ready." }
  }

  companion object : KLogging()
}
