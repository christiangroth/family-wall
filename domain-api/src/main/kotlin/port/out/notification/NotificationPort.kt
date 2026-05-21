package de.chrgroth.familywall.domain.port.out.notification

interface NotificationPort {
  fun notify(message: String)
}
