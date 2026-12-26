package de.chrgroth.familywall.domain.load

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.error.NextcloudError
import de.chrgroth.familywall.domain.model.calendar.FetchWindow
import de.chrgroth.familywall.domain.model.calendar.FetchedICalEvent
import de.chrgroth.familywall.domain.model.calendar.FetchedICalTask
import de.chrgroth.familywall.domain.model.load.DayLoad
import de.chrgroth.familywall.domain.model.load.LOAD_HISTORY_WEEKS
import de.chrgroth.familywall.domain.model.load.LoadSnapshot
import de.chrgroth.familywall.domain.model.nextcloud.CalendarRole
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudConnection
import de.chrgroth.familywall.domain.model.nextcloud.NextcloudStatus
import de.chrgroth.familywall.domain.model.user.User
import de.chrgroth.familywall.domain.model.user.Username
import de.chrgroth.familywall.domain.port.`in`.load.LoadHistoryPort
import de.chrgroth.familywall.domain.port.`in`.load.LoadPort
import de.chrgroth.familywall.domain.port.nextcloud.NextcloudRepositoryPort
import de.chrgroth.familywall.domain.port.out.load.LoadHistoryTriggerPort
import de.chrgroth.familywall.domain.port.out.load.LoadSnapshotRepositoryPort
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObject
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectKind
import de.chrgroth.familywall.domain.port.out.nextcloud.CalendarObjectsPort
import de.chrgroth.familywall.domain.port.out.nextcloud.FetchRequest
import de.chrgroth.familywall.domain.port.out.notification.LoadHistoryFailure
import de.chrgroth.familywall.domain.port.out.notification.LoadHistoryRun
import de.chrgroth.familywall.domain.port.out.notification.NotificationPort
import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.time.Clock
import java.time.LocalDate
import mu.KLogging

/**
 * Load per day from the user's Nextcloud: timed events of calendars with role [CalendarRole.EVENTS] and due TODOs of lists with role
 * [CalendarRole.TODOS] (optional lists never count), weighted by the [LoadCountingStrategy]. The baseline of a weekday comes from the stored
 * snapshots of the last [LOAD_HISTORY_WEEKS] same weekdays. Without any snapshot the history is filled once in the background, the load is
 * delivered without baseline meanwhile. Snapshots are only added for missing days, so the history stays stable when old TODOs are deleted.
 * Failed fills in the nightly run and the background bootstrap are reported as one system notification per run.
 */
@ApplicationScoped
class LoadService @Inject constructor(
  private val users: UserRepositoryPort,
  private val connections: NextcloudRepositoryPort,
  private val calendars: CalendarObjectsPort,
  private val snapshots: LoadSnapshotRepositoryPort,
  private val trigger: LoadHistoryTriggerPort,
  private val strategy: LoadCountingStrategy,
  private val notifications: NotificationPort,
) : LoadPort, LoadHistoryPort {
  private var clock: Clock = Clock.systemDefaultZone()

  internal constructor(
    users: UserRepositoryPort,
    connections: NextcloudRepositoryPort,
    calendars: CalendarObjectsPort,
    snapshots: LoadSnapshotRepositoryPort,
    trigger: LoadHistoryTriggerPort,
    strategy: LoadCountingStrategy,
    notifications: NotificationPort,
    clock: Clock,
  ) : this(users, connections, calendars, snapshots, trigger, strategy, notifications) {
    this.clock = clock
  }

  override fun getLoad(username: String, from: LocalDate, to: LocalDate): Either<DomainError, List<DayLoad>> {
    if (to.isBefore(from)) return NextcloudError.INVALID_AGENDA_RANGE.left()
    val (user, connection) = when (val resolved = resolve(username)) {
      is Either.Left -> return resolved
      is Either.Right -> resolved.value
    }
    val counts = when (val counted = count(connection, from, to)) {
      is Either.Left -> return counted
      is Either.Right -> counted.value
    }
    val today = LocalDate.now(clock)
    val history = snapshots.find(user.id, today.minusWeeks(LOAD_HISTORY_WEEKS.toLong()), today.minusDays(1))
    if (history.isEmpty()) trigger.requestFill(username)
    val baselines = history.groupBy { it.date.dayOfWeek }.mapValues { (_, days) -> baselineOf(days.map(LoadSnapshot::total)) }
    return counts.map { (date, count) -> DayLoad(date, count.events, count.todos, baselines[date.dayOfWeek]) }.sortedBy(DayLoad::date).right()
  }

  override fun fillHistory(username: String): Either<DomainError, Int> {
    val (user, connection) = when (val resolved = resolve(username)) {
      is Either.Left -> return resolved
      is Either.Right -> resolved.value
    }
    val today = LocalDate.now(clock)
    val first = today.minusWeeks(LOAD_HISTORY_WEEKS.toLong())
    val yesterday = today.minusDays(1)
    val existing = snapshots.find(user.id, first, yesterday).map(LoadSnapshot::date).toSet()
    val missing = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(yesterday) }.filterNot(existing::contains).toList()
    if (missing.isEmpty()) return 0.right()
    return count(connection, missing.first(), missing.last()).map { counts ->
      val added = missing.map { date -> counts.getValue(date).let { LoadSnapshot(user.id, date, it.events, it.todos) } }
      snapshots.saveAll(added)
      added.size
    }
  }

  override fun fillHistoryForAll(): Int {
    val results = users.findAll()
      .filter { user -> connections.find(user.id)?.status == NextcloudStatus.CONNECTED }
      .map(::attemptFill)
    report(LoadHistoryRun.NIGHTLY, results.mapNotNull(FillResult::failure))
    return results.sumOf(FillResult::stored)
  }

  override fun bootstrapHistory(username: String): Int {
    val user = users.findByUsername(Username(username)) ?: return 0
    val result = attemptFill(user)
    report(LoadHistoryRun.BOOTSTRAP, listOfNotNull(result.failure))
    return result.stored
  }

  /** Fills one user and never throws, so a single failing user cannot abort a run. */
  private fun attemptFill(user: User): FillResult =
    runCatching { fillHistory(user.username.value) }.fold(
      onSuccess = { result ->
        result.fold(
          { error ->
            logger.warn { "Filling the load history of user ${user.id.value} failed: ${error.code}" }
            FillResult(0, LoadHistoryFailure(user.id.value, error.code))
          },
          { stored -> FillResult(stored, null) },
        )
      },
      onFailure = { exception ->
        logger.warn(exception) { "Filling the load history of user ${user.id.value} failed." }
        FillResult(0, LoadHistoryFailure(user.id.value, reasonOf(exception)))
      },
    )

  private fun report(run: LoadHistoryRun, failures: List<LoadHistoryFailure>) {
    if (failures.isNotEmpty()) notifications.notifyLoadHistoryFailed(run, failures)
  }

  private fun reasonOf(exception: Throwable): String =
    (exception.message?.let { "${exception.javaClass.simpleName}: $it" } ?: exception.javaClass.simpleName).take(MAX_REASON_LENGTH)

  private data class FillResult(val stored: Int, val failure: LoadHistoryFailure?)

  private fun resolve(username: String): Either<DomainError, Pair<User, NextcloudConnection>> {
    val user = users.findByUsername(Username(username)) ?: return NextcloudError.USER_NOT_FOUND.left()
    val connection = connections.find(user.id)?.takeIf { it.status == NextcloudStatus.CONNECTED } ?: return NextcloudError.NOT_CONNECTED.left()
    return (user to connection).right()
  }

  private fun count(connection: NextcloudConnection, from: LocalDate, to: LocalDate): Either<DomainError, Map<LocalDate, DayCount>> {
    val zone = clock.zone
    // Same window as the agenda, so the calendar cache is hit for the dashboard range.
    val range = FetchWindow(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant())
    val events = mutableListOf<FetchedICalEvent>()
    val todos = mutableListOf<FetchedICalTask>()
    val requests = connection.calendars.filter { it.role in COUNTED_ROLES }.associateWith { assignment ->
      FetchRequest(assignment.calendar.uri, if (assignment.role == CalendarRole.EVENTS) CalendarObjectKind.VEVENT else CalendarObjectKind.VTODO, range)
    }
    val loaded = when (val result = calendars.fetchAll(connection, requests.values.distinct())) {
      is Either.Left -> return result
      is Either.Right -> result.value
    }
    requests.forEach { (assignment, request) ->
      loaded[request].orEmpty().forEach { item ->
        when (item) {
          is CalendarObject.Event -> if (assignment.role == CalendarRole.EVENTS) events += item.value
          is CalendarObject.Task -> if (assignment.role == CalendarRole.TODOS) todos += item.value
        }
      }
    }
    return LoadCounter(strategy, zone).count(from, to, events, todos).right()
  }

  companion object : KLogging() {
    private val COUNTED_ROLES = setOf(CalendarRole.EVENTS, CalendarRole.TODOS)
    private const val MAX_REASON_LENGTH = 200
  }
}
