package de.chrgroth.familywall.domain.model.grafana

import de.chrgroth.familywall.domain.model.user.UserId

enum class GrafanaTemplate { APP, HOST, HYPERVISOR, REVERSE_PROXY, BACKUP, GENERIC }
enum class SystemStatus { OK, WARN, DOWN, UNKNOWN }

data class SystemThresholds(
  val warningPercent: Double? = null,
  val criticalPercent: Double? = null,
  val warningHours: Double? = null,
  val criticalHours: Double? = null,
)

data class GrafanaSystem(
  val job: String,
  val name: String,
  val template: GrafanaTemplate,
  val visible: Boolean = true,
  val thresholds: SystemThresholds = SystemThresholds(),
)

data class GrafanaConnection(
  val ownerId: UserId,
  val stackUrl: String,
  val encryptedToken: String,
  val datasourceUid: String,
  val systems: List<GrafanaSystem>,
)

data class SystemStatusView(val name: String, val status: SystemStatus, val keyFigure: String, val label: String, val detail: String)
