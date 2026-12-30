package se.oscarb.flowlist.user.domain

/**
 * Login codes can't be counted (ADR-027) or sent (ADR-031) right now.
 *
 * @param reason ends up in the log, so it must not contain email addresses or codes
 */
class LoginCodesUnavailableException(reason: String, cause: Throwable? = null) : RuntimeException(reason, cause)
