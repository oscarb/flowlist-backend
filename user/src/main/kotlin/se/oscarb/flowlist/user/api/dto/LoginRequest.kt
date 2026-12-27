package se.oscarb.flowlist.user.api.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty

data class LoginRequest(
    // Without @Email, a trailing space would look like a wrong password
    @NotBlank
    @Email
    val email: String,
    // Not @Password: a later rule change would lock out existing users
    @NotEmpty
    val password: String,
) {
    /** The generated one would print the password in logs. */
    override fun toString() = "LoginRequest(email=$email, password=<hidden>)"
}
