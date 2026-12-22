package de.chrgroth.familywall.domain.port.grafana

import arrow.core.Either
import de.chrgroth.familywall.domain.error.DomainError
import de.chrgroth.familywall.domain.model.grafana.*
import de.chrgroth.familywall.domain.model.user.UserId

interface GrafanaConnectionPort {
  fun get(username: String): Either<DomainError, List<GrafanaSystem>>
  fun connect(username: String, stackUrl: String, token: String): Either<DomainError, List<GrafanaSystem>>
  fun configure(username: String, system: GrafanaSystem): Either<DomainError, Unit>
  fun disconnect(username: String): Either<DomainError, Unit>
}

interface GrafanaRepositoryPort {
  fun find(ownerId: UserId): GrafanaConnection?
  fun save(connection: GrafanaConnection)
  fun delete(ownerId: UserId)
}

interface GrafanaClientPort {
  fun discover(stackUrl: String, token: String): Either<DomainError, Pair<String, List<Pair<String, Set<String>>>>> 
  fun values(stackUrl: String, datasourceUid: String, token: String, query: String): Either<DomainError, Map<String, Double>>
}

interface GetSystemStatusForUserPort {
  fun getSystemStatus(username: String): Either<DomainError, List<SystemStatusView>>
}
