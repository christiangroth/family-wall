package de.chrgroth.familywall.adapter.out.scheduler

import de.chrgroth.familywall.domain.port.`in`.load.LoadHistoryPort
import de.chrgroth.familywall.domain.port.out.load.LoadHistoryTriggerPort
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Provider
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import mu.KLogging

/**
 * Fills the load history of a user on a background thread: fetching eight weeks from CalDAV takes several seconds, so the dashboard never
 * waits for it. Runs at most once at a time per user and at most every [RETRY_AFTER], so a failing Nextcloud is not hammered on every reload.
 */
@ApplicationScoped
class LoadHistoryTriggerAdapter(private val history: Provider<LoadHistoryPort>) : LoadHistoryTriggerPort {
  private val clock: Clock = Clock.systemUTC()
  private val lastRequest = ConcurrentHashMap<String, Instant>()
  private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "load-history").apply { isDaemon = true } }

  override fun requestFill(username: String) {
    val now = Instant.now(clock)
    var accepted = false
    lastRequest.compute(username) { _, last -> if (last == null || last.plus(RETRY_AFTER).isBefore(now)) now.also { accepted = true } else last }
    if (!accepted) return
    executor.execute {
      runCatching { history.get().fillHistory(username) }
        .onSuccess { result -> result.fold({ logger.warn { "Filling the load history failed: ${it.code}" } }, { logger.info { "Load history filled with $it day(s)." } }) }
        .onFailure { logger.warn(it) { "Filling the load history failed." } }
    }
  }

  @PreDestroy
  fun shutdown() {
    executor.shutdownNow()
  }

  companion object : KLogging() {
    private val RETRY_AFTER: Duration = Duration.ofMinutes(15)
  }
}
