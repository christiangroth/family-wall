package de.chrgroth.familywall.domain.model.user

/** The tabs of the personal dashboard outside the wall display, in their display order. */
enum class DashboardTab {
  TODAY,
  WEEK,
  FOCUS,
  STATUS,
}

/** The text size a user picks for the dashboard; [scalePercent] scales the root font size. */
enum class FontSize(val scalePercent: Int) {
  SMALL(90),
  NORMAL(100),
  LARGE(115),
  EXTRA_LARGE(130),
}

/** Per-user display settings; they follow the user to all of their devices. At least one tab stays visible. */
data class DisplaySettings(
  val visibleTabs: Set<DashboardTab> = DashboardTab.entries.toSet(),
  val fontSize: FontSize = FontSize.NORMAL,
) {
  /** The visible tabs in their display order. */
  val orderedTabs: List<DashboardTab> get() = DashboardTab.entries.filter { it in visibleTabs }

  companion object {
    val DEFAULT = DisplaySettings()
  }
}
