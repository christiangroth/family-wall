package de.chrgroth.familywall.adapter.out.scheduler

import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarWarmupPort
import io.quarkus.scheduler.Scheduled
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging

/** Every few minutes: loads the dashboard calendars of all users with a connected Nextcloud, so the first dashboard call finds a warm cache. */
@ApplicationScoped
class CalendarWarmupJob(private val warmup: CalendarWarmupPort) {

  @Scheduled(
    identity = "calendar-warmup",
    every = "\${family-wall.nextcloud.warmup-every:5m}",
    delayed = "1m",
    concurrentExecution = Scheduled.ConcurrentExecution.SKIP,
  )
  fun warmUpCalendars() {
    val warmed = warmup.warmUpAll()
    logger.debug { "Calendar warm-up: loaded $warmed user(s)." }
  }

  companion object : KLogging()
}
