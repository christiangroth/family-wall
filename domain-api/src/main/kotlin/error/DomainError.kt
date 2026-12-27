package de.chrgroth.familywall.domain.error

sealed interface DomainError {
  val code: String
}

enum class LoginError(override val code: String) : DomainError {
  INVALID_CREDENTIALS("LOGIN-001"),
  ;
}

enum class TokenError(override val code: String) : DomainError {
  ENCRYPTION_FAILED("TOKEN-001"),
  DECRYPTION_FAILED("TOKEN-002"),
  INVALID_FORMAT("TOKEN-003"),
  ;
}

enum class UserProfileError(override val code: String) : DomainError {
  USER_NOT_FOUND("PROFILE-001"),
  USERNAME_ALREADY_EXISTS("PROFILE-002"),
  INVALID_CURRENT_PASSWORD("PROFILE-003"),
  BLANK_INPUT("PROFILE-004"),
  PASSWORDS_DO_NOT_MATCH("PROFILE-005"),
  NO_VISIBLE_TAB("PROFILE-006"),
  INVALID_DISPLAY_SETTINGS("PROFILE-007"),
  ;
}

enum class UserAdminError(override val code: String) : DomainError {
  USER_NOT_FOUND("ADMIN-001"),
  USERNAME_ALREADY_EXISTS("ADMIN-002"),
  BLANK_INPUT("ADMIN-003"),
  CANNOT_DEACTIVATE_SELF("ADMIN-004"),
  CANNOT_DELETE_SELF("ADMIN-005"),
  PASSWORDS_DO_NOT_MATCH("ADMIN-006"),
  ;
}

enum class ProjectError(override val code: String) : DomainError {
  PROJECT_NOT_FOUND("PROJECT-001"),
  USER_NOT_FOUND("PROJECT-002"),
  BLANK_NAME("PROJECT-003"),
  INVALID_NAME("PROJECT-004"),
  DUPLICATE_NAME("PROJECT-005"),
  INVALID_PARENT("PROJECT-006"),
  GOAL_NOT_FOUND("PROJECT-007"),
  BLANK_GOAL("PROJECT-008"),
  INVALID_GOAL("PROJECT-009"),
  ;
}

enum class PlanningError(override val code: String) : DomainError {
  USER_NOT_FOUND("PLANNING-001"),
  INVALID_LENGTH("PLANNING-002"),
  INVALID_RULE("PLANNING-003"),
  ;
}

enum class StagePlanningError(override val code: String) : DomainError {
  USER_NOT_FOUND("STAGE-001"),
  NO_RHYTHM("STAGE-002"),
  STAGE_NOT_EDITABLE("STAGE-003"),
  PROJECT_NOT_FOUND("STAGE-004"),
  PROJECT_ALREADY_PLANNED("STAGE-005"),
  PROJECT_NOT_PLANNED("STAGE-006"),
  TOO_MANY_PROJECTS("STAGE-007"),
  TOO_MANY_GOALS("STAGE-008"),
  BLANK_GOAL("STAGE-009"),
  INVALID_GOAL("STAGE-010"),
  GOAL_NOT_FOUND("STAGE-011"),
  ;
}

enum class DashboardError(override val code: String) : DomainError { INVALID_RANGE("DASHBOARD-001"), USER_NOT_FOUND("DASHBOARD-002") }

enum class NextcloudError(override val code: String) : DomainError {
  USER_NOT_FOUND("NEXTCLOUD-001"), INVALID_SERVER_URL("NEXTCLOUD-002"), NOT_CONNECTED("NEXTCLOUD-003"), CALENDAR_NOT_FOUND("NEXTCLOUD-004"), REMOTE_FAILURE("NEXTCLOUD-005"), INVALID_AGENDA_RANGE("NEXTCLOUD-006"),
}

enum class GrafanaError(override val code: String) : DomainError {
  USER_NOT_FOUND("GRAFANA-001"), INVALID_SERVER_URL("GRAFANA-002"), NOT_CONNECTED("GRAFANA-003"), REMOTE_FAILURE("GRAFANA-004"),
}

enum class WeatherError(override val code: String) : DomainError {
  USER_NOT_FOUND("WEATHER-001"),
  INVALID_QUERY("WEATHER-002"),
  INVALID_LOCATION("WEATHER-003"),
  LOCATION_NOT_CONFIGURED("WEATHER-004"),
  REMOTE_FAILURE("WEATHER-005"),
  ;
}

enum class DeviceError(override val code: String) : DomainError {
  USER_NOT_FOUND("DEVICE-001"),
  INVALID_NAME("DEVICE-002"),
  NOT_FOUND("DEVICE-003"),
  TOO_MANY("DEVICE-004"),
  INVALID_VIEW("DEVICE-005"),
  ;
}

enum class PushError(override val code: String) : DomainError {
  USER_NOT_FOUND("PUSH-001"),
  KEYS_UNAVAILABLE("PUSH-002"),
  INVALID_SUBSCRIPTION("PUSH-003"),
  SUBSCRIPTION_NOT_FOUND("PUSH-004"),
  ;
}
