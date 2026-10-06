package de.chrgroth.familywall.adapter.out.mongodb

import com.mongodb.client.model.Indexes
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import mu.KLogging

@ApplicationScoped
@Suppress("UnusedParameter")
class MongoIndexInitializer(
  private val userDocumentRepository: UserDocumentRepository,
  private val familyDocumentRepository: FamilyDocumentRepository,
  private val familyCalendarDocumentRepository: FamilyCalendarDocumentRepository,
  private val calendarEventDocumentRepository: CalendarEventDocumentRepository,
  private val freestylePlanDocumentRepository: FreestylePlanDocumentRepository,
  private val personalCalendarDocumentRepository: PersonalCalendarDocumentRepository,
  private val projectDocumentRepository: ProjectDocumentRepository,
  private val stagePlanDocumentRepository: StagePlanDocumentRepository,
) {

  fun onStartup(@Observes event: StartupEvent) {
    // app_user: speed up findByUsername
    userDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(UserRepositoryAdapter.USERNAME_FIELD),
    )
    // family: speed up findByMemberUserId
    familyDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(FamilyRepositoryAdapter.MEMBERS_USER_ID_FIELD),
    )
    // family_calendar: speed up findByFamilyId
    familyCalendarDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(FamilyCalendarRepositoryAdapter.FAMILY_ID_FIELD),
    )
    // family_calendar: speed up findByPersonalCalendarId (polling distributes one personal calendar to all families)
    familyCalendarDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(FamilyCalendarRepositoryAdapter.PERSONAL_CALENDAR_ID_FIELD),
    )
    // calendar_event: speed up findByFamilyId and event retention cleanup
    calendarEventDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(CalendarEventRepositoryAdapter.FAMILY_ID_FIELD),
    )
    calendarEventDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(CalendarEventRepositoryAdapter.CALENDAR_ID_FIELD, CalendarEventRepositoryAdapter.START_FIELD),
    )
    // freestyle_plan: speed up findByFamilyId
    freestylePlanDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(FreestylePlanRepositoryAdapter.FAMILY_ID_FIELD),
    )
    // personal_calendar: speed up findByOwnerId
    personalCalendarDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(PersonalCalendarRepositoryAdapter.OWNER_ID_FIELD),
    )
    // project: speed up findByOwnerId
    projectDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(ProjectRepositoryAdapter.OWNER_ID_FIELD),
    )
    // stage_plan: speed up findByOwnerId
    stagePlanDocumentRepository.mongoCollection().createIndex(
      Indexes.ascending(StagePlanRepositoryAdapter.OWNER_ID_FIELD),
    )
    logger.info { "MongoDB indexes ready." }
  }

  companion object : KLogging()
}
