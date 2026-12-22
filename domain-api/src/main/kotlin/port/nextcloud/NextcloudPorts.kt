package de.chrgroth.familywall.domain.port.nextcloud

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.nextcloud.*
import de.chrgroth.familywall.domain.model.user.UserId

data class NextcloudConnectionView(val serverUrl: String, val loginName: String?, val status: NextcloudStatus, val calendars: List<CalendarAssignment>, val defaultRole: NewCalendarRole, val loginUrl: String?)
interface NextcloudConnectionPort {
  fun get(username: String): Either<DomainError, NextcloudConnectionView?>
  fun begin(username: String, serverUrl: String): Either<DomainError, NextcloudConnectionView>
  fun poll(username: String): Either<DomainError, NextcloudConnectionView>
  fun discover(username: String): Either<DomainError, NextcloudConnectionView>
  fun setRole(username: String, calendarUri: String, role: CalendarRole, alwaysPrivate: Boolean): Either<DomainError, NextcloudConnectionView>
  fun setDefaultRole(username: String, role: NewCalendarRole): Either<DomainError, NextcloudConnectionView>
  fun disconnect(username: String): Either<DomainError, Unit>
}
interface NextcloudRepositoryPort {
  fun find(ownerId: UserId): NextcloudConnection?
  fun save(connection: NextcloudConnection)
  fun delete(ownerId: UserId)
}
interface NextcloudClientPort {
  fun start(serverUrl: String): Either<DomainError, NextcloudLoginFlow>
  fun poll(endpoint: String, token: String): Either<DomainError, NextcloudPollResult>
  fun discover(serverUrl: String, loginName: String, appPassword: String): Either<DomainError, List<DiscoveredCalendar>>
}
