package se.oscarb.flowlist.user.api.dto

import java.util.UUID

data class UserDto(
    val id: UUID,
    val email: String,
    val displayName: String,
    val hasEmailVerified: Boolean,
)
