package se.oscarb.flowlist.user.domain

import java.time.Duration

/** The email has had its login codes for now. Says nothing about whether it has an account. */
class TooManyLoginCodesException(val retryAfter: Duration) : RuntimeException("Too many login codes")
