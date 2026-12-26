package de.chrgroth.familywall.domain.port.`in`.calendar

/** Keeps the Nextcloud calendar cache of all connected users warm, so opening the dashboard rarely waits for Nextcloud. */
interface CalendarWarmupPort {
  /** Loads the dashboard calendars of every user with a connected Nextcloud; returns how many users were loaded without error. Never throws. */
  fun warmUpAll(): Int
}
