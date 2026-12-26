package de.chrgroth.familywall.adapter.out.scheduler

import de.chrgroth.familywall.domain.model.scheduler.CronjobStats
import de.chrgroth.familywall.domain.port.out.scheduler.CronjobInfoPort
import io.quarkus.scheduler.Scheduled
import io.quarkus.scheduler.Scheduler
import jakarta.enterprise.context.ApplicationScoped
import kotlin.time.toKotlinInstant
import mu.KLogging
import org.eclipse.microprofile.config.ConfigProvider

@ApplicationScoped
@Suppress("Unused")
class SchedulerInfoAdapter(
  private val scheduler: Scheduler,
) : CronjobInfoPort {

  override fun getCronjobStats(): List<CronjobStats> =
    if (!scheduler.isRunning) {
      emptyList()
    } else {
      scheduler.scheduledJobs
        .mapNotNull { trigger ->
          val methodDescription = trigger.methodDescription
          if (methodDescription.isNullOrEmpty()) return@mapNotNull null
          val hashIdx = methodDescription.lastIndexOf('#')
          if (hashIdx < 0) return@mapNotNull null
          val className = methodDescription.substring(0, hashIdx)
          val methodName = methodDescription.substring(hashIdx + 1)
          try {
            val clazz = Class.forName(className)
            val method = clazz.getDeclaredMethod(methodName)
            val scheduled = method.getAnnotation(Scheduled::class.java) ?: return@mapNotNull null
            CronjobStats(
              simpleName = clazz.simpleName,
              cronSchedule = resolve(scheduled.cron).ifEmpty { "every ${resolve(scheduled.every)}" },
              nextExecution = trigger.nextFireTime?.toKotlinInstant(),
              running = scheduler.isRunning && !scheduler.isPaused(trigger.id),
            )
          } catch (e: ReflectiveOperationException) {
            logger.warn(e) { "Could not resolve cronjob metadata for trigger '${trigger.id}' (method: '$methodDescription')" }
            null
          }
        }
        .sortedBy { it.simpleName }
        .toList()
    }

  companion object : KLogging() {
    private val PROPERTY = Regex("""\$\{([^:}]+):?([^}]*)}""")

    // "${key:default}" as written in @Scheduled: show the configured value instead of the expression
    internal fun resolve(expression: String): String = PROPERTY.replace(expression) { match ->
      val (key, default) = match.groupValues[1] to match.groupValues[2]
      runCatching { ConfigProvider.getConfig().getOptionalValue(key, String::class.java).orElse(null) }.getOrNull() ?: default
    }
  }
}
