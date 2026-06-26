package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class FamilyCalendarRepositoryAdapter(
  private val calendarDocumentRepository: FamilyCalendarDocumentRepository,
  private val mongoQueryMetrics: MongoQueryMetrics,
) : FamilyCalendarRepositoryPort {

  override fun findById(id: CalendarId): FamilyCalendar? =
    mongoQueryMetrics.timed("calendar.findById") {
      calendarDocumentRepository.findById(id.value)?.toDomain()
    }

  override fun findByFamilyId(familyId: FamilyId): List<FamilyCalendar> =
    mongoQueryMetrics.timed("calendar.findByFamilyId") {
      calendarDocumentRepository.find(FAMILY_ID_FIELD, familyId.value).list().map { it.toDomain() }
    }

  override fun findAll(): List<FamilyCalendar> =
    mongoQueryMetrics.timed("calendar.findAll") {
      calendarDocumentRepository.listAll().map { it.toDomain() }
    }

  override fun save(calendar: FamilyCalendar) {
    mongoQueryMetrics.timed("calendar.save") {
      val doc = calendar.toDocument()
      calendarDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, calendar.id.value),
        doc,
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun delete(id: CalendarId) {
    mongoQueryMetrics.timed("calendar.delete") {
      calendarDocumentRepository.mongoCollection().deleteOne(Filters.eq(ID_FIELD, id.value))
    }
  }

  private fun FamilyCalendarDocument.toDomain() = FamilyCalendar(
    id = CalendarId(id),
    familyId = FamilyId(familyId),
    name = name,
    icalUrl = icalUrl,
    color = color,
    authCredentials = authCredentials?.let { CalendarAuthCredentials(it.username, it.password) },
    filterRules = filterRules.map { CalendarFilterRule(it.pattern, UserId(it.memberId)) },
  )

  private fun FamilyCalendar.toDocument() = FamilyCalendarDocument().also { doc ->
    doc.id = id.value
    doc.familyId = familyId.value
    doc.name = name
    doc.icalUrl = icalUrl
    doc.color = color
    doc.authCredentials = authCredentials?.let { credentials ->
      CalendarAuthCredentialsDocument().also {
        it.username = credentials.username
        it.password = credentials.password
      }
    }
    doc.filterRules = filterRules.map { rule ->
      CalendarFilterRuleDocument().also {
        it.pattern = rule.pattern
        it.memberId = rule.memberId.value
      }
    }
  }

  companion object {
    internal const val ID_FIELD = "_id"
    internal const val FAMILY_ID_FIELD = "familyId"
  }
}
