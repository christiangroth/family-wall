package de.chrgroth.familywall.application.quarkus.health

import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.quarkus.starters.domain.Starter
import de.chrgroth.quarkus.starters.domain.port.`in`.ExecutionPort
import de.chrgroth.quarkus.starters.domain.port.`in`.ExecutionStatus
import io.quarkus.runtime.StartupEvent
import jakarta.annotation.Priority
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes
import jakarta.enterprise.inject.Instance

/** After all starters ran on startup, reports each starter whose last execution failed as system notification. */
@ApplicationScoped
@Suppress("Unused")
class FailedStartersNotifier(
  private val starters: Instance<Starter>,
  private val executions: ExecutionPort,
  private val notificationPort: NotificationPort,
) {

  // Observers with a higher priority value run later; the starters themselves run in a default-priority startup observer.
  fun onStartup(@Observes @Priority(AFTER_STARTERS) event: StartupEvent) {
    notifyFailedStarters()
  }

  internal fun notifyFailedStarters() {
    starters.map { it.id }
      .filter { executions.lastStatus(it) == ExecutionStatus.FAILED }
      .forEach(notificationPort::notifyStarterFailed)
  }

  companion object {
    private const val AFTER_STARTERS = 10_000
  }
}
