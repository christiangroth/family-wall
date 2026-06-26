package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.time.Instant

@ApplicationScoped
class CalendarEventRepositoryAdapter(
  private val eventDocumentRepository: CalendarEventDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : CalendarEventRepositoryPort {

  override fun findByFamilyId(familyId: FamilyId): List<CalendarEvent> =
    mongoQueryMetrics.timed("calendarEvent.findByFamilyId") {
      eventDocumentRepository.find(FAMILY_ID_FIELD, familyId.value).list().map { it.toDomain() }
    }

  override fun replaceEventsForCalendar(calendarId: CalendarId, events: List<CalendarEvent>) {
    mongoQueryMetrics.timed("calendarEvent.replaceEventsForCalendar") {
      eventDocumentRepository.mongoCollection().deleteMany(Filters.eq(CALENDAR_ID_FIELD, calendarId.value))
      if (events.isNotEmpty()) {
        eventDocumentRepository.persist(events.map { it.toDocument() })
      }
    }
  }

  override fun deleteByCalendarId(calendarId: CalendarId) {
    mongoQueryMetrics.timed("calendarEvent.deleteByCalendarId") {
      eventDocumentRepository.mongoCollection().deleteMany(Filters.eq(CALENDAR_ID_FIELD, calendarId.value))
    }
  }

  override fun deleteEventsEndingBefore(cutoff: Instant) {
    mongoQueryMetrics.timed("calendarEvent.deleteEventsEndingBefore") {
      eventDocumentRepository.mongoCollection().deleteMany(Filters.lt(END_FIELD, cutoff))
    }
  }

  private fun CalendarEventDocument.toDomain() = CalendarEvent(
    id = CalendarEventId(id),
    calendarId = CalendarId(calendarId),
    familyId = FamilyId(familyId),
    title = title,
    start = start,
    end = end,
    assignedMemberIds = assignedMemberIds.map { UserId(it) },
  )

  private fun CalendarEvent.toDocument() = CalendarEventDocument().also { doc ->
    doc.id = id.value
    doc.calendarId = calendarId.value
    doc.familyId = familyId.value
    doc.title = title
    doc.start = start
    doc.end = end
    doc.assignedMemberIds = assignedMemberIds.map { it.value }
  }

  companion object {
    internal const val FAMILY_ID_FIELD = "familyId"
    internal const val CALENDAR_ID_FIELD = "calendarId"
    internal const val START_FIELD = "start"
    internal const val END_FIELD = "end"
  }
}
