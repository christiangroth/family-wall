package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOneModel
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.load.LoadSnapshot
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDate

@ApplicationScoped
class LoadSnapshotRepositoryAdapter(
  private val documents: LoadSnapshotDocumentRepository,
  private val metrics: MongoQueryMetrics,
) : LoadSnapshotRepositoryPort {

  override fun find(ownerId: UserId, from: LocalDate, to: LocalDate): List<LoadSnapshot> =
    metrics.timed("load.snapshot.find") {
      documents.mongoCollection()
        .find(Filters.and(Filters.eq(OWNER_ID_FIELD, ownerId.value), Filters.gte(DATE_FIELD, from.toString()), Filters.lte(DATE_FIELD, to.toString())))
        .map { LoadSnapshot(UserId(it.ownerId), LocalDate.parse(it.date), it.events, it.todos) }
        .toList()
        .sortedBy(LoadSnapshot::date)
    }

  override fun saveAll(snapshots: List<LoadSnapshot>) {
    if (snapshots.isEmpty()) return
    metrics.timed("load.snapshot.save") {
      val writes = snapshots.map { snapshot ->
        val document = LoadSnapshotDocument().apply {
          id = "${snapshot.ownerId.value}:${snapshot.date}"
          ownerId = snapshot.ownerId.value
          date = snapshot.date.toString()
          events = snapshot.events
          todos = snapshot.todos
        }
        ReplaceOneModel(Filters.eq("_id", document.id), document, ReplaceOptions().upsert(true))
      }
      documents.mongoCollection().bulkWrite(writes)
    }
  }

  override fun deleteAll(ownerId: UserId) {
    metrics.timed("load.snapshot.delete") {
      documents.delete(OWNER_ID_FIELD, ownerId.value)
    }
  }

  companion object {
    const val OWNER_ID_FIELD = "ownerId"
    const val DATE_FIELD = "date"
  }
}
