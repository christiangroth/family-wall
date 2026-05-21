package de.chrgroth.familywall.domain.model.scheduler

import kotlin.time.Instant

data class CronjobStats(
  val simpleName: String,
  val cronSchedule: String,
  val nextExecution: Instant?,
  val running: Boolean,
)
