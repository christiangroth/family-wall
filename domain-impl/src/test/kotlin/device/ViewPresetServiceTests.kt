package de.chrgroth.familywall.domain.device

import de.chrgroth.familywall.domain.error.DeviceError
import de.chrgroth.familywall.domain.model.device.DashboardWidget
import de.chrgroth.familywall.domain.model.device.ViewPreset
import de.chrgroth.familywall.domain.model.device.ViewPresetId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.UserId
import de.chrgroth.familywall.domain.model.user.UserRole
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.device.ViewPresetRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import io.mockk.every
import io.mockk.mockk
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class ViewPresetServiceTests {
  private val alice = User(UserId("u1"), Username("alice"), "hash", setOf(UserRole.USER), Instant.EPOCH)
  private val users = mockk<UserRepositoryPort> { every { findByUsername(Username("alice")) } returns alice }
  private val repository = object : ViewPresetRepositoryPort {
    val stored = mutableMapOf<ViewPresetId, ViewPreset>()
    override fun find(ownerId: UserId) = stored.values.toList()
    override fun save(ownerId: UserId, preset: ViewPreset) {
      stored[preset.id] = preset
    }
    override fun delete(ownerId: UserId, id: ViewPresetId) {
      stored.remove(id)
    }
  }
  private val service = ViewPresetService(users, repository)

  @Test
  fun `defaults show every widget and the wall uses larger type`() {
    val presets = service.getPresets("alice").getOrNull()!!

    assertThat(presets.map { it.id.key }).containsExactly("pc-quer", "pc-hoch", "phone", "wand")
    assertThat(presets).allSatisfy { assertThat(it.widgets).containsExactlyInAnyOrderElementsOf(DashboardWidget.entries) }
    assertThat(presets.first { it.id == ViewPresetId.WALL }.fontScalePercent).isGreaterThan(presets.first { it.id == ViewPresetId.PC_LANDSCAPE }.fontScalePercent)
  }

  @Test
  fun `saved preset replaces the default and reset restores it`() {
    val phone = ViewPreset(ViewPresetId.PHONE, setOf(DashboardWidget.EVENTS, DashboardWidget.TODOS), 110)

    assertThat(service.savePreset("alice", phone).getOrNull()).isEqualTo(phone)
    assertThat(service.getPresets("alice").getOrNull()!!.first { it.id == ViewPresetId.PHONE }).isEqualTo(phone)

    assertThat(service.resetPreset("alice", ViewPresetId.PHONE).getOrNull()).isEqualTo(ViewPreset.default(ViewPresetId.PHONE))
    assertThat(service.getPresets("alice").getOrNull()!!.first { it.id == ViewPresetId.PHONE }).isEqualTo(ViewPreset.default(ViewPresetId.PHONE))
  }

  @Test
  fun `font scale outside the allowed range is rejected`() {
    val tooSmall = ViewPreset(ViewPresetId.WALL, emptySet(), ViewPreset.MIN_FONT_SCALE_PERCENT - 1)
    val tooLarge = ViewPreset(ViewPresetId.WALL, emptySet(), ViewPreset.MAX_FONT_SCALE_PERCENT + 1)

    assertThat(service.savePreset("alice", tooSmall).leftOrNull()).isEqualTo(DeviceError.INVALID_VIEW)
    assertThat(service.savePreset("alice", tooLarge).leftOrNull()).isEqualTo(DeviceError.INVALID_VIEW)
    assertThat(repository.stored).isEmpty()
  }

  @Test
  fun `unknown user is reported`() {
    every { users.findByUsername(Username("nobody")) } returns null
    assertThat(service.getPresets("nobody").leftOrNull()).isEqualTo(DeviceError.USER_NOT_FOUND)
  }
}
