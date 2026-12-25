package se.oscarb.flowlist.user.domain

import se.oscarb.flowlist.common.domain.UserId

data class User(
    val id: UserId,
    val displayName: String,
    val email: String,
    val hasEmailVerified: Boolean,
)
