package se.oscarb.flowlist.user.api.dto

import jakarta.validation.constraints.NotBlank

/** The body of both refresh and logout. */
data class RefreshTokenRequest(
    @NotBlank
    val refreshToken: String,
) {
    /** The generated one would print the token in logs. */
    override fun toString() = "RefreshTokenRequest(refreshToken=<hidden>)"
}
