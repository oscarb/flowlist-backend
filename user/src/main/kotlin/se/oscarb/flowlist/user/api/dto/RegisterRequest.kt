package se.oscarb.flowlist.user.api.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import se.oscarb.flowlist.user.api.validation.Password

data class RegisterRequest(
    // @Email accepts an empty string
    @NotBlank
    @Email
    val email: String,
    @NotBlank
    @Size(max = 50)
    val displayName: String,
    @Password
    val password: String,
) {
    /** The generated one would print the password in logs. */
    override fun toString() = "RegisterRequest(email=$email, displayName=$displayName, password=<hidden>)"
}
