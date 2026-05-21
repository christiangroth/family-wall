package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Indexes
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import mu.KLogging

@ApplicationScoped
@Suppress("UnusedParameter")
class MongoIndexInitializer(
  private val userDocumentRepository: UserDocumentRepository,
) {

  fun onStartup(@Observes event: StartupEvent) {
    // app_user: speed up findByUsername
    userDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(UserRepositoryAdapter.USERNAME_FIELD),
    )
    logger.info { "MongoDB indexes ready." }
  }

  companion object : KLogging()
}
