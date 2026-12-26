package de.chrgroth.familywall.domain.birthday

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.birthday.Birthday
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.nextcloud.CalendarRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.time.Clock
import java.time.LocalDate
import java.time.MonthDay
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/**
 * Reads the Nextcloud birthday calendars (role BIRTHDAYS, by default `contact_birthdays`). Only entries with `X-NEXTCLOUD-BC-FIELD-TYPE:BDAY` count,
 * other generated types such as anniversaries are ignored. Birthdays are never private.
 *
 * The next occurrence is derived from the month and day of the entry, so it does not matter whether the server expanded the yearly series. A birthday on
 * 29 February is celebrated on 28 February in non-leap years.
 */
@ApplicationScoped
class BirthdayService @Inject constructor(
  private val users: UserRepositoryPort,
  private val connections: NextcloudRepositoryPort,
  private val calendars: CalendarObjectsPort,
) : BirthdaysPort {
  private var clock: Clock = Clock.systemDefaultZone()

  internal constructor(users: UserRepositoryPort, connections: NextcloudRepositoryPort, calendars: CalendarObjectsPort, clock: Clock) : this(users, connections, calendars) {
    this.clock = clock
  }

  override fun getBirthdays(username: String): Either<DomainError, List<Birthday>> {
    val zone = clock.zone
    val today = LocalDate.now(clock)
    val user = users.findByUsername(Username(username)) ?: return NextcloudError.USER_NOT_FOUND.left()
    val connection = connections.find(user.id) ?: return NextcloudError.NOT_CONNECTED.left()
    val range = FetchWindow(today.atStartOfDay(zone).toInstant(), today.plusDays(DAYS_AHEAD + 1).atStartOfDay(zone).toInstant())
    val birthdays = mutableSetOf<Birthday>()
    val requests = connection.calendars.filter { it.role == CalendarRole.BIRTHDAYS }.map { FetchRequest(it.calendar.uri, CalendarObjectKind.VEVENT, range) }.distinct()
    when (val result = calendars.fetchAll(connection, requests)) {
      is Either.Left -> return result
      is Either.Right -> result.value.values.flatten().filterIsInstance<CalendarObject.Event>().mapNotNullTo(birthdays) { toBirthday(it.value, today) }
    }
    return birthdays.sortedWith(compareBy({ it.date }, { it.name })).right()
  }

  private fun toBirthday(event: FetchedICalEvent, today: LocalDate): Birthday? {
    if (event.customProperties[FIELD_TYPE] != BDAY) return null
    val eventDate = if (event.isAllDay) event.start.atZone(ZoneOffset.UTC).toLocalDate() else event.start.atZone(clock.zone).toLocalDate()
    val date = nextOccurrence(MonthDay.from(eventDate), today)
    val daysUntil = ChronoUnit.DAYS.between(today, date)
    if (daysUntil > DAYS_AHEAD) return null
    val age = event.customProperties[BIRTH_YEAR]?.trim()?.toIntOrNull()?.let { date.year - it }?.takeIf { it > 0 }
    return Birthday(cleanName(event.title), date, daysUntil.toInt(), age)
  }

  internal companion object {
    const val DAYS_AHEAD = 28L
    const val FIELD_TYPE = "X-NEXTCLOUD-BC-FIELD-TYPE"
    const val BIRTH_YEAR = "X-NEXTCLOUD-BC-YEAR"
    const val BDAY = "BDAY"
    private val LEADING_DECORATION = Regex("""^[\s\x{1F382}\x{FE0F}]+""")
    private val TRAILING_YEAR = Regex("""\s*\(\*?\s*\d{4}\)\s*$""")

    /** Month and day become a date in this or next year; 29 February falls on 28 February when the year is no leap year. */
    fun nextOccurrence(monthDay: MonthDay, today: LocalDate): LocalDate {
      val thisYear = monthDay.atYear(today.year)
      return if (thisYear.isBefore(today)) monthDay.atYear(today.year + 1) else thisYear
    }

    fun cleanName(summary: String): String = summary.replace(LEADING_DECORATION, "").replace(TRAILING_YEAR, "").trim().ifEmpty { summary.trim() }
  }
}
