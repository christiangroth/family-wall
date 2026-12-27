package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import com.mongodb.client.model.Updates
import de.chrgroth.familywall.domain.model.device.DashboardWidget
import de.chrgroth.familywall.domain.model.device.DeviceToken
import de.chrgroth.familywall.domain.model.device.ViewPreset
import de.chrgroth.familywall.domain.model.device.ViewPresetId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.device.DeviceTokenRepositoryPort
import de.chrgroth.familywall.domain.port.device.ViewPresetRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.Instant

@ApplicationScoped
class DeviceTokenRepositoryAdapter(
  private val documents: DeviceTokenDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : DeviceTokenRepositoryPort {

  override fun save(token: DeviceToken) {
    metrics.timed("device.token.save") {
      val document = DeviceTokenDocument().apply {
        id = token.id
        ownerId = token.ownerId.value
        name = token.name
        tokenHash = token.tokenHash
        createdAt = token.createdAt
        lastUsedAt = token.lastUsedAt
      }
      documents.mongoCollection().replaceOne(Filters.eq("_id", token.id), document, ReplaceOptions().upsert(true))
    }
  }

  override fun findByHash(tokenHash: String): DeviceToken? = metrics.timed("device.token.find-by-hash") {
    documents.find(TOKEN_HASH_FIELD, tokenHash).firstResult()?.toDomain()
  }

  override fun findByOwner(ownerId: UserId): List<DeviceToken> = metrics.timed("device.token.find-by-owner") {
    documents.list(OWNER_ID_FIELD, ownerId.value).map { it.toDomain() }
  }

  override fun delete(ownerId: UserId, deviceId: String): Boolean = metrics.timed("device.token.delete") {
    documents.mongoCollection().deleteOne(Filters.and(Filters.eq("_id", deviceId), Filters.eq(OWNER_ID_FIELD, ownerId.value))).deletedCount > 0
  }

  override fun updateLastUsed(deviceId: String, lastUsedAt: Instant) {
    metrics.timed("device.token.update-last-used") {
      documents.mongoCollection().updateOne(Filters.eq("_id", deviceId), Updates.set(LAST_USED_AT_FIELD, lastUsedAt))
    }
  }

  private fun DeviceTokenDocument.toDomain(): DeviceToken = DeviceToken(
    id = id,
    ownerId = UserId(ownerId),
    name = name,
    tokenHash = tokenHash,
    createdAt = createdAt,
    lastUsedAt = lastUsedAt,
  )

  companion object {
    const val OWNER_ID_FIELD = "ownerId"
    const val TOKEN_HASH_FIELD = "tokenHash"
    private const val LAST_USED_AT_FIELD = "lastUsedAt"
  }
}

@ApplicationScoped
class ViewPresetRepositoryAdapter(
  private val documents: ViewPresetsDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : ViewPresetRepositoryPort {

  override fun find(ownerId: UserId): List<ViewPreset> = metrics.timed("view.preset.find") {
    documents.findById(ownerId.value)?.presets.orEmpty().mapNotNull { it.toDomain() }
  }

  override fun save(ownerId: UserId, preset: ViewPreset) {
    metrics.timed("view.preset.save") {
      val document = documents.findById(ownerId.value) ?: ViewPresetsDocument().apply { this.ownerId = ownerId.value }
      document.presets.removeIf { it.id == preset.id.key }
      document.presets.add(
        ViewPresetEntry().apply {
          id = preset.id.key
          widgets = preset.widgets.map { it.key }.sorted().toMutableList()
          knownWidgets = DashboardWidget.entries.map { it.key }.sorted().toMutableList()
          fontScalePercent = preset.fontScalePercent
        },
      )
      documents.mongoCollection().replaceOne(Filters.eq("_id", ownerId.value), document, ReplaceOptions().upsert(true))
    }
  }

  override fun delete(ownerId: UserId, id: ViewPresetId) {
    metrics.timed("view.preset.delete") {
      val document = documents.findById(ownerId.value) ?: return@timed
      if (document.presets.removeIf { it.id == id.key }) {
        documents.mongoCollection().replaceOne(Filters.eq("_id", ownerId.value), document)
      }
    }
  }

  private fun ViewPresetEntry.toDomain(): ViewPreset? {
    val presetId = ViewPresetId.fromKey(id) ?: return null
    val stored = widgets.mapNotNull { DashboardWidget.fromKey(it) }.toMutableSet()
    // the Routinen tile came out of the Aufgaben tile: presets saved before it existed show it wherever they show the Aufgaben tile
    if (DashboardWidget.ROUTINES.key !in knownWidgets.orEmpty() && DashboardWidget.TODOS in stored) stored += DashboardWidget.ROUTINES
    return ViewPreset(presetId, stored, fontScalePercent)
  }
}
