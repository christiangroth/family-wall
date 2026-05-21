package de.chrgroth.familywall.domain.user

import de.chrgroth.familywall.domain.port.out.user.UserRepositoryPort
import jakarta.enterprise.context.ApplicationScoped
import mu.KLogging

@ApplicationScoped
@Suppress("Unused")
class UserDataMigrationService(
  private val userRepository: UserRepositoryPort,
) {

  fun backfillCreatedAtAndActive() {
    logger.info { "Backfilling missing createdAt and active fields for user documents" }
    userRepository.backfillCreatedAtAndActive()
    logger.info { "Backfill of createdAt and active fields completed" }
  }

  fun backfillUserIds() {
    logger.info { "Backfilling missing user ids for user documents" }
    userRepository.backfillUserIds()
    logger.info { "Backfill of user ids completed" }
  }

  companion object : KLogging()
}
