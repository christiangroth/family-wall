package de.chrgroth.familywall.adapter.out.mongodb

import de.chrgroth.familywall.domain.model.device.DashboardWidget
import de.chrgroth.familywall.domain.model.device.DeviceToken
import de.chrgroth.familywall.domain.model.device.ViewPreset
import de.chrgroth.familywall.domain.model.device.ViewPresetId
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.port.device.DeviceTokenRepositoryPort
import de.chrgroth.familywall.domain.port.device.ViewPresetRepositoryPort
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@QuarkusTest
class DeviceTokenRepositoryTests {
  @Inject
  lateinit var tokens: DeviceTokenRepositoryPort

  @Inject
  lateinit var presets: ViewPresetRepositoryPort

  @Test
  fun `device tokens are found by hash, listed per owner, touched and deleted only by their owner`() {
    val owner = UserId(UUID.randomUUID().toString())
    val other = UserId(UUID.randomUUID().toString())
    val now = Instant.now().truncatedTo(ChronoUnit.MILLIS)
    val token = DeviceToken(UUID.randomUUID().toString(), owner, "Wand", "hash-${UUID.randomUUID()}", now, null)
    tokens.save(token)

    assertThat(tokens.findByHash(token.tokenHash)).isEqualTo(token)
    assertThat(tokens.findByHash("unknown")).isNull()
    assertThat(tokens.findByOwner(owner)).containsExactly(token)
    assertThat(tokens.findByOwner(other)).isEmpty()

    tokens.updateLastUsed(token.id, now.plusSeconds(60))
    assertThat(tokens.findByHash(token.tokenHash)?.lastUsedAt).isEqualTo(now.plusSeconds(60))

    assertThat(tokens.delete(other, token.id)).isFalse()
    assertThat(tokens.delete(owner, token.id)).isTrue()
    assertThat(tokens.findByHash(token.tokenHash)).isNull()
  }

  @Test
  fun `view presets are stored per user and deleted per preset`() {
    val owner = UserId(UUID.randomUUID().toString())
    val wall = ViewPreset(ViewPresetId.WALL, setOf(DashboardWidget.EVENTS, DashboardWidget.WEATHER), 150)
    val phone = ViewPreset(ViewPresetId.PHONE, emptySet(), 90)

    presets.save(owner, wall)
    presets.save(owner, phone)
    presets.save(owner, wall.copy(fontScalePercent = 160))
    assertThat(presets.find(owner)).containsExactlyInAnyOrder(wall.copy(fontScalePercent = 160), phone)
    assertThat(presets.find(UserId(UUID.randomUUID().toString()))).isEmpty()

    presets.delete(owner, ViewPresetId.PHONE)
    assertThat(presets.find(owner)).containsExactly(wall.copy(fontScalePercent = 160))
  }
}
