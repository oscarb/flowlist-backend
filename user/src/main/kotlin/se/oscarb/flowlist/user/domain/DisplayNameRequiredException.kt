package se.oscarb.flowlist.user.domain

/** The login code was right, but the email has no account yet and creating one needs a display name. */
class DisplayNameRequiredException : RuntimeException("Display name required")
