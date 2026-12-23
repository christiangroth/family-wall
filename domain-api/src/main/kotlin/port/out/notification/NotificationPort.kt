package de.chrgroth.familywall.domain.port.out.notification

/** Outbound port for system notifications to the operator (e.g. a chat webhook). Implementations must never throw. */
interface NotificationPort {
  fun notify(message: String)

  fun notifyStarterFailed(starterId: String)

  fun notifyScheduledJobFailed(jobId: String, reason: String)
}
