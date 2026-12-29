package se.oscarb.flowlist.user.domain

import java.time.Duration

/** The caller's IP address has sent too many requests to one endpoint. */
class TooManyRequestsException(val retryAfter: Duration) : RuntimeException("Too many requests")
