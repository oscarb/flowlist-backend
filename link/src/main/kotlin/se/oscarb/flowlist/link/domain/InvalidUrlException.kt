package se.oscarb.flowlist.link.domain

/** The message never contains the URL itself: it can hold tokens, and exception messages end up in logs. */
class InvalidUrlException(message: String) : RuntimeException(message)
