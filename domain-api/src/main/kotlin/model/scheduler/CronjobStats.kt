package __BASE_PACKAGE__.domain.model.scheduler

import kotlin.time.Instant

data class CronjobStats(
  val simpleName: String,
  val cronSchedule: String,
  val nextExecution: Instant?,
  val running: Boolean,
)
