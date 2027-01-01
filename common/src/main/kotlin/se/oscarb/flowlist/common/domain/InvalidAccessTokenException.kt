package se.oscarb.flowlist.common.domain

/**
 * The request has no access token, or one that doesn't work. Doesn't say which: the app must refresh
 * it or log in again either way.
 */
class InvalidAccessTokenException : RuntimeException("Invalid access token")
