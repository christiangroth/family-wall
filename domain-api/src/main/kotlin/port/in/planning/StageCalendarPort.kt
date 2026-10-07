package de.chrgroth.familywall.domain.port.`in`.planning

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.planning.StageCalendar
import java.time.LocalDate
import java.time.ZoneId

interface StageCalendarPort {

  /**
   * Fetches all personal calendars and task lists of the user live and lays them out over the stage starting at
   * [stageStart] (current or next stage relative to [today]); times are shown in [zone].
   */
  fun getStageCalendar(username: String, stageStart: LocalDate, today: LocalDate, zone: ZoneId): Either<DomainError, StageCalendar>
}
