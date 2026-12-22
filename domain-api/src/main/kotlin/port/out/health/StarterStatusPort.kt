package de.chrgroth.familywall.domain.port.out.health

interface StarterStatusPort {
  fun allCompleted(): Boolean
}
