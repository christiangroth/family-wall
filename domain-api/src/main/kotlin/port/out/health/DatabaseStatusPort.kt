package de.chrgroth.familywall.domain.port.out.health

interface DatabaseStatusPort {
  fun isDatabaseUp(): Boolean
}
