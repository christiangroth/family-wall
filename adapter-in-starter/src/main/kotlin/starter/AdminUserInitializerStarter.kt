package de.chrgroth.familywall.adapter.`in`.starter

import de.chrgroth.familywall.domain.port.`in`.user.AdminUserInitializerPort
import io.quarkus.runtime.StartupEvent
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.event.Observes

@ApplicationScoped
@Suppress("Unused")
class AdminUserInitializerStarter(
  private val adminUserInitializerService: AdminUserInitializerPort,
) {

  fun onStartup(@Observes event: StartupEvent) {
    adminUserInitializerService.initializeAdminUser()
  }
}
