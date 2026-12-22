package de.chrgroth.familywall.adapter.`in`.web

import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Timer
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging
import org.eclipse.microprofile.config.inject.ConfigProperty
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface ResponseTimingDetails {
  fun <T> detail(name: String, block: () -> T): T
}

@ApplicationScoped
@Suppress("Unused")
class HttpResponseMetrics(
  private val meterRegistry: MeterRegistry,
  @param:ConfigProperty(name = "app.web.slow-response-threshold-ms")
  private val slowResponseThresholdMs: Long,
) {

  private val timers = ConcurrentHashMap<String, Timer>()
  private val slowResponseCounters = ConcurrentHashMap<String, Counter>()

  fun <T> timed(operation: String, block: (ResponseTimingDetails) -> T): T {
    val details = Details()
    val startMs = System.currentTimeMillis()
    val result = block(details)
    val durationMs = System.currentTimeMillis() - startMs
    recordMetrics(operation, durationMs, details)
    return result
  }

  private fun recordMetrics(operation: String, durationMs: Long, details: Details) {
    timers.getOrPut(operation) {
      Timer.builder("http.response")
        .tag("operation", operation)
        .register(meterRegistry)
    }.record(durationMs, TimeUnit.MILLISECONDS)

    if (durationMs >= slowResponseThresholdMs) {
      val detailsSuffix = if (details.entries.isNotEmpty()) {
        " details=[${details.entries.joinToString(", ") { "${it.first}=${it.second}ms" }}]"
      } else {
        ""
      }
      logger.warn { "Slow HTTP response detected: operation=$operation duration=${durationMs}ms threshold=${slowResponseThresholdMs}ms$detailsSuffix" }

      slowResponseCounters.getOrPut(operation) {
        meterRegistry.counter("http.response.slow", "operation", operation)
      }.increment()
    }
  }

  private class Details : ResponseTimingDetails {
    val entries = mutableListOf<Pair<String, Long>>()

    override fun <T> detail(name: String, block: () -> T): T {
      val startMs = System.currentTimeMillis()
      val result = block()
      val durationMs = System.currentTimeMillis() - startMs
      entries.add(name to durationMs)
      return result
    }
  }

  companion object : KLogging()
}
