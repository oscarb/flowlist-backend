package se.oscarb.flowlist.user.domain

/** A user with a new session. The only place the raw [refreshToken] exists on the server. */
data class AuthenticatedUser(
    val user: User,
    val accessToken: String,
    val refreshToken: String,
) {
    /** The generated one would print the tokens in logs. */
    override fun toString() = "AuthenticatedUser(user=$user, accessToken=<hidden>, refreshToken=<hidden>)"
}
