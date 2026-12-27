package de.chrgroth.familywall.adapter.`in`.web

import de.chrgroth.familywall.adapter.`in`.web.i18n.PersonalMessages
import de.chrgroth.familywall.domain.model.user.DashboardTab
import de.chrgroth.familywall.domain.model.user.DisplaySettings
import de.chrgroth.familywall.domain.model.user.FontSize
import de.chrgroth.familywall.domain.port.`in`.user.UserProfileServicePort

/** The tab key the dashboard script uses (`data-tab`, `?tab=`), also the form value on the profile page. */
val DashboardTab.key: String
  get() = when (this) {
    DashboardTab.TODAY -> "heute"
    DashboardTab.WEEK -> "woche"
    DashboardTab.FOCUS -> "fokus"
    DashboardTab.STATUS -> "status"
  }

/** The value of `data-font-size` on the dashboard's `<html>` (scaled in base.css), also the form value on the profile page. */
val FontSize.key: String
  get() = when (this) {
    FontSize.SMALL -> "small"
    FontSize.NORMAL -> "normal"
    FontSize.LARGE -> "large"
    FontSize.EXTRA_LARGE -> "x-large"
  }

fun dashboardTabOf(key: String): DashboardTab? = DashboardTab.entries.firstOrNull { it.key == key }

fun fontSizeOf(key: String): FontSize? = FontSize.entries.firstOrNull { it.key == key }

/** The user's display settings, the defaults if the user is unknown (e.g. a device token without a user). */
fun UserProfileServicePort.displaySettingsOf(username: String): DisplaySettings =
  getProfile(username).getOrNull()?.displaySettings ?: DisplaySettings.DEFAULT

/** The visible tabs as the comma-separated list the dashboard script reads from `data-tabs`. */
val DisplaySettings.tabKeys: String get() = orderedTabs.joinToString(",") { it.key }

data class DisplayOptionView(val value: String, val label: String, val selected: Boolean)

data class DisplaySettingsView(val tabs: List<DisplayOptionView>, val fontSizes: List<DisplayOptionView>) {
  companion object {
    fun of(settings: DisplaySettings, messages: PersonalMessages) = DisplaySettingsView(
      tabs = DashboardTab.entries.map { DisplayOptionView(it.key, tabLabel(it, messages), it in settings.visibleTabs) },
      fontSizes = FontSize.entries.map { DisplayOptionView(it.key, fontSizeLabel(it, messages), it == settings.fontSize) },
    )

    private fun tabLabel(tab: DashboardTab, messages: PersonalMessages) = when (tab) {
      DashboardTab.TODAY -> messages.displayTabToday()
      DashboardTab.WEEK -> messages.displayTabWeek()
      DashboardTab.FOCUS -> messages.displayTabFocus()
      DashboardTab.STATUS -> messages.displayTabStatus()
    }

    private fun fontSizeLabel(fontSize: FontSize, messages: PersonalMessages) = when (fontSize) {
      FontSize.SMALL -> messages.displayFontSizeSmall()
      FontSize.NORMAL -> messages.displayFontSizeNormal()
      FontSize.LARGE -> messages.displayFontSizeLarge()
      FontSize.EXTRA_LARGE -> messages.displayFontSizeExtraLarge()
    }
  }
}
