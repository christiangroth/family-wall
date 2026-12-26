package de.chrgroth.familywall.domain.nextcloud

import arrow.core.Either
import arrow.core.left
import arrow.core.flatMap
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.nextcloud.*
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import de.chrgroth.familywall.domain.port.out.user.TokenEncryptionPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import java.net.URI

@ApplicationScoped
class NextcloudConnectionService(
  private val users: UserRepositoryPort,
  private val repository: NextcloudRepositoryPort,
  private val client: NextcloudClientPort,
  private val encryption: TokenEncryptionPort,
  private val loadSnapshots: LoadSnapshotRepositoryPort,
) : NextcloudConnectionPort {
  override fun get(username: String): Either<DomainError, NextcloudConnectionView?> = userConnection(username) { it?.view() }

  override fun begin(username: String, serverUrl: String): Either<DomainError, NextcloudConnectionView> = withUser(username) { user ->
    val normalized = serverUrl.trim().trimEnd('/')
    val uri = runCatching { URI(normalized) }.getOrNull()
    if (uri == null || uri.scheme !in setOf("https", "http") || uri.host.isNullOrBlank() || uri.userInfo != null) return@withUser NextcloudError.INVALID_SERVER_URL.left()
    client.start(normalized).flatMap { flow ->
      val pollUri = runCatching { URI(flow.pollEndpoint) }.getOrNull()
      if (pollUri == null || pollUri.host != uri.host || pollUri.scheme != uri.scheme) return@flatMap NextcloudError.REMOTE_FAILURE.left()
      NextcloudConnection(user.id, normalized, null, null, NextcloudStatus.PENDING, flow.pollToken, flow.pollEndpoint, flow.loginUrl).also(repository::save).view().right()
    }
  }

  override fun poll(username: String): Either<DomainError, NextcloudConnectionView> = withConnection(username) { connection ->
    // Another poll (e.g. of a suspended tab) may already have completed the login: report it instead of failing.
    if (connection.status == NextcloudStatus.CONNECTED) return@withConnection connection.view().right()
    val token = connection.loginPollToken ?: return@withConnection NextcloudError.NOT_CONNECTED.left()
    val endpoint = connection.loginPollEndpoint ?: return@withConnection NextcloudError.NOT_CONNECTED.left()
    client.poll(endpoint, token).flatMap { result ->
      when (result) {
        NextcloudPollResult.Pending -> connection.view().right()
        is NextcloudPollResult.Authorized -> encryption.encrypt(result.appPassword).map { encrypted ->
          connection.copy(loginName = result.loginName, encryptedAppPassword = encrypted, status = NextcloudStatus.CONNECTED, loginPollToken = null, loginPollEndpoint = null).also(repository::save)
        }.map { connected ->
          // Look up the calendars right away, so the page shows them after the login; a failure leaves the manual search.
          discover(username).getOrNull() ?: connected.view()
        }
      }
    }
  }

  override fun discover(username: String): Either<DomainError, NextcloudConnectionView> = withConnection(username) { connection ->
    val login = connection.loginName ?: return@withConnection NextcloudError.NOT_CONNECTED.left()
    val password = connection.encryptedAppPassword ?: return@withConnection NextcloudError.NOT_CONNECTED.left()
    encryption.decrypt(password).flatMap { clear -> client.discover(connection.serverUrl, login, clear) }.map { found ->
      val existing = connection.calendars.associateBy { it.calendar.key }
      val assignments = found.flatMap(::split).map { calendar ->
        existing[calendar.key]?.copy(calendar = calendar) ?: CalendarAssignment(calendar, defaultRole(calendar, connection.defaultRole), false)
      }
      connection.copy(calendars = assignments).also(repository::save).view()
    }
  }

  override fun setRole(username: String, calendarKey: String, role: CalendarRole, alwaysPrivate: Boolean): Either<DomainError, NextcloudConnectionView> = withConnection(username) { connection ->
    if (connection.calendars.none { it.calendar.key == calendarKey }) return@withConnection NextcloudError.CALENDAR_NOT_FOUND.left()
    connection.copy(calendars = connection.calendars.map { if (it.calendar.key == calendarKey) it.copy(role = role, alwaysPrivate = alwaysPrivate) else it }).also(repository::save).view().right()
  }

  override fun setDefaultRole(username: String, role: NewCalendarRole): Either<DomainError, NextcloudConnectionView> = withConnection(username) { connection ->
    connection.copy(defaultRole = role).also(repository::save).view().right()
  }

  override fun disconnect(username: String): Either<DomainError, Unit> = withUser(username) { user ->
    repository.delete(user.id)
    // The load history belongs to the disconnected account; a later connection (possibly another account) builds a fresh baseline.
    loadSnapshots.deleteAll(user.id)
    Unit.right()
  }

  // A calendar holding events and TODOs (e.g. Nextcloud's default "Personal") shows up as two entries, one per component, so events
  // and TODOs of the same calendar can be assigned separately.
  private fun split(calendar: DiscoveredCalendar): List<DiscoveredCalendar> {
    val parts = calendar.components.filter { it in DiscoveredCalendar.SPLIT_COMPONENTS }.sorted()
    return if (parts.size < 2) listOf(calendar) else parts.map { calendar.copy(components = setOf(it)) }
  }

  private fun defaultRole(calendar: DiscoveredCalendar, fallback: NewCalendarRole): CalendarRole = when {
    calendar.uri.contains("contact_birthdays", ignoreCase = true) -> CalendarRole.BIRTHDAYS
    "VEVENT" in calendar.components -> CalendarRole.EVENTS
    "VTODO" in calendar.components -> CalendarRole.TODOS
    fallback == NewCalendarRole.HIDE -> CalendarRole.HIDDEN
    else -> CalendarRole.EVENTS
  }
  private fun NextcloudConnection.view() = NextcloudConnectionView(serverUrl, loginName, status, calendars, defaultRole, loginUrl)
  private fun <T> userConnection(username: String, action: (de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection?) -> T): Either<DomainError, T> =
    users.findByUsername(Username(username))?.let { action(repository.find(it.id)).right() } ?: NextcloudError.USER_NOT_FOUND.left()
  private fun <T> withUser(username: String, action: (de.chrgroth.familywall.domain.model.user.User) -> Either<DomainError, T>): Either<DomainError, T> =
    users.findByUsername(Username(username))?.let(action) ?: NextcloudError.USER_NOT_FOUND.left()
  private fun <T> withConnection(username: String, action: (NextcloudConnection) -> Either<DomainError, T>): Either<DomainError, T> = withUser(username) { user -> repository.find(user.id)?.let(action) ?: NextcloudError.NOT_CONNECTED.left() }
}
