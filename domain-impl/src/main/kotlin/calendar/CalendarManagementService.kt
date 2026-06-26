package de.chrgroth.familywall.domain.calendar

import arrow.core.Either
import arrow.core.getOrElse
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.CalendarError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.FamilyError
import de.chrgroth.familywall.domain.model.calendar.CalendarAuthCredentials
import de.chrgroth.familywall.domain.model.calendar.CalendarConnectionTestResult
import de.chrgroth.familywall.domain.model.calendar.CalendarEvent
import de.chrgroth.familywall.domain.model.calendar.CalendarEventId
import de.chrgroth.familywall.domain.model.calendar.CalendarId
import de.chrgroth.familywall.domain.model.calendar.FamilyCalendar
import de.chrgroth.familywall.domain.model.family.Family
import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.family.FamilyMemberStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarInput
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarManagementPort
import de.chrgroth.familywall.domain.port.out.calendar.CalendarEventRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.CalendarRefreshPort
import de.chrgroth.familywall.domain.port.out.calendar.FamilyCalendarRepositoryPort
import de.chrgroth.familywall.domain.port.out.calendar.ICalFetchPort
import de.chrgroth.familywall.domain.port.out.family.FamilyRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@ApplicationScoped
@Suppress("Unused", "TooManyFunctions")
class CalendarManagementService(
  private val calendarRepository: FamilyCalendarRepositoryPort,
  private val eventRepository: CalendarEventRepositoryPort,
  private val familyRepository: FamilyRepositoryPort,
  private val userRepository: UserRepositoryPort,
  private val icalFetch: ICalFetchPort,
  private val calendarRefresh: CalendarRefreshPort,
) : CalendarManagementPort {

  override fun listCalendars(familyId: String, username: String): Either<DomainError, List<FamilyCalendar>> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    return calendarRepository.findByFamilyId(family.id).right()
  }

  override fun addCalendar(familyId: String, username: String, input: CalendarInput): Either<DomainError, FamilyCalendar> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val normalizedUrl = normalizeIcalUrl(input.icalUrl.trim())
    validateInput(input, normalizedUrl)?.let { return it.left() }

    val calendar = FamilyCalendar(
      id = CalendarId(UUID.randomUUID().toString()),
      familyId = family.id,
      name = input.name.trim(),
      icalUrl = normalizedUrl,
      color = input.color,
      authCredentials = input.toAuthCredentials(),
      filterRules = input.filterRules,
    )
    calendarRepository.save(calendar)
    logger.info { "Calendar created: ${calendar.name} for family $familyId by $username" }
    pollCalendarBestEffort(calendar.id)
    return calendar.right()
  }

  override fun updateCalendar(familyId: String, username: String, calendarId: String, input: CalendarInput): Either<DomainError, FamilyCalendar> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val normalizedUrl = normalizeIcalUrl(input.icalUrl.trim())
    validateInput(input, normalizedUrl)?.let { return it.left() }
    val existing = calendarRepository.findById(CalendarId(calendarId)) ?: return CalendarError.CALENDAR_NOT_FOUND.left()
    if (existing.familyId != family.id) {
      logger.warn { "Update calendar failed: calendar $calendarId does not belong to family $familyId" }
      return CalendarError.CALENDAR_NOT_FOUND.left()
    }

    val updated = existing.copy(
      name = input.name.trim(),
      icalUrl = normalizedUrl,
      color = input.color,
      authCredentials = input.toAuthCredentials(),
      filterRules = input.filterRules,
    )
    calendarRepository.save(updated)
    logger.info { "Calendar updated: ${updated.name} for family $familyId by $username" }
    pollCalendarBestEffort(updated.id)
    return updated.right()
  }

  override fun deleteCalendar(familyId: String, username: String, calendarId: String): Either<DomainError, Unit> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val existing = calendarRepository.findById(CalendarId(calendarId)) ?: return CalendarError.CALENDAR_NOT_FOUND.left()
    if (existing.familyId != family.id) {
      logger.warn { "Delete calendar failed: calendar $calendarId does not belong to family $familyId" }
      return CalendarError.CALENDAR_NOT_FOUND.left()
    }

    calendarRepository.delete(existing.id)
    eventRepository.deleteByCalendarId(existing.id)
    logger.info { "Calendar deleted: $calendarId from family $familyId by $username" }
    calendarRefresh.notifyEventsChanged(existing.familyId)
    return Unit.right()
  }

  override fun getEvents(familyId: String, username: String, memberOnly: Boolean): Either<DomainError, List<CalendarEvent>> {
    val family = requireActiveMember(familyId, username).getOrElse { return it.left() }
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val events = eventRepository.findByFamilyId(family.id)
    return if (memberOnly) events.filter { user.id in it.assignedMemberIds }.right() else events.right()
  }

  override fun pollCalendar(calendarId: String): Either<DomainError, Unit> {
    val calendar = calendarRepository.findById(CalendarId(calendarId)) ?: return CalendarError.CALENDAR_NOT_FOUND.left()
    val fetched = icalFetch.fetch(calendar.icalUrl, calendar.authCredentials?.username, calendar.authCredentials?.password)
      .getOrElse { error ->
        logger.warn { "Polling calendar ${calendar.id.value} failed: ${error.code}" }
        return error.left()
      }

    val events = fetched.map { event ->
      CalendarEvent(
        id = CalendarEventId(UUID.randomUUID().toString()),
        calendarId = calendar.id,
        familyId = calendar.familyId,
        title = event.title,
        start = event.start,
        end = event.end,
        assignedMemberIds = matchingMembers(event.title, calendar),
      )
    }
    eventRepository.replaceEventsForCalendar(calendar.id, events)
    eventRepository.deleteEventsEndingBefore(Instant.now().minus(EVENT_RETENTION_DAYS, ChronoUnit.DAYS))
    logger.info { "Calendar polled: ${calendar.id.value} (${events.size} events)" }
    calendarRefresh.notifyEventsChanged(calendar.familyId)
    return Unit.right()
  }

  override fun pollAllCalendars() {
    val calendars = calendarRepository.findAll()
    calendars.forEach { calendar -> pollCalendarBestEffort(calendar.id) }
  }

  override fun testConnection(familyId: String, username: String, icalUrl: String): Either<DomainError, CalendarConnectionTestResult> {
    requireActiveMember(familyId, username).getOrElse { return it.left() }
    val normalizedUrl = normalizeIcalUrl(icalUrl.trim())
    if (normalizedUrl.isBlank()) {
      return CalendarError.BLANK_INPUT.left()
    }
    if (!normalizedUrl.startsWith("http://") && !normalizedUrl.startsWith("https://")) {
      return CalendarError.INVALID_URL.left()
    }

    val fetched = icalFetch.fetch(normalizedUrl, null, null).getOrElse { error ->
      logger.warn { "Testing calendar connection failed for $normalizedUrl: ${error.code}" }
      return error.left()
    }

    val now = Instant.now()
    val upcomingWindowEnd = now.plus(UPCOMING_WINDOW_DAYS, ChronoUnit.DAYS)
    return CalendarConnectionTestResult(
      totalEventCount = fetched.size,
      upcomingEventCount = fetched.count { it.end.isAfter(now) && it.start.isBefore(upcomingWindowEnd) },
      recurringEventCount = fetched.count { it.hasRecurrenceRule },
      sampleTitles = fetched.sortedBy { it.start }.take(SAMPLE_TITLE_LIMIT).map { it.title },
    ).right()
  }

  private fun pollCalendarBestEffort(calendarId: CalendarId) {
    pollCalendar(calendarId.value).onLeft { error ->
      logger.warn { "Best-effort calendar poll failed for ${calendarId.value}: ${error.code}" }
    }
  }

  private fun matchingMembers(title: String, calendar: FamilyCalendar) =
    calendar.filterRules.mapNotNull { rule ->
      val matches = try {
        Regex(rule.pattern).containsMatchIn(title)
      } catch (e: java.util.regex.PatternSyntaxException) {
        logger.warn(e) { "Invalid filter rule pattern '${rule.pattern}' on calendar ${calendar.id.value}" }
        false
      }
      rule.memberId.takeIf { matches }
    }

  private fun validateInput(input: CalendarInput, normalizedUrl: String): DomainError? {
    if (input.name.isBlank() || normalizedUrl.isBlank()) {
      return CalendarError.BLANK_INPUT
    }
    if (!normalizedUrl.startsWith("http://") && !normalizedUrl.startsWith("https://")) {
      return CalendarError.INVALID_URL
    }
    return null
  }

  // webcal:// is a client convention (Google/Apple secret feed links); the feed itself is always served over HTTPS
  private fun normalizeIcalUrl(url: String): String =
    if (url.startsWith(WEBCAL_SCHEME, ignoreCase = true)) "https://" + url.substring(WEBCAL_SCHEME.length) else url

  private fun CalendarInput.toAuthCredentials(): CalendarAuthCredentials? {
    val authUser = authUsername?.trim().orEmpty()
    val authPass = authPassword.orEmpty()
    return if (authUser.isNotBlank()) CalendarAuthCredentials(authUser, authPass) else null
  }

  private fun requireActiveMember(familyId: String, username: String): Either<DomainError, Family> {
    val user = findUser(username) ?: return FamilyError.USER_NOT_FOUND.left()
    val family = familyRepository.findById(FamilyId(familyId)) ?: return FamilyError.FAMILY_NOT_FOUND.left()
    if (family.members.none { it.userId == user.id && it.status == FamilyMemberStatus.ACTIVE }) {
      logger.warn { "Calendar operation denied: $username is not an active member of family $familyId" }
      return CalendarError.NOT_MEMBER.left()
    }
    return family.right()
  }

  private fun findUser(username: String): User? = userRepository.findByUsername(Username(username))

  companion object : KLogging() {
    private const val EVENT_RETENTION_DAYS = 14L
    private const val UPCOMING_WINDOW_DAYS = 7L
    private const val SAMPLE_TITLE_LIMIT = 5
    private const val WEBCAL_SCHEME = "webcal://"
  }
}
