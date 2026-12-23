package de.chrgroth.familywall.domain.port.out.notification

/** Outbound port for system notifications to the operator (e.g. a chat webhook). Implementations must never throw. */
interface NotificationPort {
  fun notify(message: String)

  fun notifyStarterFailed(starterId: String)

  fun notifyScheduledJobFailed(jobId: String, reason: String)

  /** Summary of one load history run in which filling failed for at least one user; [failures] is never empty and carries no personal data. */
  fun notifyLoadHistoryFailed(run: LoadHistoryRun, failures: List<LoadHistoryFailure>)
}

/** Which load history run a [NotificationPort.notifyLoadHistoryFailed] summary belongs to. */
enum class LoadHistoryRun {
  /** The nightly job for all connected users. */
  NIGHTLY,

  /** The one-time background fill of a user without any history. */
  BOOTSTRAP,
}

/** Failed fill of one user: the user id and a short reason (domain error code or exception type and message). */
data class LoadHistoryFailure(val userId: String, val reason: String)
