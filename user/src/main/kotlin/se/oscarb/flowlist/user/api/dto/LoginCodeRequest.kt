package se.oscarb.flowlist.user.api.dto

import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank

data class LoginCodeRequest(
    // @Email accepts an empty string
    @NotBlank
    @Email
    val email: String,
)
