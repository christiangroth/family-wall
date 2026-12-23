package de.chrgroth.familywall.domain.device

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DeviceError
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.device.ViewPreset
import de.chrgroth.familywall.domain.model.device.ViewPresetId
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.device.ViewPresetRepositoryPort
import de.chrgroth.familywall.domain.port.device.ViewPresetsPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject

@ApplicationScoped
class ViewPresetService @Inject constructor(
  private val users: UserRepositoryPort,
  private val repository: ViewPresetRepositoryPort,
) : ViewPresetsPort {

  override fun getPresets(username: String): Either<DomainError, List<ViewPreset>> = withUser(username) { user ->
    val stored = repository.find(user.id).associateBy { it.id }
    ViewPresetId.entries.map { stored[it] ?: ViewPreset.default(it) }.right()
  }

  override fun savePreset(username: String, preset: ViewPreset): Either<DomainError, ViewPreset> = withUser(username) { user ->
    if (preset.fontScalePercent !in ViewPreset.MIN_FONT_SCALE_PERCENT..ViewPreset.MAX_FONT_SCALE_PERCENT) {
      DeviceError.INVALID_VIEW.left()
    } else {
      repository.save(user.id, preset)
      preset.right()
    }
  }

  override fun resetPreset(username: String, id: ViewPresetId): Either<DomainError, ViewPreset> = withUser(username) { user ->
    repository.delete(user.id, id)
    ViewPreset.default(id).right()
  }

  private fun <T> withUser(username: String, block: (User) -> Either<DomainError, T>): Either<DomainError, T> {
    val user = users.findByUsername(Username(username)) ?: return DeviceError.USER_NOT_FOUND.left()
    return block(user)
  }
}
