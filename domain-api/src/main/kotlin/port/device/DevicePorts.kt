package de.chrgroth.familywall.domain.port.device

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.device.CreatedDeviceToken
import de.chrgroth.familywall.domain.model.device.DeviceAccess
import de.chrgroth.familywall.domain.model.device.DeviceToken
import de.chrgroth.familywall.domain.model.device.ViewPreset
import de.chrgroth.familywall.domain.model.device.ViewPresetId
import de.chrgroth.familywall.domain.model.user.UserId
import java.time.Instant

/** Device tokens of a user: create (the token is returned once), list, revoke, and check a presented token. */
interface DeviceTokenPort {
  fun create(username: String, name: String): Either<DomainError, CreatedDeviceToken>
  fun list(username: String): Either<DomainError, List<DeviceToken>>
  fun revoke(username: String, deviceId: String): Either<DomainError, Unit>

  /** Returns the access for a valid token of an active user, otherwise null. */
  fun authenticate(token: String): DeviceAccess?
}

/** The user's view presets; presets the user never changed are the defaults. */
interface ViewPresetsPort {
  fun getPresets(username: String): Either<DomainError, List<ViewPreset>>
  fun savePreset(username: String, preset: ViewPreset): Either<DomainError, ViewPreset>
  fun resetPreset(username: String, id: ViewPresetId): Either<DomainError, ViewPreset>
}

interface DeviceTokenRepositoryPort {
  fun save(token: DeviceToken)
  fun findByHash(tokenHash: String): DeviceToken?
  fun findByOwner(ownerId: UserId): List<DeviceToken>
  fun delete(ownerId: UserId, deviceId: String): Boolean
  fun updateLastUsed(deviceId: String, lastUsedAt: Instant)
}

interface ViewPresetRepositoryPort {
  fun find(ownerId: UserId): List<ViewPreset>
  fun save(ownerId: UserId, preset: ViewPreset)
  fun delete(ownerId: UserId, id: ViewPresetId)
}
