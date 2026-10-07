package de.chrgroth.familywall.domain.calendar

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.CalendarVisibilityMode
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendarOverview
import de.chrgroth.familywall.domain.model.event.FamilyDeleted
import de.chrgroth.familywall.domain.model.event.FamilyMemberRemoved
import de.chrgroth.familywall.domain.model.event.PersonalCalendarChanged
import de.chrgroth.familywall.domain.model.event.PersonalCalendarDeleted
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.personal.PersonalCalendar
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarKind
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.personal.CalendarCredentialEncryption
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarInput
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarManagementPort
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.CalendarRefreshPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.personal.PersonalCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import mu.KLogging
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@ApplicationScoped
@Suppress("Unused", "TooManyFunctions")
class CalendarManagementService(
  private val calendarRepository: FamilyCalendarRepositoryPort,
  private val personalCalendarRepository: PersonalCalendarRepositoryPort,
  private val eventRepository: CalendarEventRepositoryPort,
  private val familyRepository: FamilyRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val icalFetch: ICalFetchPort,
  private val calendarRefresh: CalendarRefreshPort,
  private val credentialEncryption: CalendarCredentialEncryption,
) : CalendarManagementPort {

  override fun listCalendars(familyId: String, username: String): Either<DomainError, List<FamilyCalendarOverview>> {
    val (family, _) = requireActiveMember(familyId, username).getOrElse { return it.left() }
    return calendarRepository.findByFamilyId(family.id).mapNotNull { calendar ->
      val source = personalCalendarRepository.findById(calendar.personalCalendarId) ?: return@mapNotNull null
      FamilyCalendarOverview(calendar = calendar, name = source.name, ownerId = source.ownerId, color = calendar.color ?: source.color)
    }.sortedBy { it.name.lowercase() }.right()
  }

  override fun listLinkableCalendars(familyId: String, username: String): Either<DomainError, List<PersonalCalendar>> {
    val (family, user) = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val linkedIds = calendarRepository.findByFamilyId(family.id).map { it.personalCalendarId }.toSet()
    return personalCalendarRepository.findByOwnerId(user.id)
      .filter { it.kind == PersonalCalendarKind.EVENTS && it.id !in linkedIds }
      .sortedBy { it.name.lowercase() }
      .right()
  }

  override fun addCalendar(familyId: String, username: String, input: CalendarInput): Either<DomainError, FamilyCalendar> {
    val (family, user) = requireActiveMember(familyId, username).getOrElse { return it.left() }
    validateInput(input)?.let { return it.left() }
    val source = input.personalCalendarId?.let { personalCalendarRepository.findById(PersonalCalendarId(it)) }
      ?.takeIf { it.ownerId == user.id && it.kind == PersonalCalendarKind.EVENTS }
      ?: return CalendarError.PERSONAL_CALENDAR_NOT_FOUND.left()
    if (calendarRepository.findByFamilyId(family.id).any { it.personalCalendarId == source.id }) {
      return CalendarError.ALREADY_LINKED.left()
    }

    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = family.id,
      personalCalendarId = source.id,
      color = input.color?.takeIf { it.isNotBlank() },
      visibilityFilters = input.visibilityFilters,
      filterRules = input.filterRules,
    )
    calendarRepository.save(calendar)
    logger.info { "Calendar linked: personal calendar ${source.id.value} to family $familyId by $username" }
    pollPersonalCalendarBestEffort(source.id)
    return calendar.right()
  }

  override fun updateCalendar(familyId: String, username: String, calendarId: String, input: CalendarInput): Either<DomainError, FamilyCalendar> {
    val (family, _) = requireActiveMember(familyId, username).getOrElse { return it.left() }
    validateInput(input)?.let { return it.left() }
    val existing = findFamilyCalendar(family, calendarId) ?: return CalendarError.CALENDAR_NOT_FOUND.left()

    val updated = existing.copy(
      color = input.color?.takeIf { it.isNotBlank() },
      visibilityFilters = input.visibilityFilters,
      filterRules = input.filterRules,
    )
    calendarRepository.save(updated)
    logger.info { "Calendar updated: ${updated.id.value} in family $familyId by $username" }
    pollPersonalCalendarBestEffort(updated.personalCalendarId)
    return updated.right()
  }

  override fun deleteCalendar(familyId: String, username: String, calendarId: String): Either<DomainError, Unit> {
    val (family, user) = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val existing = findFamilyCalendar(family, calendarId) ?: return CalendarError.CALENDAR_NOT_FOUND.left()
    val source = personalCalendarRepository.findById(existing.personalCalendarId)
    if (source != null && source.ownerId != user.id) {
      logger.warn { "Delete calendar denied: $username does not own the personal calendar behind ${existing.id.value}" }
      return CalendarError.NOT_SOURCE_OWNER.left()
    }

    removeFamilyCalendar(existing)
    logger.info { "Calendar unlinked: $calendarId from family $familyId by $username" }
    return Unit.right()
  }

  override fun getEvents(familyId: String, username: String, memberOnly: Boolean): Either<DomainError, List<CalendarEvent>> {
    val (family, user) = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val events = eventRepository.findByFamilyId(family.id)
    return if (memberOnly) events.filter { user.id in it.assignedMemberIds }.right() else events.right()
  }

  override fun pollPersonalCalendar(personalCalendarId: String): Either<DomainError, Unit> {
    val source = personalCalendarRepository.findById(PersonalCalendarId(personalCalendarId)) ?: return CalendarError.PERSONAL_CALENDAR_NOT_FOUND.left()
    val references = calendarRepository.findByPersonalCalendarId(source.id)
    if (references.isEmpty() || source.kind != PersonalCalendarKind.EVENTS) {
      return Unit.right()
    }

    val fetched = credentialEncryption.decryptOptional(source.authCredentials)
      .flatMap { credentials -> icalFetch.fetch(source.icalUrl, credentials?.username, credentials?.password) }
      .getOrElse { error ->
        logger.warn { "Polling personal calendar ${source.id.value} failed: ${error.code}" }
        return error.left()
      }

    references.forEach { calendar ->
      val events = fetched.filter { isVisible(it.title, calendar) }.map { it.toCalendarEvent(calendar) }
      eventRepository.replaceEventsForCalendar(calendar.id, events)
      calendarRefresh.notifyEventsChanged(calendar.familyId)
    }
    eventRepository.deleteEventsEndingBefore(Instant.now().minus(EVENT_RETENTION_DAYS, ChronoUnit.DAYS))
    logger.info { "Personal calendar polled: ${source.id.value} (${fetched.size} events for ${references.size} families)" }
    return Unit.right()
  }

  override fun pollAllCalendars() {
    calendarRepository.findAll().map { it.personalCalendarId }.distinct().forEach { pollPersonalCalendarBestEffort(it) }
  }

  // -- domain event observers -------------------------------------------------

  fun onPersonalCalendarChanged(@Observes event: PersonalCalendarChanged) {
    pollPersonalCalendarBestEffort(event.personalCalendarId)
  }

  fun onPersonalCalendarDeleted(@Observes event: PersonalCalendarDeleted) {
    calendarRepository.findByPersonalCalendarId(event.personalCalendarId).forEach { removeFamilyCalendar(it) }
  }

  fun onFamilyMemberRemoved(@Observes event: FamilyMemberRemoved) {
    calendarRepository.findByFamilyId(event.familyId)
      .filter { calendar -> personalCalendarRepository.findById(calendar.personalCalendarId)?.ownerId == event.userId }
      .forEach { removeFamilyCalendar(it) }
  }

  fun onFamilyDeleted(@Observes event: FamilyDeleted) {
    calendarRepository.findByFamilyId(event.familyId).forEach { removeFamilyCalendar(it) }
  }

  // -- helpers ------------------------------------------------------------------

  private fun removeFamilyCalendar(calendar: FamilyCalendar) {
    calendarRepository.delete(calendar.id)
    eventRepository.deleteByCalendarId(calendar.id)
    calendarRefresh.notifyEventsChanged(calendar.familyId)
    logger.info { "Family calendar removed: ${calendar.id.value} from family ${calendar.familyId.value}" }
  }

  private fun pollPersonalCalendarBestEffort(personalCalendarId: PersonalCalendarId) {
    pollPersonalCalendar(personalCalendarId.value).onLeft { error ->
      logger.warn { "Best-effort poll failed for personal calendar ${personalCalendarId.value}: ${error.code}" }
    }
  }

  private fun FetchedICalEvent.toCalendarEvent(calendar: FamilyCalendar) = CalendarEvent(
    id = CalendarEventId(UUID.randomUUID().toString()),
    calendarId = calendar.id,
    familyId = calendar.familyId,
    title = title,
    start = start,
    end = end,
    assignedMemberIds = calendar.filterRules.filter { matches(it.pattern, title) }.map { it.memberId },
  )

  // Without include filters everything is visible; exclude filters always win.
  private fun isVisible(title: String, calendar: FamilyCalendar): Boolean {
    val includes = calendar.visibilityFilters.filter { it.mode == CalendarVisibilityMode.INCLUDE }
    val excludes = calendar.visibilityFilters.filter { it.mode == CalendarVisibilityMode.EXCLUDE }
    val isIncluded = includes.isEmpty() || includes.any { matches(it.pattern, title) }
    return isIncluded && excludes.none { matches(it.pattern, title) }
  }

  private fun matches(pattern: String, title: String): Boolean = try {
    Regex(pattern).containsMatchIn(title)
  } catch (e: java.util.regex.PatternSyntaxException) {
    logger.warn(e) { "Invalid calendar pattern '$pattern'" }
    false
  }

  private fun validateInput(input: CalendarInput): DomainError? {
    val color = input.color
    if (!color.isNullOrBlank() && !HEX_COLOR.matches(color)) {
      return CalendarError.INVALID_COLOR
    }
    val patterns = input.visibilityFilters.map { it.pattern } + input.filterRules.map { it.pattern }
    if (patterns.any { !isValidPattern(it) }) {
      return CalendarError.INVALID_PATTERN
    }
    return null
  }

  private fun isValidPattern(pattern: String): Boolean = pattern.isNotBlank() && runCatching { Regex(pattern) }.isSuccess

  private fun findFamilyCalendar(family: Family, calendarId: String): FamilyCalendar? =
    calendarRepository.findById(CalendarId(calendarId))?.takeIf { it.familyId == family.id }

  private fun requireActiveMember(familyId: String, username: String): Either<DomainError, Pair<Family, User>> {
    val user = userRepository.findByUsername(Username(username)) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.members.none { it.userId == user.id && it.status == FamilyMemberStatus.ACTIVE }) {
      logger.warn { "Calendar operation denied: $username is not an active member of family $familyId" }
      return CalendarError.NOT_MEMBER.left()
    }
    return (family to user).right()
  }

  companion object : KLogging() {
    private const val EVENT_RETENTION_DAYS = 14L
    private val HEX_COLOR = Regex("^#[0-9a-fA-F]{6}$")
  }
}
