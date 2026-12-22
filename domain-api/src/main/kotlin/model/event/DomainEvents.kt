package de.chrgroth.familywall.domain.model.event

import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId

/** A personal calendar was added or changed (URL, credentials, ...), so everything derived from it is outdated. */
data class PersonalCalendarChanged(val personalCalendarId: PersonalCalendarId)

data class PersonalCalendarDeleted(val personalCalendarId: PersonalCalendarId)
