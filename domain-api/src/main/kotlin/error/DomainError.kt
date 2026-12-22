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

enum class CalendarError(override val code: String) : DomainError {
  FETCH_FAILED("CALENDAR-005"),
  ;
}

enum class PersonalCalendarError(override val code: String) : DomainError {
  CALENDAR_NOT_FOUND("PERSONAL-CALENDAR-001"),
  USER_NOT_FOUND("PERSONAL-CALENDAR-002"),
  BLANK_INPUT("PERSONAL-CALENDAR-003"),
  INVALID_URL("PERSONAL-CALENDAR-004"),
  INVALID_COLOR("PERSONAL-CALENDAR-005"),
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

enum class WorkingHoursError(override val code: String) : DomainError {
  USER_NOT_FOUND("WORKING-HOURS-001"),
  INVALID_TIME_RANGE("WORKING-HOURS-002"),
  OVERLAPPING_TIME_RANGES("WORKING-HOURS-003"),
  TOO_MANY_TIME_RANGES("WORKING-HOURS-004"),
  ;
}
