package de.chrgroth.familywall.adapter.out.mongodb

import io.quarkus.mongodb.panache.common.MongoEntity
import io.quarkus.mongodb.panache.kotlin.PanacheMongoRepositoryBase
import jakarta.enterprise.context.ApplicationScoped
import org.bson.codecs.pojo.annotations.BsonId
import java.time.Instant

/** A device token; only the SHA-256 hash of the token is stored. */
@MongoEntity(collection = "device_token")
class DeviceTokenDocument {
  @BsonId
  lateinit var id: String
  lateinit var ownerId: String
  lateinit var name: String
  lateinit var tokenHash: String
  lateinit var createdAt: Instant
  var lastUsedAt: Instant? = null
}

@ApplicationScoped
class DeviceTokenDocumentRepository : PanacheMongoRepositoryBase<DeviceTokenDocument, String>

/** The view presets the user changed, one document per user. */
@MongoEntity(collection = "view_preset")
class ViewPresetsDocument {
  @BsonId
  lateinit var ownerId: String
  var presets: MutableList<ViewPresetEntry> = mutableListOf()
}

class ViewPresetEntry {
  lateinit var id: String
  var widgets: MutableList<String> = mutableListOf()

  /** The widget keys that existed when the preset was saved; missing in presets saved before this field, see [ViewPresetRepositoryAdapter]. */
  var knownWidgets: MutableList<String>? = null

  var fontScalePercent: Int = 100
}

@ApplicationScoped
class ViewPresetsDocumentRepository : PanacheMongoRepositoryBase<ViewPresetsDocument, String>
