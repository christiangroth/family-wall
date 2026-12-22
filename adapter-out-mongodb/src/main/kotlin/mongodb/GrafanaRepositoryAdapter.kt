package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.grafana.*
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.grafana.GrafanaRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import org.bson.Document

@ApplicationScoped
class GrafanaRepositoryAdapter(
  private val documents: GrafanaConnectionDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : GrafanaRepositoryPort {
  override fun find(ownerId: UserId): GrafanaConnection? = metrics.timed("grafana.find") { documents.findById(ownerId.value)?.let { decode(Document.parse(it.payload), ownerId) } }
  override fun save(connection: GrafanaConnection) { metrics.timed("grafana.save") {
    val doc = GrafanaConnectionDocument().also { it.ownerId = connection.ownerId.value; it.payload = encode(connection).toJson() }
    documents.mongoCollection().replaceOne(Filters.eq("_id", connection.ownerId.value), doc, ReplaceOptions().upsert(true))
  } }
  override fun delete(ownerId: UserId) { metrics.timed("grafana.delete") { documents.deleteById(ownerId.value) } }

  private fun encode(value: GrafanaConnection) = Document("stackUrl", value.stackUrl).append("encryptedToken", value.encryptedToken)
    .append("datasourceUid", value.datasourceUid).append("systems", value.systems.map { system ->
      Document("job", system.job).append("name", system.name).append("template", system.template.name).append("visible", system.visible)
        .append("thresholds", Document("warningPercent", system.thresholds.warningPercent).append("criticalPercent", system.thresholds.criticalPercent)
          .append("warningHours", system.thresholds.warningHours).append("criticalHours", system.thresholds.criticalHours))
    })

  private fun decode(doc: Document, ownerId: UserId): GrafanaConnection = GrafanaConnection(
    ownerId, doc.getString("stackUrl"), doc.getString("encryptedToken"), doc.getString("datasourceUid"),
    (doc["systems"] as? List<*>)?.mapNotNull { (it as? Document)?.let { row ->
      val thresholds = row.get("thresholds", Document::class.java) ?: Document()
      GrafanaSystem(row.getString("job"), row.getString("name"), GrafanaTemplate.valueOf(row.getString("template")), row.getBoolean("visible", true),
        SystemThresholds(thresholds.getDouble("warningPercent"), thresholds.getDouble("criticalPercent"), thresholds.getDouble("warningHours"), thresholds.getDouble("criticalHours")))
    } }.orEmpty(),
  )
}
