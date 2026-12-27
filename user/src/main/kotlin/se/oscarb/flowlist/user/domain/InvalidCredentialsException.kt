package se.oscarb.flowlist.user.domain

/**
 * A login failed. Deliberately doesn't say why: the difference between an unknown email, a wrong
 * password and an unverified email would reveal who has an account (ADR-019).
 */
class InvalidCredentialsException : RuntimeException("Invalid credentials")
