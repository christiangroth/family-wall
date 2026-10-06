package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class PersonalCalendarRepositoryAdapter(
  private val calendarDocumentRepository: PersonalCalendarDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : PersonalCalendarRepositoryPort {

  override fun findById(id: PersonalCalendarId): PersonalCalendar? =
    mongoQueryMetrics.timed("personalCalendar.findById") {
      calendarDocumentRepository.findById(id.value)?.toDomain()
    }

  override fun findByOwnerId(ownerId: UserId): List<PersonalCalendar> =
    mongoQueryMetrics.timed("personalCalendar.findByOwnerId") {
      calendarDocumentRepository.find(OWNER_ID_FIELD, ownerId.value).list().map { it.toDomain() }
    }

  override fun save(calendar: PersonalCalendar) {
    mongoQueryMetrics.timed("personalCalendar.save") {
      calendarDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, calendar.id.value),
        calendar.toDocument(),
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun delete(id: PersonalCalendarId) {
    mongoQueryMetrics.timed("personalCalendar.delete") {
      calendarDocumentRepository.mongoCollection().deleteOne(Filters.eq(ID_FIELD, id.value))
    }
  }

  private fun PersonalCalendarDocument.toDomain() = PersonalCalendar(
    id = PersonalCalendarId(id),
    ownerId = UserId(ownerId),
    name = name,
    icalUrl = icalUrl,
    color = color,
    authCredentials = authCredentials?.let { CalendarAuthCredentials(it.username, it.password) },
    kind = kind?.let { PersonalCalendarKind.valueOf(it) } ?: PersonalCalendarKind.EVENTS,
  )

  private fun PersonalCalendar.toDocument() = PersonalCalendarDocument().also { doc ->
    doc.id = id.value
    doc.ownerId = ownerId.value
    doc.name = name
    doc.icalUrl = icalUrl
    doc.color = color
    doc.kind = kind.name
    doc.authCredentials = authCredentials?.let { credentials ->
      CalendarAuthCredentialsDocument().also {
        it.username = credentials.username
        it.password = credentials.password
      }
    }
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val OWNER_ID_FIELD = "ownerId"
  }
}
