package se.oscarb.flowlist.user.api.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class LoginRequest(
    // Without @Email, a trailing space would look like a wrong code
    @NotBlank
    @Email
    val email: String,
    // Checked here so a typo doesn't use up one of the guesses
    @Pattern(regexp = "[0-9]{6}", message = "must be 6 digits")
    val code: String,
    /** Only needed for a new account, and ignored for an existing one. */
    @Size(max = 50)
    // Postgres can't store NUL (U+0000), and a name has no use for line breaks
    @Pattern(regexp = "(?=.*\\S)\\P{Cc}*", message = "must not be blank or contain control characters")
    val displayName: String? = null,
) {
    /** The generated one would print the code in logs. */
    override fun toString() = "LoginRequest(email=$email, code=<hidden>, displayName=$displayName)"
}
