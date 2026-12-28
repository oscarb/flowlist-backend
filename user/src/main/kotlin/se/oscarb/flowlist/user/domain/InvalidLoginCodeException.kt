package se.oscarb.flowlist.user.domain

/** A login code was wrong, used, expired or blocked, or never requested. Deliberately doesn't say which. */
class InvalidLoginCodeException : RuntimeException("Invalid login code")
