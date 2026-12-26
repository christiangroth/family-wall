package de.chrgroth.familywall.adapter.out.scheduler

import de.chrgroth.familywall.domain.port.`in`.load.LoadHistoryPort
import io.quarkus.runtime.annotations.RegisterForReflection
import io.quarkus.scheduler.Scheduled
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging

/** Nightly: stores the load of the past day (and any missing day of the history window) for every user with a connected Nextcloud. */
@ApplicationScoped
// the health page reads the @Scheduled metadata by reflection (SchedulerInfoAdapter), also in the native image
@RegisterForReflection(methods = true)
class LoadHistoryJob(private val history: LoadHistoryPort) {

  @Scheduled(identity = "load-history", cron = "\${family-wall.load.history-cron:0 30 2 * * ?}", concurrentExecution = Scheduled.ConcurrentExecution.SKIP)
  fun fillLoadHistory() {
    val stored = history.fillHistoryForAll()
    logger.info { "Load history: stored $stored day(s)." }
  }

  companion object : KLogging()
}
