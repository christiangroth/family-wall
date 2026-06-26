package de.chrgroth.familywall.domain.port.out.calendar

import de.chrgroth.familywall.domain.model.family.FamilyId

interface CalendarRefreshPort {
  fun notifyEventsChanged(familyId: FamilyId)
}
