package de.chrgroth.familywall.domain.port.`in`.calendar

interface CalendarMigrationPort {

  /**
   * Turns every family calendar still stored in the pre-reference shape into a personal calendar of the family owner
   * plus a family reference with the same id (so already polled events stay valid) and without visibility filters.
   * Idempotent: already migrated calendars are not touched. Returns the number of migrated calendars.
   */
  fun migrateLegacyFamilyCalendars(): Int
}
