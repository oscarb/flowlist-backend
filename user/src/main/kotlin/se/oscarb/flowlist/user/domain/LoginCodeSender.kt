package se.oscarb.flowlist.user.domain

import java.time.Duration

/** Delivers a login code to the owner of an email address. */
interface LoginCodeSender {
    /**
     * Whoever sees [code] can log in as [email], so implementations must not log it.
     *
     * @param lifetime how long the code works, to tell the user
     * @throws LoginCodesUnavailableException if the code can't be sent right now
     */
    fun send(email: String, code: String, lifetime: Duration)
}
