package de.chrgroth.familywall.domain.port.`in`.calendar

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.calendar.Agenda
import java.time.LocalDate

interface AgendaPort {
  fun getAgenda(username: String, from: LocalDate, to: LocalDate): Either<DomainError, Agenda>
}
