package se.oscarb.flowlist.user.domain

/** Login codes can't be counted right now, so none are sent (ADR-027). */
class LoginCodesUnavailableException(cause: Throwable) : RuntimeException("Login codes unavailable", cause)
