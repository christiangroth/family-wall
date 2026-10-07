package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.calendar.CalendarFilterRule
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityFilter
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityMode
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMember
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.StoredPassword
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarMigrationPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import com.mongodb.client.MongoClient
import com.mongodb.client.MongoCollection
import com.mongodb.client.model.Filters
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.bson.Document
import org.junit.jupiter.api.Test
import java.util.UUID

@QuarkusTest
class FamilyCalendarRepositoryTests {

  @Inject
  lateinit var calendarRepository: FamilyCalendarRepositoryPort

  @Inject
  lateinit var mongoClient: MongoClient

  @Inject
  lateinit var familyRepository: FamilyRepositoryPort

  @Inject
  lateinit var personalCalendarRepository: PersonalCalendarRepositoryPort

  @Inject
  lateinit var calendarMigration: CalendarMigrationPort

  @Inject
  lateinit var tokenEncryption: TokenEncryptionPort

  private fun calendar(familyId: FamilyId = FamilyId(UUID.randomUUID().toString()), personalCalendarId: PersonalCalendarId = PersonalCalendarId(UUID.randomUUID().toString())) =
    FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = familyId,
      personalCalendarId = personalCalendarId,
      color = "#ff0000",
      visibilityFilters = listOf(CalendarVisibilityFilter("Familie", CalendarVisibilityMode.INCLUDE), CalendarVisibilityFilter("privat", CalendarVisibilityMode.EXCLUDE)),
      filterRules = listOf(CalendarFilterRule("Schule.*", UserId(UUID.randomUUID().toString()))),
    )

  private fun collection(): MongoCollection<Document> = mongoClient.getDatabase("familywall").getCollection("family_calendar")

  // Writes a document in the shape family calendars had before they became references to personal calendars.
  private fun saveLegacyDocument(familyId: FamilyId): String {
    val id = UUID.randomUUID().toString()
    collection().insertOne(
      Document("_id", id)
        .append("familyId", familyId.value)
        .append("name", "Schule")
        .append("icalUrl", "https://schule.example/$id.ics")
        .append("color", "#123456")
        .append("authCredentials", Document("username", "user").append("password", "secret"))
        .append("filterRules", emptyList<Document>()),
    )
    return id
  }

  @Test
  fun `findById returns null when calendar does not exist`() {
    assertThat(calendarRepository.findById(CalendarId(UUID.randomUUID().toString()))).isNull()
  }

  @Test
  fun `save creates calendar and findById retrieves it with visibility filters and filter rules`() {
    val calendar = calendar()

    calendarRepository.save(calendar)

    assertThat(calendarRepository.findById(calendar.id)).isEqualTo(calendar)
  }

  @Test
  fun `findByFamilyId and findByPersonalCalendarId return matching calendars only`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val personalCalendarId = PersonalCalendarId(UUID.randomUUID().toString())
    val inFamily = calendar(familyId = familyId)
    val ofPersonalCalendar = calendar(personalCalendarId = personalCalendarId)
    calendarRepository.save(inFamily)
    calendarRepository.save(ofPersonalCalendar)

    assertThat(calendarRepository.findByFamilyId(familyId)).containsExactly(inFamily)
    assertThat(calendarRepository.findByPersonalCalendarId(personalCalendarId)).containsExactly(ofPersonalCalendar)
  }

  @Test
  fun `delete removes the calendar`() {
    val calendar = calendar()
    calendarRepository.save(calendar)

    calendarRepository.delete(calendar.id)

    assertThat(calendarRepository.findById(calendar.id)).isNull()
  }

  @Test
  fun `legacy documents are only visible to the migration`() {
    val familyId = FamilyId(UUID.randomUUID().toString())
    val legacyId = saveLegacyDocument(familyId)

    assertThat(calendarRepository.findById(CalendarId(legacyId))).isNull()
    assertThat(calendarRepository.findByFamilyId(familyId)).isEmpty()
    assertThat(calendarRepository.findLegacyCalendars().map { it.id.value }).contains(legacyId)
  }

  @Test
  fun `migration turns legacy documents into personal calendars of the family owner and references with the same id`() {
    val ownerId = UserId(UUID.randomUUID().toString())
    val family = Family(FamilyId(UUID.randomUUID().toString()), "Schmidt", ownerId, listOf(FamilyMember(ownerId, status = FamilyMemberStatus.ACTIVE)))
    familyRepository.save(family)
    val legacyId = saveLegacyDocument(family.id)

    calendarMigration.migrateLegacyFamilyCalendars()

    val migrated = calendarRepository.findById(CalendarId(legacyId))
    assertThat(migrated).isNotNull
    assertThat(migrated!!.familyId).isEqualTo(family.id)
    val source = personalCalendarRepository.findById(migrated.personalCalendarId)
    assertThat(source?.ownerId).isEqualTo(ownerId)
    assertThat(source?.name).isEqualTo("Schule")
    assertThat(source?.color).isEqualTo("#123456")
    assertThat(source?.authCredentials?.username).isEqualTo("user")
    val password = source?.authCredentials?.password as StoredPassword.Encrypted
    assertThat(tokenEncryption.decrypt(password.ciphertext).getOrNull()).isEqualTo("secret")
    assertThat(calendarRepository.findLegacyCalendars().map { it.id.value }).doesNotContain(legacyId)
    val document = collection().find(Filters.eq("_id", legacyId)).first()
    assertThat(document?.get("icalUrl")).isNull()
    assertThat(document?.get("authCredentials")).isNull()
  }
}
