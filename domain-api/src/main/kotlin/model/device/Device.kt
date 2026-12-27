package de.chrgroth.familywall.domain.model.device

import de.chrgroth.familywall.domain.model.user.UserId
import java.time.Instant

/** The view presets of the dashboard; [key] is the value of `?view=` and of the per-device choice in the browser. */
enum class ViewPresetId(val key: String) {
  PC_LANDSCAPE("pc-quer"),
  PC_PORTRAIT("pc-hoch"),
  PHONE("phone"),
  WALL("wand"),
  ;

  companion object {
    fun fromKey(key: String?): ViewPresetId? = entries.firstOrNull { it.key == key }
  }
}

/** The dashboard tiles that a view can switch off; [key] is the element id on the page. The clock with the day navigation always stays. */
enum class DashboardWidget(val key: String) {
  EVENTS("events"),
  TODOS("todos"),
  ROUTINES("routines"),
  LOAD("load"),
  FOCUS("focus"),
  WEATHER("weather"),
  OUTLOOK("outlook"),
  BIRTHDAYS("bdays"),
  SYSTEMS("sys"),
  ;

  companion object {
    fun fromKey(key: String?): DashboardWidget? = entries.firstOrNull { it.key == key }
  }
}

/** A view: which tiles are shown and the font scale in percent of the normal size. */
data class ViewPreset(val id: ViewPresetId, val widgets: Set<DashboardWidget>, val fontScalePercent: Int) {
  companion object {
    const val MIN_FONT_SCALE_PERCENT = 70
    const val MAX_FONT_SCALE_PERCENT = 200
    private const val DEFAULT_FONT_SCALE_PERCENT = 100
    private const val WALL_FONT_SCALE_PERCENT = 130

    fun default(id: ViewPresetId): ViewPreset = ViewPreset(
      id = id,
      widgets = DashboardWidget.entries.toSet(),
      fontScalePercent = if (id == ViewPresetId.WALL) WALL_FONT_SCALE_PERCENT else DEFAULT_FONT_SCALE_PERCENT,
    )
  }
}

/** A read-only access for one device (e.g. the wall monitor). Only the SHA-256 hash of the token is stored, never the token itself. */
data class DeviceToken(
  val id: String,
  val ownerId: UserId,
  val name: String,
  val tokenHash: String,
  val createdAt: Instant,
  val lastUsedAt: Instant?,
)

/** A freshly created device token; [token] is shown to the user exactly once and is not stored. */
data class CreatedDeviceToken(val device: DeviceToken, val token: String)

/** A successfully checked device token: the user it belongs to and the device. */
data class DeviceAccess(val username: String, val deviceId: String)
