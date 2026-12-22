package de.chrgroth.familywall.domain.port.`in`.birthday

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.birthday.Birthday

interface BirthdaysPort {
  /** Birthdays from today through the next 28 days out of all calendars with the role BIRTHDAYS, sorted by date. */
  fun getBirthdays(username: String): Either<DomainError, List<Birthday>>
}
