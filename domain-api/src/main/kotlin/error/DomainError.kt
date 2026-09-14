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

enum class FamilyError(override val code: String) : DomainError {
  FAMILY_NOT_FOUND("FAMILY-001"),
  NOT_OWNER("FAMILY-002"),
  USER_NOT_FOUND("FAMILY-003"),
  ALREADY_MEMBER("FAMILY-004"),
  MEMBER_NOT_FOUND("FAMILY-005"),
  CANNOT_REMOVE_OWNER("FAMILY-006"),
  BLANK_INPUT("FAMILY-007"),
  NOT_INVITED("FAMILY-008"),
  OWNER_CANNOT_LEAVE("FAMILY-009"),
  NOT_MEMBER("FAMILY-010"),
  ;
}

enum class CalendarError(override val code: String) : DomainError {
  CALENDAR_NOT_FOUND("CALENDAR-001"),
  NOT_MEMBER("CALENDAR-002"),
  BLANK_INPUT("CALENDAR-003"),
  INVALID_URL("CALENDAR-004"),
  FETCH_FAILED("CALENDAR-005"),
  INVALID_MEMBER("CALENDAR-006"),
  ;
}

enum class FreestylePlanError(override val code: String) : DomainError {
  PLAN_NOT_FOUND("PLAN-001"),
  NOT_MEMBER("PLAN-002"),
  BLANK_INPUT("PLAN-003"),
  INVALID_WEEK_COUNT("PLAN-004"),
  INVALID_TIME_RANGE("PLAN-005"),
  INVALID_WEEKDAYS("PLAN-006"),
  EVENT_NOT_FOUND("PLAN-007"),
  INVALID_MEMBER("PLAN-008"),
  INVALID_EVENT_SLOT("PLAN-009"),
  INVALID_TIME_GRANULARITY("PLAN-010"),
  EVALUATION_NOT_FOUND("PLAN-011"),
  INVALID_EVALUATION_REGEX("PLAN-012"),
  ;
}
