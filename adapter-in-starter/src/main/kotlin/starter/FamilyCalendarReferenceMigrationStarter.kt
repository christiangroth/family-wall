package de.chrgroth.familywall.adapter.`in`.starter

import de.chrgroth.familywall.domain.port.`in`.calendar.CalendarMigrationPort
import de.chrgroth.quarkus.starters.domain.Starter
import jakarta.enterprise.context.ApplicationScoped

/** One-time migration of family calendars into personal calendar references (#96). */
@ApplicationScoped
@Suppress("Unused")
class FamilyCalendarReferenceMigrationStarter(
  private val calendarMigration: CalendarMigrationPort,
) : Starter {

  override val id: String = "2026-10-family-calendar-references"

  override fun execute() {
    calendarMigration.migrateLegacyFamilyCalendars()
  }
}
