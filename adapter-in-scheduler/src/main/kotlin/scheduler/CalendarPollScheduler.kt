package de.chrgroth.familywall.adapter.`in`.scheduler

import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarManagementPort
import io.quarkus.scheduler.Scheduled
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
@Suppress("Unused")
class CalendarPollScheduler(
  private val calendarManagement: CalendarManagementPort,
) {

  @Scheduled(cron = "0 */15 * * * ?")
  fun pollAllCalendars() {
    calendarManagement.pollAllCalendars()
  }
}
