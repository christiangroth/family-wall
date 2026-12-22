package de.chrgroth.familywall.domain.model.birthday

import java.time.LocalDate

/** A birthday within the upcoming window. [daysUntil] is 0 for today; [age] is the age the person turns, unknown without a birth year. */
data class Birthday(val name: String, val date: LocalDate, val daysUntil: Int, val age: Int?)
