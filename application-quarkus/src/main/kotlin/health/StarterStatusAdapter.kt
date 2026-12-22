package de.chrgroth.familywall.application.quarkus.health

import de.chrgroth.familywall.domain.port.out.health.StarterStatusPort
import de.chrgroth.quarkus.starters.domain.StartersStatusProvider
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
@Suppress("Unused")
class StarterStatusAdapter(
  private val startersStatusProvider: StartersStatusProvider,
) : StarterStatusPort {

  override fun allCompleted(): Boolean = startersStatusProvider.allCompleted()
}
