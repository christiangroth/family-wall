package de.chrgroth.familywall.adapter.`in`.starter

import com.mongodb.client.MongoClient
import de.chrgroth.quarkus.starters.domain.Starter
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty

/** One-time cleanup starter that drops legacy MongoDB collections removed during the personal dashboard slim-down (#136). */
@ApplicationScoped
@Suppress("Unused")
class DropLegacyCollectionsStarter(
  private val mongoClient: MongoClient,
  @param:ConfigProperty(name = "quarkus.mongodb.database")
  private val databaseName: String,
) : Starter {

  override val id: String = "2026-12-drop-legacy-collections"

  override fun execute() {
    val database = mongoClient.getDatabase(databaseName)
    val existingCollections = database.listCollectionNames().toSet()
    LEGACY_COLLECTIONS.forEach { name ->
      if (name in existingCollections) {
        database.getCollection(name).drop()
        logger.info { "Dropped legacy collection '$name'" }
      } else {
        logger.info { "Legacy collection '$name' does not exist, skipping" }
      }
    }
  }

  companion object : KLogging() {
    val LEGACY_COLLECTIONS = listOf(
      "family",
      "family_calendar",
      "calendar_event",
      "freestyle_plan",
      "personal_calendar",
      "working_hours",
    )
  }
}
