package de.chrgroth.familywall.domain.model.event

import de.chrgroth.familywall.domain.model.family.FamilyId
import de.chrgroth.familywall.domain.model.personal.PersonalCalendarId
import de.chrgroth.familywall.domain.model.user.UserId

// Domain events are delivered as synchronous CDI events between domain services, so state changes of one aggregate
// can be reflected in others (e.g. family calendar references) without the services knowing each other.

/** A personal calendar was added or changed (URL, credentials, ...), so everything derived from it is outdated. */
data class PersonalCalendarChanged(val personalCalendarId: PersonalCalendarId)

data class PersonalCalendarDeleted(val personalCalendarId: PersonalCalendarId)

/** A user is no longer a member of a family (left or was removed). */
data class FamilyMemberRemoved(val familyId: FamilyId, val userId: UserId)

data class FamilyDeleted(val familyId: FamilyId)
