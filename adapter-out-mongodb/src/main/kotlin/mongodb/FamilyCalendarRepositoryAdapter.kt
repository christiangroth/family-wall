package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Filters
import com.mongodb.client.model.ReplaceOptions
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityFilter
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityMode
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.LegacyFamilyCalendar
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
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
      calendarDocumentRepository.find(FAMILY_ID_FIELD, familyId.value).list().mapNotNull { it.toDomain() }
    }

  override fun findByPersonalCalendarId(personalCalendarId: PersonalCalendarId): List<FamilyCalendar> =
    mongoQueryMetrics.timed("calendar.findByPersonalCalendarId") {
      calendarDocumentRepository.find(PERSONAL_CALENDAR_ID_FIELD, personalCalendarId.value).list().mapNotNull { it.toDomain() }
    }

  override fun findAll(): List<FamilyCalendar> =
    mongoQueryMetrics.timed("calendar.findAll") {
      calendarDocumentRepository.listAll().mapNotNull { it.toDomain() }
    }

  override fun findLegacyCalendars(): List<LegacyFamilyCalendar> =
    mongoQueryMetrics.timed("calendar.findLegacyCalendars") {
      calendarDocumentRepository.listAll().mapNotNull { it.toLegacyDomain() }
    }

  override fun save(calendar: FamilyCalendar) {
    mongoQueryMetrics.timed("calendar.save") {
      calendarDocumentRepository.mongoCollection().replaceOne(
        Filters.eq(ID_FIELD, calendar.id.value),
        calendar.toDocument(),
        ReplaceOptions().upsert(true),
      )
    }
  }

  override fun delete(id: CalendarId) {
    mongoQueryMetrics.timed("calendar.delete") {
      calendarDocumentRepository.mongoCollection().deleteOne(Filters.eq(ID_FIELD, id.value))
    }
  }

  // Not yet migrated documents have no personal calendar and are invisible to everything but the migration.
  private fun FamilyCalendarDocument.toDomain(): FamilyCalendar? {
    val personalCalendarId = personalCalendarId ?: return null
    return FamilyCalendar(
      id = CalendarId(id),
      familyId = FamilyId(familyId),
      personalCalendarId = PersonalCalendarId(personalCalendarId),
      color = color,
      visibilityFilters = visibilityFilters.orEmpty().map { CalendarVisibilityFilter(it.pattern, CalendarVisibilityMode.valueOf(it.mode)) },
      filterRules = filterRules.orEmpty().map { CalendarFilterRule(it.pattern, UserId(it.memberId)) },
    )
  }

  private fun FamilyCalendarDocument.toLegacyDomain(): LegacyFamilyCalendar? {
    if (personalCalendarId != null) {
      return null
    }
    return LegacyFamilyCalendar(
      id = CalendarId(id),
      familyId = FamilyId(familyId),
      name = name.orEmpty(),
      icalUrl = icalUrl.orEmpty(),
      color = color ?: DEFAULT_COLOR,
      authCredentials = authCredentials?.let { CalendarAuthCredentials(it.username, it.password) },
      filterRules = filterRules.orEmpty().map { CalendarFilterRule(it.pattern, UserId(it.memberId)) },
    )
  }

  private fun FamilyCalendar.toDocument() = FamilyCalendarDocument().also { doc ->
    doc.id = id.value
    doc.familyId = familyId.value
    doc.personalCalendarId = personalCalendarId.value
    doc.color = color
    doc.visibilityFilters = visibilityFilters.map { filter ->
      CalendarVisibilityFilterDocument().also {
        it.pattern = filter.pattern
        it.mode = filter.mode.name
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
    internal const val PERSONAL_CALENDAR_ID_FIELD = "personalCalendarId"
    private const val DEFAULT_COLOR = "#1db954"
  }
}
