package de.chrgroth.familywall.adapter.out.scheduler

import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import io.quarkus.scheduler.FailedExecution
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes

/** Reports every scheduled job run that ended with an exception (fired by the Quarkus scheduler) as system notification. */
@ApplicationScoped
@Suppress("Unused")
class ScheduledJobFailureNotifier(
  private val notificationPort: NotificationPort,
) {

  fun onFailedExecution(@Observes event: FailedExecution) {
    val exception = event.exception
    notificationPort.notifyScheduledJobFailed(event.execution.trigger.id, exception.message ?: exception.javaClass.simpleName)
  }
}
