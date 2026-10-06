package de.chrgroth.familywall.adapter.`in`.web.personal

import de.chrgroth.familywall.domain.model.personal.PersonalCalendar

// Deliberately carries no password: it is never sent back to the browser, a blank password field on edit keeps the stored one.
data class PersonalCalendarView(
  val id: String,
  val name: String,
  val color: String,
  val url: String,
  val authUsername: String,
)

fun PersonalCalendar.toView() = PersonalCalendarView(
  id = id.value,
  name = name,
  color = color,
  url = icalUrl,
  authUsername = authCredentials?.username.orEmpty(),
)
