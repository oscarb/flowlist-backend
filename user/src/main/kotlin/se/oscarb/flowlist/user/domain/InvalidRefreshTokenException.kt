package se.oscarb.flowlist.user.domain

/**
 * A refresh token was unknown, used, expired or revoked. Doesn't say which: the client must log
 * in again either way, and a thief shouldn't learn that the reuse was noticed.
 */
class InvalidRefreshTokenException : RuntimeException("Invalid refresh token")
