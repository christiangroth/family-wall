package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.planning.WorkingHours
import de.chrgroth.familywall.domain.model.planning.WorkingTimeRange
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.planning.WorkingHoursRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.DayOfWeek
import java.time.LocalTime

@ApplicationScoped
class WorkingHoursRepositoryAdapter(
  private val workingHoursDocumentRepository: WorkingHoursDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : WorkingHoursRepositoryPort {

  override fun findByOwnerId(ownerId: UserId): WorkingHours? =
    mongoQueryMetrics.timed("workingHours.findByOwnerId") {
      workingHoursDocumentRepository.findById(ownerId.value)?.toDomain()
    }

  override fun save(workingHours: WorkingHours) {
    mongoQueryMetrics.timed("workingHours.save") {
      workingHoursDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, workingHours.ownerId.value),
        workingHours.toDocument(),
        ReplaceOptions().upsert(true),
      )
    }
  }

  private fun WorkingHoursDocument.toDomain() = WorkingHours(
    ownerId = UserId(ownerId),
    ranges = ranges.orEmpty().map { WorkingTimeRange(DayOfWeek.valueOf(it.dayOfWeek), LocalTime.parse(it.start), LocalTime.parse(it.end)) },
  )

  private fun WorkingHours.toDocument() = WorkingHoursDocument().also { doc ->
    doc.ownerId = ownerId.value
    doc.ranges = ranges.map { range ->
      WorkingTimeRangeDocument().also {
        it.dayOfWeek = range.dayOfWeek.name
        it.start = range.start.toString()
        it.end = range.end.toString()
      }
    }
  }

  companion object {
    internal const val ID_FIELD = "_id"
  }
}
