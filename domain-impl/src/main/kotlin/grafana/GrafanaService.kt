package de.chrgroth.familywall.domain.grafana

import arrow.core.Either
import arrow.core.flatMap
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.*
import de.chrgroth.familywall.domain.model.grafana.*
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.grafana.*
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@ApplicationScoped
class GrafanaService(
  private val users: UserRepositoryPort,
  private val repository: GrafanaRepositoryPort,
  private val client: GrafanaClientPort,
  private val encryption: TokenEncryptionPort,
) : GrafanaConnectionPort, GetSystemStatusForUserPort {
  private val clock: Clock = Clock.systemUTC()
  private data class Cached(val expiresAt: Instant, val systems: List<SystemStatusView>)
  private val cache = ConcurrentHashMap<String, Cached>()
  override fun get(username: String): Either<DomainError, List<GrafanaSystem>> = connection(username) { it?.systems.orEmpty() }

  override fun connect(username: String, stackUrl: String, token: String): Either<DomainError, List<GrafanaSystem>> = withUser(username) { user ->
    val normalized = stackUrl.trim().trimEnd('/')
    val uri = runCatching { URI(normalized) }.getOrNull()
    if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null || token.isBlank()) return@withUser GrafanaError.INVALID_SERVER_URL.left()
    client.discover(normalized, token).flatMap { (uid, jobs) -> encryption.encrypt(token).map { encrypted ->
      val systems = jobs.map { (job, metrics) -> GrafanaSystem(job, job, selectTemplate(metrics)) }
      repository.save(GrafanaConnection(user.id, normalized, encrypted, uid, systems))
      cache.remove(username)
      systems
    } }
  }

  override fun configure(username: String, system: GrafanaSystem): Either<DomainError, Unit> = withConnection(username) { connection ->
    if (connection.systems.none { it.job == system.job }) return@withConnection GrafanaError.REMOTE_FAILURE.left()
    val thresholds = system.thresholds
    val warningPercent = thresholds.warningPercent
    val criticalPercent = thresholds.criticalPercent
    val warningHours = thresholds.warningHours
    val criticalHours = thresholds.criticalHours
    val percentagesValid = listOf(warningPercent, criticalPercent).filterNotNull().all { it in 0.0..100.0 }
    val hoursValid = listOf(warningHours, criticalHours).filterNotNull().all { it > 0.0 }
    if (!percentagesValid || !hoursValid || (warningPercent != null && criticalPercent != null && warningPercent >= criticalPercent) ||
      (warningHours != null && criticalHours != null && warningHours >= criticalHours)) return@withConnection GrafanaError.REMOTE_FAILURE.left()
    repository.save(connection.copy(systems = connection.systems.map { if (it.job == system.job) system else it }))
    cache.remove(username)
    Unit.right()
  }

  override fun disconnect(username: String): Either<DomainError, Unit> = withUser(username) { user -> repository.delete(user.id); cache.remove(username); Unit.right() }

  override fun getSystemStatus(username: String): Either<DomainError, List<SystemStatusView>> {
    cache[username]?.takeIf { clock.instant().isBefore(it.expiresAt) }?.let { return it.systems.right() }
    return withConnection(username) { connection ->
    encryption.decrypt(connection.encryptedToken).flatMap { token ->
      connection.systems.filter { it.visible }.fold(Either.Right(emptyList<SystemStatusView>()) as Either<DomainError, List<SystemStatusView>>) { acc, system ->
        acc.flatMap { list -> evaluate(connection, token, system).map { list + it } }
      }.map { result -> cache[username] = Cached(clock.instant().plus(Duration.ofMinutes(1)), result); result }
    }
  }
  }

  fun selectTemplate(metrics: Set<String>): GrafanaTemplate = when {
    metrics.any { it.contains("backup", true) } -> GrafanaTemplate.BACKUP
    metrics.any { it.startsWith("traefik_") } -> GrafanaTemplate.REVERSE_PROXY
    metrics.any { it.startsWith("hypervisor_") || it.startsWith("pve_") } -> GrafanaTemplate.HYPERVISOR
    metrics.any { it.startsWith("node_") } -> GrafanaTemplate.HOST
    metrics.any { it.startsWith("http_server_") } -> GrafanaTemplate.APP
    else -> GrafanaTemplate.GENERIC
  }

  private fun evaluate(connection: GrafanaConnection, token: String, system: GrafanaSystem): Either<DomainError, SystemStatusView> {
    val job = system.job.replace("\\", "\\\\").replace("\"", "\\\"")
    fun values(query: String) = client.values(connection.stackUrl, connection.datasourceUid, token, query.replace("$JOB", job))
    fun first(query: String) = values(query).map { it.values.firstOrNull() }
    return when (system.template) {
      GrafanaTemplate.APP -> first("up{job=\"$JOB\"}").flatMap { up ->
        first("100 * sum(rate(http_server_requests_seconds_count{job=\"$JOB\",status=~\"5..\"}[5m])) / sum(rate(http_server_requests_seconds_count{job=\"$JOB\"}[5m]))").flatMap { ratio ->
          first("histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{job=\"$JOB\"}[5m])))").map { p95 ->
            when {
              up == 0.0 -> view(system, SystemStatus.DOWN, "0%", "Verfügbarkeit", "up meldet nicht erreichbar")
              ratio == null && up == null -> unknown(system)
              ratio != null && ratio > (system.thresholds.criticalPercent ?: 5.0) -> view(system, SystemStatus.DOWN, p95?.let { "%.3f s".format(Locale.ROOT, it) } ?: "—", "p95-Latenz", "5xx %.1f%%".format(Locale.ROOT, ratio))
              ratio != null && ratio > (system.thresholds.warningPercent ?: 1.0) -> view(system, SystemStatus.WARN, p95?.let { "%.3f s".format(Locale.ROOT, it) } ?: "—", "p95-Latenz", "5xx %.1f%%".format(Locale.ROOT, ratio))
              else -> view(system, SystemStatus.OK, p95?.let { "%.3f s".format(Locale.ROOT, it) } ?: "100%", if (p95 == null) "Verfügbarkeit" else "p95-Latenz", "HTTP-Status unauffällig")
            }
          }
        }
      }
      GrafanaTemplate.HOST -> first("100 * (1 - min(node_filesystem_avail_bytes{job=\"$JOB\",mountpoint=\"/\"} / node_filesystem_size_bytes{job=\"$JOB\",mountpoint=\"/\"}))").flatMap { disk -> first("100 * (1 - node_memory_MemAvailable_bytes{job=\"$JOB\"} / node_memory_MemTotal_bytes{job=\"$JOB\"})").map { ram ->
        if (disk == null && ram == null) unknown(system) else {
          val states = listOfNotNull(disk?.let { percentStatus(system, it, 80.0, 90.0) }, ram?.let { percentStatus(system, it, 90.0, 95.0) })
          view(system, states.maxBy { it.ordinal }, disk?.let { "%.1f%%".format(Locale.ROOT, it) } ?: "—", "Festplatte", ram?.let { "RAM %.1f%%".format(Locale.ROOT, it) } ?: "RAM nicht verfügbar")
        }
      } }
      GrafanaTemplate.REVERSE_PROXY -> first("sum(rate(traefik_entrypoint_requests_total{job=\"$JOB\"}[1m])) * 60").flatMap { rpm -> first("100 * sum(rate(traefik_entrypoint_requests_total{job=\"$JOB\",code=~\"5..\"}[5m])) / sum(rate(traefik_entrypoint_requests_total{job=\"$JOB\"}[5m]))").map { ratio ->
        if (rpm == null || ratio == null) unknown(system) else view(system, percentStatus(system, ratio, 1.0, 5.0), "%.1f/min".format(Locale.ROOT, rpm), "Anfragen/min", "5xx %.1f%%".format(Locale.ROOT, ratio))
      } }
      GrafanaTemplate.HYPERVISOR -> first("sum((hypervisor_guest_state{job=\"$JOB\"} == 1) or (pve_up{job=\"$JOB\"} == 1))").flatMap { online -> first("count({job=\"$JOB\",__name__=~\"(hypervisor|pve)_.*\"})").map { total ->
        if (online == null || total == null || total == 0.0) unknown(system) else view(system, if (online < total) SystemStatus.DOWN else SystemStatus.OK, "${online.toInt()} / ${total.toInt()} online", "Gäste", "")
      } }
      GrafanaTemplate.BACKUP -> first("time() - max({job=\"$JOB\",__name__=~\".*backup.*(success|timestamp|time).*\"})").map { seconds ->
        if (seconds == null) unknown(system) else { val hours = seconds / 3600.0; val warn = system.thresholds.warningHours ?: 26.0; val critical = system.thresholds.criticalHours ?: 48.0
          view(system, when { hours > critical -> SystemStatus.DOWN; hours > warn -> SystemStatus.WARN; else -> SystemStatus.OK }, "vor %.1f Std.".format(Locale.ROOT, hours), "Letzter Lauf", "Backup-Alter") }
      }
      GrafanaTemplate.GENERIC -> Either.Right(unknown(system))
    }
  }

  private fun percentStatus(system: GrafanaSystem, value: Double, warnDefault: Double, criticalDefault: Double) = when {
    value > (system.thresholds.criticalPercent ?: criticalDefault) -> SystemStatus.DOWN
    value > (system.thresholds.warningPercent ?: warnDefault) -> SystemStatus.WARN
    else -> SystemStatus.OK
  }
  private fun unknown(system: GrafanaSystem) = view(system, SystemStatus.UNKNOWN, "—", "Status", "Keine passenden Messwerte")
  private fun view(system: GrafanaSystem, status: SystemStatus, figure: String, label: String, detail: String) = SystemStatusView(system.name, status, figure, label, detail)
  private companion object { const val JOB = "{JOB}" }

  private fun <T> connection(username: String, action: (GrafanaConnection?) -> T): Either<DomainError, T> = users.findByUsername(Username(username))?.let { action(repository.find(it.id)).right() } ?: GrafanaError.USER_NOT_FOUND.left()
  private fun <T> withUser(username: String, action: (de.chrgroth.familywall.domain.model.user.User) -> Either<DomainError, T>): Either<DomainError, T> = users.findByUsername(Username(username))?.let(action) ?: GrafanaError.USER_NOT_FOUND.left()
  private fun <T> withConnection(username: String, action: (GrafanaConnection) -> Either<DomainError, T>): Either<DomainError, T> = withUser(username) { user -> repository.find(user.id)?.let(action) ?: GrafanaError.NOT_CONNECTED.left() }
}
