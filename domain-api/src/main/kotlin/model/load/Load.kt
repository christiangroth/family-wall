package de.chrgroth.familywall.domain.model.load

import de.chrgroth.familywall.domain.model.dashboard.DashboardBaseline
import de.chrgroth.familywall.domain.model.user.UserId
import java.time.Instant
import java.time.LocalDate

/** Number of past weeks the baseline looks at: the last 8 same weekdays. */
const val LOAD_HISTORY_WEEKS = 8

/** One item that adds to the load of a day: a timed event or a due TODO of a non-optional list. */
sealed interface LoadItem {
  data class Event(val start: Instant, val end: Instant) : LoadItem
  data class Todo(val due: Instant) : LoadItem
}

/** The stored load of one past day for one user, numbers only. */
data class LoadSnapshot(val ownerId: UserId, val date: LocalDate, val events: Int, val todos: Int) {
  val total: Int get() = events + todos
}

/** The load of one day: weighted counts and the baseline of its weekday, `null` while the history is not available yet. */
data class DayLoad(val date: LocalDate, val events: Int, val todos: Int, val baseline: DashboardBaseline?)
