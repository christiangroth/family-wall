package de.chrgroth.familywall.domain.model.nextcloud

import de.chrgroth.familywall.domain.model.user.UserId

enum class NextcloudStatus { DISCONNECTED, PENDING, CONNECTED }
enum class CalendarRole { EVENTS, TODOS, TODOS_OPTIONAL, BIRTHDAYS, HIDDEN }
enum class NewCalendarRole { SHOW, HIDE }

data class DiscoveredCalendar(
  val uri: String,
  val name: String,
  val color: String?,
  val components: Set<String>,
  val shared: Boolean,
  val ctag: String?,
  val syncToken: String?,
) {
  /** Identifies an assignment: a calendar that holds events and TODOs is assigned once per component (same [uri]). */
  val key: String get() = uri + "#" + components.sorted().joinToString(",")

  /** The component this entry stands for when a mixed calendar was split, otherwise null. */
  val splitComponent: String? get() = components.singleOrNull()?.takeIf { it in SPLIT_COMPONENTS }

  /** A TODO list (holds TODOs but no events); everything else is listed with the calendars. */
  val todoList: Boolean get() = "VTODO" in components && "VEVENT" !in components

  companion object {
    val SPLIT_COMPONENTS = setOf("VEVENT", "VTODO")
  }
}

data class CalendarAssignment(val calendar: DiscoveredCalendar, val role: CalendarRole, val alwaysPrivate: Boolean)
data class NextcloudConnection(
  val ownerId: UserId,
  val serverUrl: String,
  val loginName: String?,
  val encryptedAppPassword: String?,
  val status: NextcloudStatus,
  val loginPollToken: String? = null,
  val loginPollEndpoint: String? = null,
  val loginUrl: String? = null,
  val calendars: List<CalendarAssignment> = emptyList(),
  val defaultRole: NewCalendarRole = NewCalendarRole.SHOW,
)

data class NextcloudLoginFlow(val loginUrl: String, val pollToken: String, val pollEndpoint: String)
sealed interface NextcloudPollResult {
  data object Pending : NextcloudPollResult
  data class Authorized(val loginName: String, val appPassword: String) : NextcloudPollResult
}
