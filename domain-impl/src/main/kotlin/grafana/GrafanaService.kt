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

@ApplicationScoped
class GrafanaService(
  private val users: UserRepositoryPort,
  private val repository: GrafanaRepositoryPort,
  private val client: GrafanaClientPort,
  private val encryption: TokenEncryptionPort,
) : GrafanaConnectionPort, GetSystemStatusForUserPort {
  override fun get(username: String): Either<DomainError, List<GrafanaSystem>> = connection(username) { it?.systems.orEmpty() }

  override fun connect(username: String, stackUrl: String, token: String): Either<DomainError, List<GrafanaSystem>> = withUser(username) { user ->
    val normalized = stackUrl.trim().trimEnd('/')
    val uri = runCatching { URI(normalized) }.getOrNull()
    if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank() || uri.userInfo != null || token.isBlank()) return@withUser GrafanaError.INVALID_SERVER_URL.left()
    client.discover(normalized, token).flatMap { (uid, jobs) -> encryption.encrypt(token).map { encrypted ->
      val systems = jobs.map { (job, metrics) -> GrafanaSystem(job, job, selectTemplate(metrics)) }
      repository.save(GrafanaConnection(user.id, normalized, encrypted, uid, systems))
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
    Unit.right()
  }

  override fun disconnect(username: String): Either<DomainError, Unit> = withUser(username) { user -> repository.delete(user.id); Unit.right() }

  override fun getSystemStatus(username: String): Either<DomainError, List<SystemStatusView>> = withConnection(username) { connection ->
    encryption.decrypt(connection.encryptedToken).flatMap { token ->
      connection.systems.filter { it.visible }.map { system ->
        val query = when (system.template) {
          GrafanaTemplate.HOST -> "(1 - node_filesystem_avail_bytes{job=\"${system.job}\"} / node_filesystem_size_bytes{job=\"${system.job}\"}) * 100"
          GrafanaTemplate.BACKUP -> "time() - max({job=\"${system.job}\",__name__=~\".*backup.*\"})"
          GrafanaTemplate.HYPERVISOR -> "{job=\"${system.job}\",__name__=~\"(hypervisor|pve)_.*\"}"
          else -> "rate(http_server_requests_seconds_count{job=\"${system.job}\",status=~\"5..\"}[5m])"
        }
        client.values(connection.stackUrl, connection.datasourceUid, token, query).map { values -> aggregate(system, values) }
      }.fold(Either.Right(emptyList())) { acc, item -> acc.flatMap { list -> item.map { list + it } } }
    }
  }

  fun selectTemplate(metrics: Set<String>): GrafanaTemplate = when {
    metrics.any { it.startsWith("*_backup_") || it.contains("backup", true) } -> GrafanaTemplate.BACKUP
    metrics.any { it.startsWith("traefik_") } -> GrafanaTemplate.REVERSE_PROXY
    metrics.any { it.startsWith("hypervisor_") || it.startsWith("pve_") } -> GrafanaTemplate.HYPERVISOR
    metrics.any { it.startsWith("node_") } -> GrafanaTemplate.HOST
    metrics.any { it.startsWith("http_server_") } -> GrafanaTemplate.APP
    else -> GrafanaTemplate.GENERIC
  }

  private fun aggregate(system: GrafanaSystem, values: Map<String, Double>): SystemStatusView {
    val result = values.values
    val warn = system.thresholds.warningPercent ?: if (system.template == GrafanaTemplate.HOST) 80.0 else 1.0
    val critical = system.thresholds.criticalPercent ?: if (system.template == GrafanaTemplate.HOST) 90.0 else 5.0
    val peak = result.maxOrNull()
    val status = when {
      peak == null -> SystemStatus.UNKNOWN
      peak >= critical -> SystemStatus.DOWN
      peak >= warn -> SystemStatus.WARN
      else -> SystemStatus.OK
    }
    val figure = peak?.let { "%.1f%%".format(it) } ?: "—"
    return SystemStatusView(system.name, status, figure, "Metrikstatus", if (peak == null) "Keine passenden Messwerte" else "Höchster Messwert")
  }

  private fun <T> connection(username: String, action: (GrafanaConnection?) -> T): Either<DomainError, T> = users.findByUsername(Username(username))?.let { action(repository.find(it.id)).right() } ?: GrafanaError.USER_NOT_FOUND.left()
  private fun <T> withUser(username: String, action: (de.chrgroth.familywall.domain.model.user.User) -> Either<DomainError, T>): Either<DomainError, T> = users.findByUsername(Username(username))?.let(action) ?: GrafanaError.USER_NOT_FOUND.left()
  private fun <T> withConnection(username: String, action: (GrafanaConnection) -> Either<DomainError, T>): Either<DomainError, T> = withUser(username) { user -> repository.find(user.id)?.let(action) ?: GrafanaError.NOT_CONNECTED.left() }
}
