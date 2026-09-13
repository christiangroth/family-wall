package de.chrgroth.familywall.adapter.`in`.scheduler

import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarManagementPort
import io.quarkus.runtime.annotations.RegisterForReflection
import io.quarkus.scheduler.Scheduled
import jakarta.enterprise.context.ApplicationScoped

// SchedulerInfoAdapter looks up this class and its @Scheduled method via Class.forName/getDeclaredMethod/
// getAnnotation at runtime (from Quarkus Scheduler's trigger metadata) to build the health page's cronjob stats.
// Without @RegisterForReflection, that lookup silently fails in native mode (caught as a ReflectiveOperationException
// and logged), leaving the cronjob missing from the stats entirely instead of erroring loudly (#77).
@RegisterForReflection(methods = true)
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
