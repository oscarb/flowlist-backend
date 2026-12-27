package se.oscarb.flowlist.user.api.dto

data class AuthenticatedUserDto(
    val user: UserDto,
    val accessToken: String,
    val refreshToken: String,
) {
    /** The generated one would print the tokens in logs. */
    override fun toString() = "AuthenticatedUserDto(user=$user, accessToken=<hidden>, refreshToken=<hidden>)"
}
