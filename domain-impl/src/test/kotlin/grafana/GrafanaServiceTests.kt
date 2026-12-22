package de.chrgroth.familywall.domain.grafana

import arrow.core.right
import de.chrgroth.familywall.domain.model.grafana.*
import de.chrgroth.familywall.domain.model.user.*
import de.chrgroth.familywall.domain.port.grafana.*
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class GrafanaServiceTests {
  private val users: UserRepositoryPort = mockk()
  private val repository: GrafanaRepositoryPort = mockk()
  private val client: GrafanaClientPort = mockk()
  private val encryption: TokenEncryptionPort = mockk()
  private val owner = User(UserId("u1"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val app = GrafanaSystem("api", "API", GrafanaTemplate.APP)
  private val connection = GrafanaConnection(owner.id, "https://grafana.example", "secret", "prom", listOf(app))
  private val service = GrafanaService(users, repository, client, encryption)

  init {
    every { users.findByUsername(owner.username) } returns owner
    every { repository.find(owner.id) } returns connection
    every { encryption.decrypt("secret") } returns "token".right()
  }

  @Test
  fun `selects the most specific discovered template`() {
    assertThat(service.selectTemplate(setOf("http_server_requests_seconds_count"))).isEqualTo(GrafanaTemplate.APP)
    assertThat(service.selectTemplate(setOf("node_filesystem_size_bytes"))).isEqualTo(GrafanaTemplate.HOST)
    assertThat(service.selectTemplate(setOf("pve_up"))).isEqualTo(GrafanaTemplate.HYPERVISOR)
    assertThat(service.selectTemplate(setOf("traefik_entrypoint_requests_total"))).isEqualTo(GrafanaTemplate.REVERSE_PROXY)
    assertThat(service.selectTemplate(setOf("password_manager_backup_last_success"))).isEqualTo(GrafanaTemplate.BACKUP)
    assertThat(service.selectTemplate(emptySet())).isEqualTo(GrafanaTemplate.GENERIC)
  }

  @Test
  fun `evaluates app availability and threshold override and caches result`() {
    every { client.values(any(), any(), any(), match { it.startsWith("up{") }) } returns mapOf("up" to 1.0).right()
    every { client.values(any(), any(), any(), match { it.contains("http_server_requests_seconds_") }) } returns mapOf("ratio" to 3.0).right()
    val configuredConnection = connection.copy(systems = listOf(app.copy(thresholds = SystemThresholds(warningPercent = 2.0, criticalPercent = 4.0))))
    every { repository.find(owner.id) } returns configuredConnection

    val first = service.getSystemStatus("alice").getOrNull()!!.single()
    service.getSystemStatus("alice")

    assertThat(first.status).isEqualTo(SystemStatus.WARN)
    assertThat(first.name).isEqualTo("API")
    verify(exactly = 3) { client.values(any(), any(), any(), any()) }
  }

  @Test
  fun `missing metrics produce unknown and do not infer down`() {
    every { client.values(any(), any(), any(), any()) } returns emptyMap<String, Double>().right()

    val status = service.getSystemStatus("alice").getOrNull()!!.single()

    assertThat(status.status).isEqualTo(SystemStatus.UNKNOWN)
    assertThat(status.keyFigure).isEqualTo("—")
  }
}
