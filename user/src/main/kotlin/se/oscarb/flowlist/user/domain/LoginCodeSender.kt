package se.oscarb.flowlist.user.domain

/** Delivers a login code to the owner of an email address. */
interface LoginCodeSender {
    /** Whoever sees [code] can log in as [email], so implementations must not log it. */
    fun send(email: String, code: String)
}
