package de.chrgroth.familywall.domain.calendar

import arrow.core.flatMap
import de.chrgroth.familywall.domain.model.dashboard.DASHBOARD_MAX_DAYS
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.port.`in`.birthday.BirthdaysPort
import de.chrgroth.familywall.domain.port.`in`.calendar.AgendaPort
import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarWarmupPort
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import java.time.LocalDate
import java.time.ZoneId

/**
 * Loads agenda (which covers the load counting, same calendars and window) and birthdays for the window the dashboard asks for by default,
 * so the calendar cache holds the current data when the dashboard is opened. Failures are logged per user and never stop the run.
 */
@ApplicationScoped
class CalendarWarmupService(
  private val users: UserRepositoryPort,
  private val connections: NextcloudRepositoryPort,
  private val agenda: AgendaPort,
  private val birthdays: BirthdaysPort,
) : CalendarWarmupPort {
  override fun warmUpAll(): Int = users.findAll().filter { connections.find(it.id)?.status == NextcloudStatus.CONNECTED }.count(::warmUp)

  @Suppress("TooGenericExceptionCaught")
  private fun warmUp(user: User): Boolean {
    val username = user.username.value
    val today = LocalDate.now(ZoneId.systemDefault())
    val failure = try {
      agenda.getAgenda(username, today, today.plusDays(DASHBOARD_MAX_DAYS - 1L)).flatMap { birthdays.getBirthdays(username) }.leftOrNull()?.code
    } catch (e: Exception) {
      "${e::class.simpleName}: ${e.message}"
    }
    if (failure != null) logger.warn { "Calendar warm-up for user ${user.id.value} failed: $failure" }
    return failure == null
  }

  companion object : KLogging()
}
